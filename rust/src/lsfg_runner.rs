use std::fs;
use std::io::Cursor;
use std::path::{Path, PathBuf};
use std::time::Instant;

use ash::{vk, Device};

use crate::lsfg_pe::SHADER_NAMES;

const PASS_PROFILES: usize = 4;
const HISTORY_SLOTS: usize = 3;
const PAIR_SLOTS: usize = HISTORY_SLOTS * HISTORY_SLOTS;
const MIP_TAIL_SHADER: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/lsfg_mip_tail.comp.spv"));
const MIP0_SHADER: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/lsfg_mip0.comp.spv"));
const SLOT_MIPMAPS: usize = 0;
const SLOT_GENERATE: usize = 1;
const SLOT_ALPHA0: usize = 2;
const SLOT_BETA0: usize = 6;
const SLOT_GAMMA0: usize = 11;
const SLOT_DELTA0: usize = 16;

const PERFORMANCE_LAYOUTS: [&str; 26] = [
    "USTIIIIIII",
    "USSTTTTTI",
    "STI",
    "STI",
    "STII",
    "STTII",
    "STTTTTTII",
    "STTII",
    "STTII",
    "STTII",
    "USTTIIIIII",
    "USSTTTTTIII",
    "STTTII",
    "STTII",
    "STTII",
    "USSTTTTI",
    "USSTTTTTIII",
    "STTTII",
    "STTII",
    "STTII",
    "USSTTTTI",
    "USSTTTTTTI",
    "STI",
    "STI",
    "STI",
    "USSTTI",
];

fn layout_spec(slot: usize) -> &'static str {
    PERFORMANCE_LAYOUTS[slot]
}

#[repr(C)]
#[derive(Clone, Copy)]
struct LsfgConstants {
    input_offset: [u32; 2],
    first_iter: u32,
    first_iter_s: u32,
    advanced_color_kind: u32,
    hdr_support: u32,
    resolution_inv_scale: f32,
    timestamp: f32,
    ui_threshold: f32,
    pad: [u32; 3],
}

impl LsfgConstants {
    fn new(timestamp: f32, first_iter: bool, first_iter_s: bool, resolution_inv_scale: f32) -> Self {
        Self {
            input_offset: [0, 0],
            first_iter: if first_iter { 1 } else { 0 },
            first_iter_s: if first_iter_s { 1 } else { 0 },
            advanced_color_kind: 0,
            hdr_support: 0,
            resolution_inv_scale,
            timestamp,
            ui_threshold: 0.5,
            pad: [0, 0, 0],
        }
    }
}

#[derive(Clone, Copy)]
struct LsfgSamplers {
    black: vk::Sampler,
    white: vk::Sampler,
    edge: vk::Sampler,
}

struct ComputePipeline {
    pipeline: vk::Pipeline,
    set_layout: vk::DescriptorSetLayout,
    pipeline_layout: vk::PipelineLayout,
}

impl ComputePipeline {
    unsafe fn destroy(&self, device: &Device) {
        device.destroy_pipeline(self.pipeline, None);
        device.destroy_pipeline_layout(self.pipeline_layout, None);
        device.destroy_descriptor_set_layout(self.set_layout, None);
    }
}

struct ModePipelines {
    items: Vec<ComputePipeline>,
    beta4_tile: u32,
}

impl ModePipelines {
    fn build(
        device: &Device,
        shader_root: &Path,
        precision: LsfgPrecisionMode,
        cache: vk::PipelineCache,
    ) -> Result<Self, String> {
        let mut items: Vec<ComputePipeline> = Vec::with_capacity(SHADER_NAMES.len());
        for (slot, name) in SHADER_NAMES.iter().enumerate() {
            let path = shader_root
                .join(precision.slot_dir(slot))
                .join(format!("{name}.spv"));
            let result = (|| -> Result<ComputePipeline, String> {
                let bytes = fs::read(&path)
                    .map_err(|error| format!("unable to read shader {}: {error}", path.display()))?;
                let words = ash::util::read_spv(&mut Cursor::new(bytes.as_slice()))
                    .map_err(|error| format!("invalid SPIR-V in {}: {error}", path.display()))?;
                unsafe {
                    create_compute_pipeline(device, &words, layout_spec(slot), cache)
                }
            })();
            match result {
                Ok(pipeline) => items.push(pipeline),
                Err(error) => {
                    unsafe {
                        for pipeline in &items {
                            pipeline.destroy(device);
                        }
                    }
                    return Err(format!("{name}: {error}"));
                }
            }
        }
        let beta4_tile = fs::read_to_string(
            shader_root
                .join(precision.slot_dir(SLOT_BETA0 + 4))
                .join("beta4.tile"),
        )
        .ok()
        .and_then(|value| value.trim().parse::<u32>().ok())
        .unwrap_or(32);
        Ok(Self { items, beta4_tile })
    }

    fn get(&self, slot: usize) -> &ComputePipeline {
        &self.items[slot]
    }

    unsafe fn destroy(&self, device: &Device) {
        for pipeline in &self.items {
            pipeline.destroy(device);
        }
    }
}

unsafe fn create_compute_pipeline(
    device: &Device,
    words: &[u32],
    spec: &str,
    cache: vk::PipelineCache,
) -> Result<ComputePipeline, String> {
    let module = device
        .create_shader_module(&vk::ShaderModuleCreateInfo::default().code(words), None)
        .map_err(|error| format!("shader module creation failed: {error:?}"))?;
    let mut bindings = Vec::with_capacity(spec.len());
    for (index, kind) in spec.chars().enumerate() {
        let descriptor_type = match kind {
            'U' => vk::DescriptorType::UNIFORM_BUFFER,
            'S' => vk::DescriptorType::SAMPLER,
            'T' => vk::DescriptorType::SAMPLED_IMAGE,
            'I' => vk::DescriptorType::STORAGE_IMAGE,
            _ => {
                device.destroy_shader_module(module, None);
                return Err(format!("invalid descriptor spec char {kind}"));
            }
        };
        bindings.push(
            vk::DescriptorSetLayoutBinding::default()
                .binding(index as u32)
                .descriptor_type(descriptor_type)
                .descriptor_count(1)
                .stage_flags(vk::ShaderStageFlags::COMPUTE),
        );
    }
    let set_layout = match device.create_descriptor_set_layout(
        &vk::DescriptorSetLayoutCreateInfo::default().bindings(&bindings),
        None,
    ) {
        Ok(layout) => layout,
        Err(error) => {
            device.destroy_shader_module(module, None);
            return Err(format!("descriptor set layout creation failed: {error:?}"));
        }
    };
    let pipeline_layout = match device.create_pipeline_layout(
        &vk::PipelineLayoutCreateInfo::default().set_layouts(&[set_layout]),
        None,
    ) {
        Ok(layout) => layout,
        Err(error) => {
            device.destroy_descriptor_set_layout(set_layout, None);
            device.destroy_shader_module(module, None);
            return Err(format!("pipeline layout creation failed: {error:?}"));
        }
    };
    let stage = vk::PipelineShaderStageCreateInfo::default()
        .stage(vk::ShaderStageFlags::COMPUTE)
        .module(module)
        .name(c"main");
    let info = vk::ComputePipelineCreateInfo::default()
        .stage(stage)
        .layout(pipeline_layout);
    let created = device.create_compute_pipelines(cache, &[info], None);
    device.destroy_shader_module(module, None);
    match created {
        Ok(pipelines) if !pipelines.is_empty() && pipelines[0] != vk::Pipeline::null() => {
            Ok(ComputePipeline {
                pipeline: pipelines[0],
                set_layout,
                pipeline_layout,
            })
        }
        Ok(_) => {
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            Err("compute pipeline creation returned no pipeline".to_string())
        }
        Err((_, error)) => {
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            Err(format!("compute pipeline creation failed: {error:?}"))
        }
    }
}

unsafe fn create_sampler(
    device: &Device,
    address_mode: vk::SamplerAddressMode,
    compare_op: vk::CompareOp,
    white_border: bool,
) -> Result<vk::Sampler, String> {
    let info = vk::SamplerCreateInfo::default()
        .mag_filter(vk::Filter::LINEAR)
        .min_filter(vk::Filter::LINEAR)
        .mipmap_mode(vk::SamplerMipmapMode::LINEAR)
        .address_mode_u(address_mode)
        .address_mode_v(address_mode)
        .address_mode_w(address_mode)
        .compare_op(compare_op)
        .max_lod(vk::LOD_CLAMP_NONE)
        .border_color(if white_border {
            vk::BorderColor::FLOAT_OPAQUE_WHITE
        } else {
            vk::BorderColor::FLOAT_TRANSPARENT_BLACK
        });
    device
        .create_sampler(&info, None)
        .map_err(|error| format!("sampler creation failed: {error:?}"))
}

unsafe fn create_samplers(device: &Device) -> Result<LsfgSamplers, String> {
    let black = create_sampler(device, vk::SamplerAddressMode::CLAMP_TO_BORDER, vk::CompareOp::NEVER, false)?;
    let white = match create_sampler(device, vk::SamplerAddressMode::CLAMP_TO_BORDER, vk::CompareOp::NEVER, true) {
        Ok(sampler) => sampler,
        Err(error) => {
            device.destroy_sampler(black, None);
            return Err(error);
        }
    };
    let edge = match create_sampler(device, vk::SamplerAddressMode::CLAMP_TO_EDGE, vk::CompareOp::ALWAYS, false) {
        Ok(sampler) => sampler,
        Err(error) => {
            device.destroy_sampler(white, None);
            device.destroy_sampler(black, None);
            return Err(error);
        }
    };
    Ok(LsfgSamplers { black, white, edge })
}

struct GpuImage {
    image: vk::Image,
    memory: vk::DeviceMemory,
    view: vk::ImageView,
    width: u32,
    height: u32,
}

struct ImageArena {
    images: Vec<GpuImage>,
}

impl ImageArena {
    fn new() -> Self {
        Self { images: Vec::new() }
    }

    unsafe fn add(
        &mut self,
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        width: u32,
        height: u32,
        format: vk::Format,
    ) -> Result<usize, String> {
        let width = width.max(1);
        let height = height.max(1);
        let info = vk::ImageCreateInfo::default()
            .image_type(vk::ImageType::TYPE_2D)
            .format(format)
            .extent(vk::Extent3D {
                width,
                height,
                depth: 1,
            })
            .mip_levels(1)
            .array_layers(1)
            .samples(vk::SampleCountFlags::TYPE_1)
            .tiling(vk::ImageTiling::OPTIMAL)
            .usage(
                vk::ImageUsageFlags::STORAGE
                    | vk::ImageUsageFlags::SAMPLED
                    | vk::ImageUsageFlags::TRANSFER_DST,
            )
            .sharing_mode(vk::SharingMode::EXCLUSIVE)
            .initial_layout(vk::ImageLayout::UNDEFINED);
        let image = device
            .create_image(&info, None)
            .map_err(|error| format!("image creation failed: {error:?}"))?;
        let requirements = device.get_image_memory_requirements(image);
        let memory_type = (0..memory_properties.memory_type_count).find(|index| {
            let flag = 1u32 << index;
            memory_properties.memory_types[*index as usize]
                .property_flags
                .contains(vk::MemoryPropertyFlags::DEVICE_LOCAL)
                && (requirements.memory_type_bits & flag) != 0
        });
        let Some(memory_type) = memory_type else {
            device.destroy_image(image, None);
            return Err("no device-local memory type for LSFG image".to_string());
        };
        let memory = match device.allocate_memory(
            &vk::MemoryAllocateInfo::default()
                .allocation_size(requirements.size)
                .memory_type_index(memory_type),
            None,
        ) {
            Ok(memory) => memory,
            Err(error) => {
                device.destroy_image(image, None);
                return Err(format!("image memory allocation failed: {error:?}"));
            }
        };
        if let Err(error) = device.bind_image_memory(image, memory, 0) {
            device.free_memory(memory, None);
            device.destroy_image(image, None);
            return Err(format!("image memory bind failed: {error:?}"));
        }
        let view_info = vk::ImageViewCreateInfo::default()
            .image(image)
            .view_type(vk::ImageViewType::TYPE_2D)
            .format(format)
            .subresource_range(
                vk::ImageSubresourceRange::default()
                    .aspect_mask(vk::ImageAspectFlags::COLOR)
                    .base_mip_level(0)
                    .level_count(1)
                    .base_array_layer(0)
                    .layer_count(1),
            );
        let view = match device.create_image_view(&view_info, None) {
            Ok(view) => view,
            Err(error) => {
                device.free_memory(memory, None);
                device.destroy_image(image, None);
                return Err(format!("image view creation failed: {error:?}"));
            }
        };
        let index = self.images.len();
        self.images.push(GpuImage {
            image,
            memory,
            view,
            width,
            height,
        });
        Ok(index)
    }

    fn view(&self, index: usize) -> vk::ImageView {
        self.images[index].view
    }

    fn image(&self, index: usize) -> vk::Image {
        self.images[index].image
    }

    fn width(&self, index: usize) -> u32 {
        self.images[index].width
    }

    fn height(&self, index: usize) -> u32 {
        self.images[index].height
    }

    unsafe fn destroy(&mut self, device: &Device) {
        for image in self.images.drain(..) {
            device.destroy_image_view(image.view, None);
            device.destroy_image(image.image, None);
            device.free_memory(image.memory, None);
        }
    }
}

struct GpuBuffer {
    buffer: vk::Buffer,
    memory: vk::DeviceMemory,
    mapped: *mut u8,
    coherent: bool,
    size: u64,
}

unsafe impl Send for GpuBuffer {}

impl GpuBuffer {
    unsafe fn create(
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        data: &LsfgConstants,
    ) -> Result<Self, String> {
        let size = std::mem::size_of::<LsfgConstants>() as u64;
        let buffer = device
            .create_buffer(
                &vk::BufferCreateInfo::default()
                    .size(size)
                    .usage(vk::BufferUsageFlags::UNIFORM_BUFFER)
                    .sharing_mode(vk::SharingMode::EXCLUSIVE),
                None,
            )
            .map_err(|error| format!("UBO creation failed: {error:?}"))?;
        let requirements = device.get_buffer_memory_requirements(buffer);
        let coherent_type = (0..memory_properties.memory_type_count).find(|index| {
            let flag = 1u32 << index;
            memory_properties.memory_types[*index as usize]
                .property_flags
                .contains(
                    vk::MemoryPropertyFlags::HOST_VISIBLE
                        | vk::MemoryPropertyFlags::HOST_COHERENT,
                )
                && (requirements.memory_type_bits & flag) != 0
        });
        let (memory_type, coherent) = match coherent_type {
            Some(index) => (index, true),
            None => {
                let Some(index) = (0..memory_properties.memory_type_count).find(|index| {
                    let flag = 1u32 << index;
                    memory_properties.memory_types[*index as usize]
                        .property_flags
                        .contains(vk::MemoryPropertyFlags::HOST_VISIBLE)
                        && (requirements.memory_type_bits & flag) != 0
                }) else {
                    device.destroy_buffer(buffer, None);
                    return Err("no host-visible memory type for UBO".to_string());
                };
                (index, false)
            }
        };
        let memory = match device.allocate_memory(
            &vk::MemoryAllocateInfo::default()
                .allocation_size(requirements.size)
                .memory_type_index(memory_type),
            None,
        ) {
            Ok(memory) => memory,
            Err(error) => {
                device.destroy_buffer(buffer, None);
                return Err(format!("UBO memory allocation failed: {error:?}"));
            }
        };
        if let Err(error) = device.bind_buffer_memory(buffer, memory, 0) {
            device.free_memory(memory, None);
            device.destroy_buffer(buffer, None);
            return Err(format!("UBO memory bind failed: {error:?}"));
        }
        let mapped = match device.map_memory(memory, 0, size, vk::MemoryMapFlags::empty()) {
            Ok(ptr) => ptr as *mut u8,
            Err(error) => {
                device.free_memory(memory, None);
                device.destroy_buffer(buffer, None);
                return Err(format!("UBO map failed: {error:?}"));
            }
        };
        let result = Self {
            buffer,
            memory,
            mapped,
            coherent,
            size,
        };
        result.write(device, data);
        Ok(result)
    }

    unsafe fn write(&self, device: &Device, data: &LsfgConstants) {
        std::ptr::copy_nonoverlapping(
            data as *const LsfgConstants as *const u8,
            self.mapped,
            self.size as usize,
        );
        if !self.coherent {
            let range = vk::MappedMemoryRange::default()
                .memory(self.memory)
                .offset(0)
                .size(self.size);
            let _ = device.flush_mapped_memory_ranges(&[range]);
        }
    }

    unsafe fn create_raw(
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        size: u64,
        usage: vk::BufferUsageFlags,
    ) -> Result<Self, String> {
        let buffer = device
            .create_buffer(
                &vk::BufferCreateInfo::default()
                    .size(size)
                    .usage(usage)
                    .sharing_mode(vk::SharingMode::EXCLUSIVE),
                None,
            )
            .map_err(|error| format!("dummy buffer creation failed: {error:?}"))?;
        let requirements = device.get_buffer_memory_requirements(buffer);
        let coherent_type = (0..memory_properties.memory_type_count).find(|index| {
            let flag = 1u32 << index;
            memory_properties.memory_types[*index as usize]
                .property_flags
                .contains(
                    vk::MemoryPropertyFlags::HOST_VISIBLE
                        | vk::MemoryPropertyFlags::HOST_COHERENT,
                )
                && (requirements.memory_type_bits & flag) != 0
        });
        let Some(memory_type) = coherent_type else {
            device.destroy_buffer(buffer, None);
            return Err("no host-visible coherent memory type for dummy buffer".to_string());
        };
        let memory = match device.allocate_memory(
            &vk::MemoryAllocateInfo::default()
                .allocation_size(requirements.size)
                .memory_type_index(memory_type),
            None,
        ) {
            Ok(memory) => memory,
            Err(error) => {
                device.destroy_buffer(buffer, None);
                return Err(format!("dummy buffer memory allocation failed: {error:?}"));
            }
        };
        if let Err(error) = device.bind_buffer_memory(buffer, memory, 0) {
            device.free_memory(memory, None);
            device.destroy_buffer(buffer, None);
            return Err(format!("dummy buffer memory bind failed: {error:?}"));
        }
        let mapped = match device.map_memory(memory, 0, size, vk::MemoryMapFlags::empty()) {
            Ok(ptr) => ptr as *mut u8,
            Err(error) => {
                device.free_memory(memory, None);
                device.destroy_buffer(buffer, None);
                return Err(format!("dummy buffer map failed: {error:?}"));
            }
        };
        std::ptr::write_bytes(mapped, 0, size as usize);
        Ok(Self {
            buffer,
            memory,
            mapped,
            coherent: true,
            size,
        })
    }

    unsafe fn destroy(&self, device: &Device) {
        device.unmap_memory(self.memory);
        device.destroy_buffer(self.buffer, None);
        device.free_memory(self.memory, None);
    }
}

enum BindingValue {
    Uniform(vk::Buffer),
    Sampler(vk::Sampler),
    Sampled(vk::ImageView, vk::ImageLayout),
    Storage(vk::ImageView),
}

impl BindingValue {
    fn kind(&self) -> char {
        match self {
            BindingValue::Uniform(_) => 'U',
            BindingValue::Sampler(_) => 'S',
            BindingValue::Sampled(_, _) => 'T',
            BindingValue::Storage(_) => 'I',
        }
    }
}

struct DescWriter {
    expected: &'static str,
    values: Vec<BindingValue>,
}

impl DescWriter {
    fn new(expected: &'static str) -> Self {
        Self {
            expected,
            values: Vec::with_capacity(expected.len()),
        }
    }

    fn ubo(mut self, buffer: vk::Buffer) -> Self {
        self.values.push(BindingValue::Uniform(buffer));
        self
    }

    fn sampler(mut self, sampler: vk::Sampler) -> Self {
        self.values.push(BindingValue::Sampler(sampler));
        self
    }

    fn sampled(mut self, view: vk::ImageView, layout: vk::ImageLayout) -> Self {
        self.values.push(BindingValue::Sampled(view, layout));
        self
    }

    fn sampled_general(self, view: vk::ImageView) -> Self {
        self.sampled(view, vk::ImageLayout::GENERAL)
    }

    fn sampled_read(self, view: vk::ImageView) -> Self {
        self.sampled(view, vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
    }

    fn storage(mut self, view: vk::ImageView) -> Self {
        self.values.push(BindingValue::Storage(view));
        self
    }

    unsafe fn build(
        self,
        device: &Device,
        pool: vk::DescriptorPool,
        layout: vk::DescriptorSetLayout,
    ) -> Result<vk::DescriptorSet, String> {
        if self.values.len() != self.expected.len() {
            let actual: String = self.values.iter().map(|value| value.kind()).collect();
            return Err(format!(
                "descriptor binding count mismatch for {}: expected {}, got {} ({})",
                self.expected,
                self.expected.len(),
                self.values.len(),
                actual
            ));
        }
        for (index, (kind, value)) in self.expected.chars().zip(self.values.iter()).enumerate() {
            if kind != value.kind() {
                return Err(format!(
                    "descriptor binding {index} kind mismatch: expected {kind}, got {}",
                    value.kind()
                ));
            }
        }
        let set = device
            .allocate_descriptor_sets(
                &vk::DescriptorSetAllocateInfo::default()
                    .descriptor_pool(pool)
                    .set_layouts(&[layout]),
            )
            .map_err(|error| format!("descriptor set allocation failed: {error:?}"))?[0];
        let mut image_slots: Vec<Option<vk::DescriptorImageInfo>> = Vec::with_capacity(self.values.len());
        let mut buffer_slots: Vec<Option<vk::DescriptorBufferInfo>> = Vec::with_capacity(self.values.len());
        for value in &self.values {
            match value {
                BindingValue::Uniform(buffer) => {
                    image_slots.push(None);
                    buffer_slots.push(Some(
                        vk::DescriptorBufferInfo::default()
                            .buffer(*buffer)
                            .offset(0)
                            .range(std::mem::size_of::<LsfgConstants>() as u64),
                    ));
                }
                BindingValue::Sampler(sampler) => {
                    image_slots.push(Some(
                        vk::DescriptorImageInfo::default().sampler(*sampler),
                    ));
                    buffer_slots.push(None);
                }
                BindingValue::Sampled(view, layout) => {
                    image_slots.push(Some(
                        vk::DescriptorImageInfo::default()
                            .image_view(*view)
                            .image_layout(*layout),
                    ));
                    buffer_slots.push(None);
                }
                BindingValue::Storage(view) => {
                    image_slots.push(Some(
                        vk::DescriptorImageInfo::default()
                            .image_view(*view)
                            .image_layout(vk::ImageLayout::GENERAL),
                    ));
                    buffer_slots.push(None);
                }
            }
        }
        let mut writes = Vec::with_capacity(self.values.len());
        for (index, value) in self.values.iter().enumerate() {
            let descriptor_type = match value {
                BindingValue::Uniform(_) => vk::DescriptorType::UNIFORM_BUFFER,
                BindingValue::Sampler(_) => vk::DescriptorType::SAMPLER,
                BindingValue::Sampled(_, _) => vk::DescriptorType::SAMPLED_IMAGE,
                BindingValue::Storage(_) => vk::DescriptorType::STORAGE_IMAGE,
            };
            let mut write = vk::WriteDescriptorSet::default()
                .dst_set(set)
                .dst_binding(index as u32)
                .descriptor_type(descriptor_type);
            if let Some(info) = image_slots[index].as_ref() {
                write = write.image_info(std::slice::from_ref(info));
            } else if let Some(info) = buffer_slots[index].as_ref() {
                write = write.buffer_info(std::slice::from_ref(info));
            }
            writes.push(write);
        }
        device.update_descriptor_sets(&writes, &[]);
        Ok(set)
    }
}

struct AlphaRes {
    half_w: u32,
    half_h: u32,
    quarter_w: u32,
    quarter_h: u32,
    out: Vec<Vec<usize>>,
    sets: [vk::DescriptorSet; 3],
    last_sets: [vk::DescriptorSet; 3],
}

struct BetaRes {
    base_w: u32,
    base_h: u32,
    out: Vec<usize>,
    first_sets: [vk::DescriptorSet; 3],
    sets: [vk::DescriptorSet; 4],
    tail_set: vk::DescriptorSet,
}

struct GammaRes {
    width: u32,
    height: u32,
    out: usize,
    first_sets: [vk::DescriptorSet; 3],
    last_set: vk::DescriptorSet,
    mid_sets: [vk::DescriptorSet; 3],
}

struct DeltaRes {
    width: u32,
    height: u32,
    out1: usize,
    out2: usize,
    first_sets: [vk::DescriptorSet; 3],
    sixth_sets: [vk::DescriptorSet; 3],
    mid_sets: [vk::DescriptorSet; 3],
    fourth_set: vk::DescriptorSet,
    tail_sets: [vk::DescriptorSet; 3],
    ninth_set: vk::DescriptorSet,
}

struct ModeGraph {
    pool: vk::DescriptorPool,
    arena: ImageArena,
    ubos: Vec<GpuBuffer>,
    mip_ubo: usize,
    beta_ubo: usize,
    gamma_first_ubo: usize,
    delta_first_ubo: usize,
    flow_plain_ubo: usize,
    generate_ubos: [usize; PASS_PROFILES],
    resolution_inv_scale: f32,
    full_w: u32,
    full_h: u32,
    dummy_rgba8: usize,
    dummy_r8: usize,
    dummy_rgba16f: usize,
    dummy_buffer: Option<GpuBuffer>,
    mips: [usize; 7],
    mip_sets: [vk::DescriptorSet; HISTORY_SLOTS],
    mip0_sets: [vk::DescriptorSet; HISTORY_SLOTS],
    mip_chain_sets: [vk::DescriptorSet; 6],
    alphas: Vec<AlphaRes>,
    beta: Option<BetaRes>,
    gammas: Vec<GammaRes>,
    deltas: Vec<DeltaRes>,
    generate_sets: [[vk::DescriptorSet; PAIR_SLOTS]; PASS_PROFILES],
    generated: [usize; PASS_PROFILES],
}

fn groups_for(width: u32, height: u32, shift: u32) -> (u32, u32) {
    let mask = (1u32 << shift) - 1;
    (
        ((width + mask) >> shift).max(1),
        ((height + mask) >> shift).max(1),
    )
}

impl ModeGraph {
    unsafe fn build(
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        queue: vk::Queue,
        queue_family: u32,
        pipelines: &ModePipelines,
        samplers: &LsfgSamplers,
        tail_pipeline: &ComputePipeline,
        mip0_pipeline: &ComputePipeline,
        history: [vk::ImageView; HISTORY_SLOTS],
        full_w: u32,
        full_h: u32,
        flow_scale: f32,
    ) -> Result<Self, String> {
        let pool_sizes = [
            vk::DescriptorPoolSize::default()
                .ty(vk::DescriptorType::UNIFORM_BUFFER)
                .descriptor_count(420),
            vk::DescriptorPoolSize::default()
                .ty(vk::DescriptorType::SAMPLER)
                .descriptor_count(960),
            vk::DescriptorPoolSize::default()
                .ty(vk::DescriptorType::SAMPLED_IMAGE)
                .descriptor_count(3000),
            vk::DescriptorPoolSize::default()
                .ty(vk::DescriptorType::STORAGE_IMAGE)
                .descriptor_count(2100),
        ];
        let pool = device
            .create_descriptor_pool(
                &vk::DescriptorPoolCreateInfo::default()
                    .max_sets(720)
                    .pool_sizes(&pool_sizes),
                None,
            )
            .map_err(|error| format!("LSFG descriptor pool creation failed: {error:?}"))?;
        let null_set = vk::DescriptorSet::null();
        let mut graph = Self {
            pool,
            arena: ImageArena::new(),
            ubos: Vec::new(),
            mip_ubo: 0,
            beta_ubo: 0,
            gamma_first_ubo: 0,
            delta_first_ubo: 0,
            flow_plain_ubo: 0,
            generate_ubos: [0; PASS_PROFILES],
            resolution_inv_scale: 1.0 / flow_scale,
            full_w,
            full_h,
            dummy_rgba8: 0,
            dummy_r8: 0,
            dummy_rgba16f: 0,
            dummy_buffer: None,
            mips: [0; 7],
            mip_sets: [null_set; HISTORY_SLOTS],
            mip0_sets: [null_set; HISTORY_SLOTS],
            mip_chain_sets: [null_set; 6],
            alphas: Vec::new(),
            beta: None,
            gammas: Vec::new(),
            deltas: Vec::new(),
            generate_sets: [[null_set; PAIR_SLOTS]; PASS_PROFILES],
            generated: [0; PASS_PROFILES],
        };
        if let Err(error) = graph.build_inner(
            device,
            memory_properties,
            pipelines,
            samplers,
            tail_pipeline,
            mip0_pipeline,
            history,
            full_w,
            full_h,
            flow_scale,
        ) {
            graph.destroy(device);
            return Err(error);
        }
        if let Err(error) = graph.initialize_images(device, queue, queue_family) {
            graph.destroy(device);
            return Err(error);
        }
        Ok(graph)
    }

    unsafe fn build_inner(
        &mut self,
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        pipelines: &ModePipelines,
        samplers: &LsfgSamplers,
        tail_pipeline: &ComputePipeline,
        mip0_pipeline: &ComputePipeline,
        history: [vk::ImageView; HISTORY_SLOTS],
        full_w: u32,
        full_h: u32,
        flow_scale: f32,
    ) -> Result<(), String> {
        let resolution_inv_scale = 1.0 / flow_scale;
        let mip_constants = LsfgConstants::new(0.0, false, false, resolution_inv_scale);
        self.mip_ubo = self.ubos.len();
        self.ubos.push(GpuBuffer::create(device, memory_properties, &mip_constants)?);
        let beta_constants = LsfgConstants::new(0.5, false, false, resolution_inv_scale);
        self.beta_ubo = self.ubos.len();
        self.ubos.push(GpuBuffer::create(device, memory_properties, &beta_constants)?);
        let flow_timestamp = 0.5f32;
        let gamma_first = LsfgConstants::new(flow_timestamp, true, false, resolution_inv_scale);
        self.gamma_first_ubo = self.ubos.len();
        self.ubos.push(GpuBuffer::create(device, memory_properties, &gamma_first)?);
        let delta_first = LsfgConstants::new(flow_timestamp, false, true, resolution_inv_scale);
        self.delta_first_ubo = self.ubos.len();
        self.ubos.push(GpuBuffer::create(device, memory_properties, &delta_first)?);
        let flow_plain = LsfgConstants::new(flow_timestamp, false, false, resolution_inv_scale);
        self.flow_plain_ubo = self.ubos.len();
        self.ubos.push(GpuBuffer::create(device, memory_properties, &flow_plain)?);
        for pass in 0..PASS_PROFILES {
            let generate = LsfgConstants::new(flow_timestamp, false, false, resolution_inv_scale);
            self.generate_ubos[pass] = self.ubos.len();
            self.ubos.push(GpuBuffer::create(device, memory_properties, &generate)?);
        }
        self.dummy_rgba8 = self
            .arena
            .add(device, memory_properties, 1, 1, vk::Format::R8G8B8A8_UNORM)?;
        self.dummy_r8 = self
            .arena
            .add(device, memory_properties, 1, 1, vk::Format::R8_UNORM)?;
        self.dummy_rgba16f = self.arena.add(
            device,
            memory_properties,
            1,
            1,
            vk::Format::R16G16B16A16_SFLOAT,
        )?;
        self.dummy_buffer = Some(GpuBuffer::create_raw(
            device,
            memory_properties,
            256,
            vk::BufferUsageFlags::UNIFORM_BUFFER | vk::BufferUsageFlags::STORAGE_BUFFER,
        )?);
        let flow_w = ((full_w as f32) / resolution_inv_scale) as u32;
        let flow_h = ((full_h as f32) / resolution_inv_scale) as u32;
        let flow_w = flow_w.max(1);
        let flow_h = flow_h.max(1);
        for i in 0..7 {
            let w = (flow_w >> i).max(1);
            let h = (flow_h >> i).max(1);
            self.mips[i] = self
                .arena
                .add(device, memory_properties, w, h, vk::Format::R8_UNORM)?;
        }
        let mip_ubo = self.ubos[self.mip_ubo].buffer;
        for fc in 0..HISTORY_SLOTS {
            self.mip_sets[fc] = DescWriter::new(layout_spec(SLOT_MIPMAPS))
                .ubo(mip_ubo)
                .sampler(samplers.black)
                .sampled_read(history[fc])
                .storage(self.arena.view(self.mips[0]))
                .storage(self.arena.view(self.mips[1]))
                .storage(self.arena.view(self.mips[2]))
                .storage(self.arena.view(self.mips[3]))
                .storage(self.arena.view(self.mips[4]))
                .storage(self.arena.view(self.mips[5]))
                .storage(self.arena.view(self.mips[6]))
                .build(device, self.pool, pipelines.get(SLOT_MIPMAPS).set_layout)?;
        }
        let mip_ubo = self.ubos[self.mip_ubo].buffer;
        for fc in 0..HISTORY_SLOTS {
            self.mip0_sets[fc] = DescWriter::new("USTI")
                .ubo(mip_ubo)
                .sampler(samplers.black)
                .sampled_read(history[fc])
                .storage(self.arena.view(self.mips[0]))
                .build(device, self.pool, mip0_pipeline.set_layout)?;
        }
        for i in 0..6 {
            self.mip_chain_sets[i] = DescWriter::new("STI")
                .sampler(samplers.black)
                .sampled_general(self.arena.view(self.mips[i]))
                .storage(self.arena.view(self.mips[i + 1]))
                .build(device, self.pool, tail_pipeline.set_layout)?;
        }
        for level in 0..7 {
            let alpha = self
                .build_alpha(device, memory_properties, pipelines, samplers, level)
                .map_err(|error| format!("alpha{level}: {error}"))?;
            self.alphas.push(alpha);
        }
        let beta = self
            .build_beta(device, memory_properties, pipelines, samplers, tail_pipeline)
            .map_err(|error| format!("beta: {error}"))?;
        self.beta = Some(beta);
        for i in 0..7 {
            let gamma = self
                .build_gamma(device, memory_properties, pipelines, samplers, i)
                .map_err(|error| format!("gamma{i}: {error}"))?;
            self.gammas.push(gamma);
        }
        for d in 0..3 {
            let delta = self
                .build_delta(device, memory_properties, pipelines, samplers, d)
                .map_err(|error| format!("delta{d}: {error}"))?;
            self.deltas.push(delta);
        }
        for pass in 0..PASS_PROFILES {
            self.generated[pass] = self.arena.add(
                device,
                memory_properties,
                full_w,
                full_h,
                vk::Format::R8G8B8A8_UNORM,
            )?;
        }
        let gamma_final = self.gammas[6].out;
        let delta_final = &self.deltas[2];
        let delta_out1 = delta_final.out1;
        let delta_out2 = delta_final.out2;
        for pass in 0..PASS_PROFILES {
            let generate_ubo = self.ubos[self.generate_ubos[pass]].buffer;
            for prev_slot in 0..HISTORY_SLOTS {
                for curr_slot in 0..HISTORY_SLOTS {
                    let pair = prev_slot * HISTORY_SLOTS + curr_slot;
                    self.generate_sets[pass][pair] =
                        DescWriter::new(layout_spec(SLOT_GENERATE))
                            .ubo(generate_ubo)
                            .sampler(samplers.black)
                            .sampler(samplers.edge)
                            .sampled_read(history[prev_slot])
                            .sampled_read(history[curr_slot])
                            .sampled_general(self.arena.view(gamma_final))
                            .sampled_general(self.arena.view(delta_out1))
                            .sampled_general(self.arena.view(delta_out2))
                            .storage(self.arena.view(self.generated[pass]))
                            .build(device, self.pool, pipelines.get(SLOT_GENERATE).set_layout)
                        .map_err(|error| format!("generate{pass}/{prev_slot}/{curr_slot}: {error}"))?;
                }
            }
        }
        Ok(())
    }

    unsafe fn build_alpha(
        &mut self,
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        pipelines: &ModePipelines,
        samplers: &LsfgSamplers,
        level: usize,
    ) -> Result<AlphaRes, String> {
        let mip_idx = self.mips[level];
        let mip_w = self.arena.width(mip_idx);
        let mip_h = self.arena.height(mip_idx);
        let half_w = ((mip_w + 1) >> 1).max(1);
        let half_h = ((mip_h + 1) >> 1).max(1);
        let quarter_w = ((half_w + 1) >> 1).max(1);
        let quarter_h = ((half_h + 1) >> 1).max(1);
        let channels = 2usize;
        let half_channels = channels / 2;
        let rgba8 = vk::Format::R8G8B8A8_UNORM;
        let mut temp1 = Vec::with_capacity(half_channels);
        let mut temp2 = Vec::with_capacity(half_channels);
        let mut temp3 = Vec::with_capacity(channels);
        for _ in 0..half_channels {
            temp1.push(self.arena.add(device, memory_properties, half_w, half_h, rgba8)?);
        }
        for _ in 0..half_channels {
            temp2.push(self.arena.add(device, memory_properties, half_w, half_h, rgba8)?);
        }
        for _ in 0..channels {
            temp3.push(self.arena.add(device, memory_properties, quarter_w, quarter_h, rgba8)?);
        }
        let mut out = Vec::with_capacity(3);
        for _ in 0..3 {
            let mut set = Vec::with_capacity(channels);
            for _ in 0..channels {
                set.push(self.arena.add(device, memory_properties, quarter_w, quarter_h, rgba8)?);
            }
            out.push(set);
        }
        let mut step0 = DescWriter::new(layout_spec(SLOT_ALPHA0))
            .sampler(samplers.black)
            .sampled_general(self.arena.view(mip_idx));
        for idx in &temp1 {
            step0 = step0.storage(self.arena.view(*idx));
        }
        let set0 = step0.build(device, self.pool, pipelines.get(SLOT_ALPHA0).set_layout)?;
        let mut step1 = DescWriter::new(layout_spec(SLOT_ALPHA0 + 1))
            .sampler(samplers.black);
        for idx in &temp1 {
            step1 = step1.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp2 {
            step1 = step1.storage(self.arena.view(*idx));
        }
        let set1 = step1.build(device, self.pool, pipelines.get(SLOT_ALPHA0 + 1).set_layout)?;
        let mut step2 = DescWriter::new(layout_spec(SLOT_ALPHA0 + 2))
            .sampler(samplers.black);
        for idx in &temp2 {
            step2 = step2.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp3 {
            step2 = step2.storage(self.arena.view(*idx));
        }
        let set2 = step2.build(device, self.pool, pipelines.get(SLOT_ALPHA0 + 2).set_layout)?;
        let mut last_sets = [vk::DescriptorSet::null(); 3];
        for rotation in 0..3 {
            let mut writer = DescWriter::new(layout_spec(SLOT_ALPHA0 + 3))
                .sampler(samplers.black);
            for idx in &temp3 {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            for idx in &out[rotation] {
                writer = writer.storage(self.arena.view(*idx));
            }
            last_sets[rotation] = writer.build(device, self.pool, pipelines.get(SLOT_ALPHA0 + 3).set_layout)?;
        }
        Ok(AlphaRes {
            half_w,
            half_h,
            quarter_w,
            quarter_h,
            out,
            sets: [set0, set1, set2],
            last_sets,
        })
    }

    unsafe fn build_beta(
        &mut self,
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        pipelines: &ModePipelines,
        samplers: &LsfgSamplers,
        tail_pipeline: &ComputePipeline,
    ) -> Result<BetaRes, String> {
        let alpha0 = &self.alphas[0];
        let base_w = alpha0.quarter_w;
        let base_h = alpha0.quarter_h;
        let rgba8 = vk::Format::R8G8B8A8_UNORM;
        let mut temp1 = Vec::new();
        let mut temp2 = Vec::new();
        for _ in 0..2 {
            temp1.push(self.arena.add(device, memory_properties, base_w, base_h, rgba8)?);
        }
        for _ in 0..2 {
            temp2.push(self.arena.add(device, memory_properties, base_w, base_h, rgba8)?);
        }
        let mut out = Vec::new();
        for i in 0..6 {
            out.push(self.arena.add(
                device,
                memory_properties,
                (base_w >> i).max(1),
                (base_h >> i).max(1),
                vk::Format::R8_UNORM,
            )?);
        }
        let mut first_sets = [vk::DescriptorSet::null(); 3];
        for rotation in 0..3 {
            let mut writer = DescWriter::new(layout_spec(SLOT_BETA0))
                .sampler(samplers.white);
            for idx in &alpha0.out[(rotation + 1) % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            for idx in &alpha0.out[(rotation + 2) % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            for idx in &alpha0.out[rotation % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            for idx in &temp1 {
                writer = writer.storage(self.arena.view(*idx));
            }
            first_sets[rotation] = writer.build(device, self.pool, pipelines.get(SLOT_BETA0).set_layout)?;
        }
        let mut sets = [vk::DescriptorSet::null(); 4];
        let mut writer = DescWriter::new(layout_spec(SLOT_BETA0 + 1))
            .sampler(samplers.black);
        for idx in &temp1 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp2 {
            writer = writer.storage(self.arena.view(*idx));
        }
        sets[0] = writer.build(device, self.pool, pipelines.get(SLOT_BETA0 + 1).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_BETA0 + 2))
            .sampler(samplers.black);
        for idx in &temp2 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp1 {
            writer = writer.storage(self.arena.view(*idx));
        }
        sets[1] = writer.build(device, self.pool, pipelines.get(SLOT_BETA0 + 2).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_BETA0 + 3))
            .sampler(samplers.black);
        for idx in &temp1 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp2 {
            writer = writer.storage(self.arena.view(*idx));
        }
        sets[2] = writer.build(device, self.pool, pipelines.get(SLOT_BETA0 + 3).set_layout)?;
        let beta_ubo = self.ubos[self.beta_ubo].buffer;
        let mut writer = DescWriter::new(layout_spec(SLOT_BETA0 + 4))
            .ubo(beta_ubo)
            .sampler(samplers.black);
        for idx in &temp2 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &out {
            writer = writer.storage(self.arena.view(*idx));
        }
        sets[3] = writer.build(device, self.pool, pipelines.get(SLOT_BETA0 + 4).set_layout)?;
        let tail_set = DescWriter::new("STI")
            .sampler(samplers.edge)
            .sampled_general(self.arena.view(out[4]))
            .storage(self.arena.view(out[5]))
            .build(device, self.pool, tail_pipeline.set_layout)?;
        Ok(BetaRes {
            base_w,
            base_h,
            out,
            first_sets,
            sets,
            tail_set,
        })
    }

    unsafe fn build_gamma(
        &mut self,
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        pipelines: &ModePipelines,
        samplers: &LsfgSamplers,
        index: usize,
    ) -> Result<GammaRes, String> {
        let alpha = &self.alphas[6 - index];
        let width = alpha.quarter_w;
        let height = alpha.quarter_h;
        let channels = 2usize;
        let temp1_len = 3usize;
        let rgba8 = vk::Format::R8G8B8A8_UNORM;
        let mut temp1 = Vec::with_capacity(temp1_len);
        for _ in 0..temp1_len {
            temp1.push(self.arena.add(device, memory_properties, width, height, rgba8)?);
        }
        let mut temp2 = Vec::with_capacity(channels);
        for _ in 0..channels {
            temp2.push(self.arena.add(device, memory_properties, width, height, rgba8)?);
        }
        let out = self.arena.add(
            device,
            memory_properties,
            width,
            height,
            vk::Format::R16G16B16A16_SFLOAT,
        )?;
        let opt_idx = if index == 0 {
            self.dummy_rgba16f
        } else {
            self.gammas[index - 1].out
        };
        let beta = self.beta.as_ref().ok_or("beta missing while building gamma")?;
        let beta_out = beta.out[(6 - index).min(5)];
        let mut first_sets = [vk::DescriptorSet::null(); 3];
        let first_buffer = {
            let idx = if index == 0 {
                self.gamma_first_ubo
            } else {
                self.flow_plain_ubo
            };
            self.ubos[idx].buffer
        };
        let last_buffer = self.ubos[self.flow_plain_ubo].buffer;
        for rotation in 0..3 {
            let mut writer = DescWriter::new(layout_spec(SLOT_GAMMA0))
                .ubo(first_buffer)
                .sampler(samplers.white)
                .sampler(samplers.edge);
            for idx in &alpha.out[(rotation + 2) % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            for idx in &alpha.out[rotation % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            writer = writer.sampled_general(self.arena.view(opt_idx));
            for idx in temp1.iter().take(3) {
                writer = writer.storage(self.arena.view(*idx));
            }
            first_sets[rotation] =
                writer.build(device, self.pool, pipelines.get(SLOT_GAMMA0).set_layout)?;
        }
        let mut writer = DescWriter::new(layout_spec(SLOT_GAMMA0 + 4))
            .ubo(last_buffer)
            .sampler(samplers.black)
            .sampler(samplers.edge);
        for idx in &temp2 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        writer = writer
            .sampled_general(self.arena.view(opt_idx))
            .sampled_general(self.arena.view(beta_out))
            .storage(self.arena.view(out));
        let last_set =
            writer.build(device, self.pool, pipelines.get(SLOT_GAMMA0 + 4).set_layout)?;
        let mut mid_sets = [vk::DescriptorSet::null(); 3];
        let mut writer = DescWriter::new(layout_spec(SLOT_GAMMA0 + 1))
            .sampler(samplers.black);
        for idx in temp1.iter().take(3) {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp2 {
            writer = writer.storage(self.arena.view(*idx));
        }
        mid_sets[0] = writer.build(device, self.pool, pipelines.get(SLOT_GAMMA0 + 1).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_GAMMA0 + 2))
            .sampler(samplers.black);
        for idx in &temp2 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in temp1.iter().take(channels) {
            writer = writer.storage(self.arena.view(*idx));
        }
        mid_sets[1] = writer.build(device, self.pool, pipelines.get(SLOT_GAMMA0 + 2).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_GAMMA0 + 3))
            .sampler(samplers.black);
        for idx in temp1.iter().take(channels) {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp2 {
            writer = writer.storage(self.arena.view(*idx));
        }
        mid_sets[2] = writer.build(device, self.pool, pipelines.get(SLOT_GAMMA0 + 3).set_layout)?;
        Ok(GammaRes {
            width,
            height,
            out,
            first_sets,
            last_set,
            mid_sets,
        })
    }

    unsafe fn build_delta(
        &mut self,
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        pipelines: &ModePipelines,
        samplers: &LsfgSamplers,
        delta_index: usize,
    ) -> Result<DeltaRes, String> {
        let level = 4 + delta_index;
        let alpha = &self.alphas[6 - level];
        let width = alpha.quarter_w;
        let height = alpha.quarter_h;
        let channels = 2usize;
        let temp1_len = 3usize;
        let rgba8 = vk::Format::R8G8B8A8_UNORM;
        let mut temp1 = Vec::with_capacity(temp1_len);
        for _ in 0..temp1_len {
            temp1.push(self.arena.add(device, memory_properties, width, height, rgba8)?);
        }
        let mut temp2 = Vec::with_capacity(channels);
        for _ in 0..channels {
            temp2.push(self.arena.add(device, memory_properties, width, height, rgba8)?);
        }
        let half = vk::Format::R16G16B16A16_SFLOAT;
        let out1 = self.arena.add(device, memory_properties, width, height, half)?;
        let out2 = self.arena.add(device, memory_properties, width, height, half)?;
        let beta = self.beta.as_ref().ok_or("beta missing while building delta")?;
        let beta_out = beta.out[2 - delta_index];
        let opt1 = if delta_index == 0 {
            self.dummy_rgba16f
        } else {
            self.gammas[3 + delta_index].out
        };
        let opt2 = if delta_index == 0 {
            self.dummy_rgba16f
        } else {
            self.deltas[delta_index - 1].out1
        };
        let opt3 = if delta_index == 0 {
            self.dummy_rgba16f
        } else {
            self.deltas[delta_index - 1].out2
        };
        let mut first_sets = [vk::DescriptorSet::null(); 3];
        let mut sixth_sets = [vk::DescriptorSet::null(); 3];
        let mut mid_sets = [vk::DescriptorSet::null(); 3];
        let mut tail_sets = [vk::DescriptorSet::null(); 3];
        let buffer = {
            let idx = if delta_index == 0 {
                self.delta_first_ubo
            } else {
                self.flow_plain_ubo
            };
            self.ubos[idx].buffer
        };
        for rotation in 0..3 {
            let mut writer = DescWriter::new(layout_spec(SLOT_DELTA0))
                .ubo(buffer)
                .sampler(samplers.white)
                .sampler(samplers.edge);
            for idx in &alpha.out[(rotation + 2) % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            for idx in &alpha.out[rotation % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            writer = writer.sampled_general(self.arena.view(opt1));
            for idx in temp1.iter().take(3) {
                writer = writer.storage(self.arena.view(*idx));
            }
            first_sets[rotation] =
                writer.build(device, self.pool, pipelines.get(SLOT_DELTA0).set_layout)?;
            let mut writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 5))
                .ubo(buffer)
                .sampler(samplers.white)
                .sampler(samplers.edge);
            for idx in &alpha.out[(rotation + 2) % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            for idx in &alpha.out[rotation % 3] {
                writer = writer.sampled_general(self.arena.view(*idx));
            }
            writer = writer
                .sampled_general(self.arena.view(opt1))
                .sampled_general(self.arena.view(opt2));
            let storage_count = 1usize;
            for idx in temp2.iter().take(storage_count) {
                writer = writer.storage(self.arena.view(*idx));
            }
            sixth_sets[rotation] =
                writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 5).set_layout)?;
        }
        let mut writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 4))
            .ubo(buffer)
            .sampler(samplers.black)
            .sampler(samplers.edge);
        for idx in &temp2 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        writer = writer
            .sampled_general(self.arena.view(opt1))
            .sampled_general(self.arena.view(beta_out))
            .storage(self.arena.view(out1));
        let fourth_set =
            writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 4).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 9))
            .ubo(buffer)
            .sampler(samplers.black)
            .sampler(samplers.edge);
        let tail_count = 1usize;
        for idx in temp1.iter().take(tail_count) {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        writer = writer
            .sampled_general(self.arena.view(opt3))
            .storage(self.arena.view(out2));
        let ninth_set =
            writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 9).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 1))
            .sampler(samplers.black);
        for idx in temp1.iter().take(3) {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp2 {
            writer = writer.storage(self.arena.view(*idx));
        }
        mid_sets[0] = writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 1).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 2))
            .sampler(samplers.black);
        for idx in &temp2 {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in temp1.iter().take(channels) {
            writer = writer.storage(self.arena.view(*idx));
        }
        mid_sets[1] = writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 2).set_layout)?;
        let mut writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 3))
            .sampler(samplers.black);
        for idx in temp1.iter().take(channels) {
            writer = writer.sampled_general(self.arena.view(*idx));
        }
        for idx in &temp2 {
            writer = writer.storage(self.arena.view(*idx));
        }
        mid_sets[2] = writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 3).set_layout)?;
        let writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 6))
            .sampler(samplers.black)
            .sampled_general(self.arena.view(temp2[0]))
            .storage(self.arena.view(temp1[0]));
        tail_sets[0] = writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 6).set_layout)?;
        let writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 7))
            .sampler(samplers.black)
            .sampled_general(self.arena.view(temp1[0]))
            .storage(self.arena.view(temp2[0]));
        tail_sets[1] = writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 7).set_layout)?;
        let writer = DescWriter::new(layout_spec(SLOT_DELTA0 + 8))
            .sampler(samplers.black)
            .sampled_general(self.arena.view(temp2[0]))
            .storage(self.arena.view(temp1[0]));
        tail_sets[2] = writer.build(device, self.pool, pipelines.get(SLOT_DELTA0 + 8).set_layout)?;
        Ok(DeltaRes {
            width,
            height,
            out1,
            out2,
            first_sets,
            sixth_sets,
            mid_sets,
            fourth_set,
            tail_sets,
            ninth_set,
        })
    }

    unsafe fn initialize_images(
        &self,
        device: &Device,
        queue: vk::Queue,
        queue_family: u32,
    ) -> Result<(), String> {
        if self.arena.images.is_empty() {
            return Ok(());
        }
        let pool = device
            .create_command_pool(
                &vk::CommandPoolCreateInfo::default()
                    .queue_family_index(queue_family)
                    .flags(vk::CommandPoolCreateFlags::TRANSIENT),
                None,
            )
            .map_err(|error| format!("LSFG init command pool failed: {error:?}"))?;
        let result = (|| -> Result<(), String> {
            let command = device
                .allocate_command_buffers(
                    &vk::CommandBufferAllocateInfo::default()
                        .command_pool(pool)
                        .level(vk::CommandBufferLevel::PRIMARY)
                        .command_buffer_count(1),
                )
                .map_err(|error| format!("LSFG init command buffer failed: {error:?}"))?[0];
            device
                .begin_command_buffer(
                    command,
                    &vk::CommandBufferBeginInfo::default()
                        .flags(vk::CommandBufferUsageFlags::ONE_TIME_SUBMIT),
                )
                .map_err(|error| format!("LSFG init begin failed: {error:?}"))?;
            let range = vk::ImageSubresourceRange::default()
                .aspect_mask(vk::ImageAspectFlags::COLOR)
                .base_mip_level(0)
                .level_count(1)
                .base_array_layer(0)
                .layer_count(1);
            let barriers: Vec<vk::ImageMemoryBarrier> = self
                .arena
                .images
                .iter()
                .map(|image| {
                    vk::ImageMemoryBarrier::default()
                        .old_layout(vk::ImageLayout::UNDEFINED)
                        .new_layout(vk::ImageLayout::GENERAL)
                        .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .image(image.image)
                        .subresource_range(range)
                        .src_access_mask(vk::AccessFlags::empty())
                        .dst_access_mask(vk::AccessFlags::TRANSFER_WRITE)
                })
                .collect();
            device.cmd_pipeline_barrier(
                command,
                vk::PipelineStageFlags::TOP_OF_PIPE,
                vk::PipelineStageFlags::TRANSFER,
                vk::DependencyFlags::empty(),
                &[],
                &[],
                &barriers,
            );
            let clear = vk::ClearColorValue {
                float32: [0.0, 0.0, 0.0, 0.0],
            };
            for image in &self.arena.images {
                device.cmd_clear_color_image(
                    command,
                    image.image,
                    vk::ImageLayout::GENERAL,
                    &clear,
                    &[range],
                );
            }
            let to_shader = vk::MemoryBarrier::default()
                .src_access_mask(vk::AccessFlags::TRANSFER_WRITE)
                .dst_access_mask(vk::AccessFlags::SHADER_READ | vk::AccessFlags::SHADER_WRITE);
            device.cmd_pipeline_barrier(
                command,
                vk::PipelineStageFlags::TRANSFER,
                vk::PipelineStageFlags::COMPUTE_SHADER | vk::PipelineStageFlags::FRAGMENT_SHADER,
                vk::DependencyFlags::empty(),
                &[to_shader],
                &[],
                &[],
            );
            device
                .end_command_buffer(command)
                .map_err(|error| format!("LSFG init end failed: {error:?}"))?;
            let commands = [command];
            let submit = vk::SubmitInfo::default().command_buffers(&commands);
            let fence = device
                .create_fence(&vk::FenceCreateInfo::default(), None)
                .map_err(|error| format!("LSFG init fence failed: {error:?}"))?;
            let submitted = device.queue_submit(queue, &[submit], fence);
            if let Err(error) = submitted {
                device.destroy_fence(fence, None);
                return Err(format!("LSFG init submit failed: {error:?}"));
            }
            let wait = device.wait_for_fences(&[fence], true, 2_000_000_000);
            device.destroy_fence(fence, None);
            wait.map_err(|error| format!("LSFG init wait failed: {error:?}"))
        })();
        device.destroy_command_pool(pool, None);
        result
    }

    fn update_pass_timestamp(&self, device: &Device, slot: usize, timestamp: f32) {
        let pass = slot.min(PASS_PROFILES - 1);
        let timestamp = timestamp.clamp(0.0, 1.0);
        unsafe {
            self.ubos[self.generate_ubos[pass]].write(
                device,
                &LsfgConstants::new(timestamp, false, false, self.resolution_inv_scale),
            );
        }
    }

    unsafe fn destroy(&mut self, device: &Device) {
        device.destroy_descriptor_pool(self.pool, None);
        if let Some(buffer) = self.dummy_buffer.take() {
            buffer.destroy(device);
        }
        self.arena.destroy(device);
        for buffer in self.ubos.drain(..) {
            buffer.destroy(device);
        }
    }
}

unsafe fn bind_dispatch(
    device: &Device,
    command: vk::CommandBuffer,
    pipeline: &ComputePipeline,
    set: vk::DescriptorSet,
    groups_x: u32,
    groups_y: u32,
) {
    device.cmd_bind_pipeline(command, vk::PipelineBindPoint::COMPUTE, pipeline.pipeline);
    device.cmd_bind_descriptor_sets(
        command,
        vk::PipelineBindPoint::COMPUTE,
        pipeline.pipeline_layout,
        0,
        &[set],
        &[],
    );
    device.cmd_dispatch(command, groups_x.max(1), groups_y.max(1), 1);
}

unsafe fn compute_barrier(device: &Device, command: vk::CommandBuffer) {
    let barrier = vk::MemoryBarrier::default()
        .src_access_mask(vk::AccessFlags::SHADER_WRITE)
        .dst_access_mask(vk::AccessFlags::SHADER_READ);
    device.cmd_pipeline_barrier(
        command,
        vk::PipelineStageFlags::COMPUTE_SHADER,
        vk::PipelineStageFlags::COMPUTE_SHADER,
        vk::DependencyFlags::empty(),
        &[barrier],
        &[],
        &[],
    );
}

impl ModeGraph {
    unsafe fn record_analysis(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        pipelines: &ModePipelines,
        frame_index: u64,
        curr_slot: usize,
        tail_pipeline: &ComputePipeline,
        mip0_pipeline: &ComputePipeline,
    ) {
        let frame = frame_index as usize;
        let mip = &self.mips[0];
        let (mx, my) = groups_for(self.arena.width(*mip), self.arena.height(*mip), 4);
        bind_dispatch(
            device,
            command,
            mip0_pipeline,
            self.mip0_sets[curr_slot.min(HISTORY_SLOTS - 1)],
            mx,
            my,
        );
        compute_barrier(device, command);
        for i in 0..6usize {
            let dst = self.mips[i + 1];
            let (gx, gy) = groups_for(self.arena.width(dst), self.arena.height(dst), 3);
            bind_dispatch(
                device,
                command,
                tail_pipeline,
                self.mip_chain_sets[i],
                gx,
                gy,
            );
            compute_barrier(device, command);
        }
        for step in 0..4usize {
            for alpha in &self.alphas {
                let (gx, gy) = if step < 2 {
                    groups_for(alpha.half_w, alpha.half_h, 4)
                } else {
                    groups_for(alpha.quarter_w, alpha.quarter_h, 4)
                };
                let set = if step == 3 {
                    alpha.last_sets[frame % 3]
                } else {
                    alpha.sets[step]
                };
                bind_dispatch(
                    device,
                    command,
                    pipelines.get(SLOT_ALPHA0 + step),
                    set,
                    gx,
                    gy,
                );
            }
            compute_barrier(device, command);
        }
        let beta = match self.beta.as_ref() {
            Some(beta) => beta,
            None => return,
        };
        let (bx, by) = groups_for(beta.base_w, beta.base_h, 4);
        bind_dispatch(
            device,
            command,
            pipelines.get(SLOT_BETA0),
            beta.first_sets[frame % 3],
            bx,
            by,
        );
        compute_barrier(device, command);
        bind_dispatch(
            device,
            command,
            pipelines.get(SLOT_BETA0 + 1),
            beta.sets[0],
            bx,
            by,
        );
        compute_barrier(device, command);
        bind_dispatch(
            device,
            command,
            pipelines.get(SLOT_BETA0 + 2),
            beta.sets[1],
            bx,
            by,
        );
        compute_barrier(device, command);
        bind_dispatch(
            device,
            command,
            pipelines.get(SLOT_BETA0 + 3),
            beta.sets[2],
            bx,
            by,
        );
        compute_barrier(device, command);
        let beta_shift = if pipelines.beta4_tile <= 16 { 4 } else { 5 };
        let (ux, uy) = groups_for(beta.base_w, beta.base_h, beta_shift);
        bind_dispatch(
            device,
            command,
            pipelines.get(SLOT_BETA0 + 4),
            beta.sets[3],
            ux,
            uy,
        );
        compute_barrier(device, command);
        let tail_out = beta.out[5];
        let (tx, ty) = groups_for(
            self.arena.width(tail_out),
            self.arena.height(tail_out),
            3,
        );
        bind_dispatch(device, command, tail_pipeline, beta.tail_set, tx, ty);
        compute_barrier(device, command);
    }

    unsafe fn record_generate_flow(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        pipelines: &ModePipelines,
        frame_index: u64,
    ) {
        let frame = frame_index as usize;
        let rotation = frame % 3;
        for level in 0..7usize {
            let gamma = &self.gammas[level];
            let delta_opt = if level >= 4 {
                Some(&self.deltas[level - 4])
            } else {
                None
            };
            let steps = if delta_opt.is_some() { 10usize } else { 5usize };
            let (gx, gy) = groups_for(gamma.width, gamma.height, 3);
            for step in 0..steps {
                if step < 5 {
                    let (pipeline_slot, set) = match step {
                        0 => (SLOT_GAMMA0, gamma.first_sets[rotation]),
                        1 => (SLOT_GAMMA0 + 1, gamma.mid_sets[0]),
                        2 => (SLOT_GAMMA0 + 2, gamma.mid_sets[1]),
                        3 => (SLOT_GAMMA0 + 3, gamma.mid_sets[2]),
                        _ => (SLOT_GAMMA0 + 4, gamma.last_set),
                    };
                    bind_dispatch(
                        device,
                        command,
                        pipelines.get(pipeline_slot),
                        set,
                        gx,
                        gy,
                    );
                }
                if let Some(delta) = delta_opt {
                    let base = SLOT_DELTA0;
                    let (dx, dy) = groups_for(delta.width, delta.height, 3);
                    let (pipeline_slot, set) = match step {
                        0 => (base, delta.first_sets[rotation]),
                        1 => (base + 1, delta.mid_sets[0]),
                        2 => (base + 2, delta.mid_sets[1]),
                        3 => (base + 3, delta.mid_sets[2]),
                        4 => (base + 4, delta.fourth_set),
                        5 => (base + 5, delta.sixth_sets[rotation]),
                        6 => (base + 6, delta.tail_sets[0]),
                        7 => (base + 7, delta.tail_sets[1]),
                        8 => (base + 8, delta.tail_sets[2]),
                        _ => (base + 9, delta.ninth_set),
                    };
                    bind_dispatch(
                        device,
                        command,
                        pipelines.get(pipeline_slot),
                        set,
                        dx,
                        dy,
                    );
                }
                compute_barrier(device, command);
            }
        }
    }

    unsafe fn record_generate_final(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        pipelines: &ModePipelines,
        pass_index: usize,
        prev_slot: usize,
        curr_slot: usize,
    ) {
        let pass = pass_index.min(PASS_PROFILES - 1);
        let prev = prev_slot.min(HISTORY_SLOTS - 1);
        let curr = curr_slot.min(HISTORY_SLOTS - 1);
        let pair = prev * HISTORY_SLOTS + curr;
        let (fx, fy) = groups_for(self.full_w, self.full_h, 4);
        bind_dispatch(
            device,
            command,
            pipelines.get(SLOT_GENERATE),
            self.generate_sets[pass][pair],
            fx,
            fy,
        );
    }

    fn generated_view(&self, arena: &ImageArena, pass: usize) -> vk::ImageView {
        arena.view(self.generated[pass.min(PASS_PROFILES - 1)])
    }
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum LsfgPrecisionMode {
    Fp16,
    Fp32,
}

impl LsfgPrecisionMode {
    pub fn label(self) -> &'static str {
        match self {
            LsfgPrecisionMode::Fp16 => "FP16",
            LsfgPrecisionMode::Fp32 => "FP32",
        }
    }

    pub fn code(self) -> f32 {
        match self {
            LsfgPrecisionMode::Fp16 => 1.0,
            LsfgPrecisionMode::Fp32 => 2.0,
        }
    }

    fn slot_dir(self, _slot: usize) -> &'static str {
        match self {
            LsfgPrecisionMode::Fp16 => "fp16_spv",
            LsfgPrecisionMode::Fp32 => "fp32_spv",
        }
    }
}

pub struct LsfgRunner {
    precision: LsfgPrecisionMode,
    pipelines: ModePipelines,
    tail: ComputePipeline,
    mip0: ComputePipeline,
    samplers: LsfgSamplers,
    cache: vk::PipelineCache,
    cache_path: PathBuf,
    graph: Option<ModeGraph>,
    graph_key: Option<(u32, u32, u32)>,
    init_ms: f32,
    cache_loaded: bool,
    precision_fallback: bool,
}

fn shader_set_available(shader_dir: &Path, dir: &str) -> bool {
    for name in SHADER_NAMES {
        let path = shader_dir.join(dir).join(format!("{name}.spv"));
        match fs::metadata(&path) {
            Ok(meta) if meta.len() >= 20 => {}
            _ => return false,
        }
    }
    fs::metadata(shader_dir.join(dir).join("beta4.tile")).is_ok()
}

fn save_cache(device: &Device, cache: vk::PipelineCache, cache_path: &Path) {
    unsafe {
        if let Ok(data) = device.get_pipeline_cache_data(cache) {
            if data.is_empty() {
                return;
            }
            if let Some(parent) = cache_path.parent() {
                let _ = fs::create_dir_all(parent);
            }
            let _ = fs::write(cache_path, data);
        }
    }
}

impl LsfgRunner {
    pub fn new(
        device: &Device,
        shader_dir: &str,
        cache_dir: &str,
        hardware_fp16: bool,
        hardware_key: &str,
    ) -> Result<Self, String> {
        let started = Instant::now();
        let shader_root = PathBuf::from(shader_dir);
        let cache_root = PathBuf::from(cache_dir);
        let _ = fs::create_dir_all(&cache_root);
        if let Ok(entries) = fs::read_dir(&cache_root) {
            for entry in entries.flatten() {
                let name = entry.file_name().to_string_lossy().into_owned();
                let keyed = name.ends_with(".bin") || name.ends_with(".precision");
                if keyed && !name.starts_with(hardware_key) {
                    let _ = fs::remove_file(entry.path());
                }
            }
        }
        let cache_file = cache_root.join(format!("{hardware_key}.bin"));
        let precision_file = cache_root.join(format!("{hardware_key}.precision"));
        let cached_decision = fs::read_to_string(&precision_file)
            .ok()
            .map(|value| value.trim().to_string());
        let fp16_shaders = shader_set_available(&shader_root, "fp16_spv");
        let fp32_available = shader_set_available(&shader_root, "fp32_spv");
        if !fp16_shaders && !fp32_available {
            return Err("no complete LSFG 3.1P PERF shader set in shader directory".to_string());
        }
        let fp16_usable =
            hardware_fp16 && fp16_shaders && cached_decision.as_deref() != Some("fp32");
        let mut candidates: Vec<LsfgPrecisionMode> = Vec::new();
        if fp16_usable {
            candidates.push(LsfgPrecisionMode::Fp16);
        }
        if fp32_available {
            candidates.push(LsfgPrecisionMode::Fp32);
        }
        if candidates.is_empty() {
            return Err("device lacks FP16 features and no fp32 shader set is bundled".to_string());
        }
        let requested = LsfgPrecisionMode::Fp16;
        let cache_initial = fs::read(&cache_file).ok().filter(|data| !data.is_empty());
        let cache_loaded = cache_initial.is_some();
        unsafe {
            let cache = match device.create_pipeline_cache(
                &vk::PipelineCacheCreateInfo::default()
                    .initial_data(cache_initial.as_deref().unwrap_or(&[])),
                None,
            ) {
                Ok(cache) => cache,
                Err(_) => device
                    .create_pipeline_cache(&vk::PipelineCacheCreateInfo::default(), None)
                    .map_err(|error| format!("pipeline cache creation failed: {error:?}"))?,
            };
            let samplers = match create_samplers(device) {
                Ok(samplers) => samplers,
                Err(error) => {
                    device.destroy_pipeline_cache(cache, None);
                    return Err(error);
                }
            };
            let mut last_error = String::new();
            let mut chosen: Option<(LsfgPrecisionMode, ModePipelines)> = None;
            for mode in candidates {
                match ModePipelines::build(device, &shader_root, mode, cache) {
                    Ok(pipelines) => {
                        chosen = Some((mode, pipelines));
                        break;
                    }
                    Err(error) => {
                        last_error = format!("{}: {error}", mode.label());
                    }
                }
            }
            let Some((precision, pipelines)) = chosen else {
                device.destroy_sampler(samplers.edge, None);
                device.destroy_sampler(samplers.white, None);
                device.destroy_sampler(samplers.black, None);
                device.destroy_pipeline_cache(cache, None);
                return Err(format!(
                    "LSFG 3.1P pipeline creation failed for all available sets: {last_error}"
                ));
            };
            let fallback = precision != requested;
            let tail_words = match ash::util::read_spv(&mut Cursor::new(MIP_TAIL_SHADER)) {
                Ok(words) => words,
                Err(error) => {
                    pipelines.destroy(device);
                    device.destroy_sampler(samplers.edge, None);
                    device.destroy_sampler(samplers.white, None);
                    device.destroy_sampler(samplers.black, None);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(format!("mip tail shader invalid: {error}"));
                }
            };
            let tail = match create_compute_pipeline(device, &tail_words, "STI", cache) {
                Ok(pipeline) => pipeline,
                Err(error) => {
                    pipelines.destroy(device);
                    device.destroy_sampler(samplers.edge, None);
                    device.destroy_sampler(samplers.white, None);
                    device.destroy_sampler(samplers.black, None);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(format!("tail: {error}"));
                }
            };
            let mip0_words = match ash::util::read_spv(&mut Cursor::new(MIP0_SHADER)) {
                Ok(words) => words,
                Err(error) => {
                    tail.destroy(device);
                    pipelines.destroy(device);
                    device.destroy_sampler(samplers.edge, None);
                    device.destroy_sampler(samplers.white, None);
                    device.destroy_sampler(samplers.black, None);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(format!("mip0 shader invalid: {error}"));
                }
            };
            let mip0 = match create_compute_pipeline(device, &mip0_words, "USTI", cache) {
                Ok(pipeline) => pipeline,
                Err(error) => {
                    tail.destroy(device);
                    pipelines.destroy(device);
                    device.destroy_sampler(samplers.edge, None);
                    device.destroy_sampler(samplers.white, None);
                    device.destroy_sampler(samplers.black, None);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(format!("mip0: {error}"));
                }
            };
            save_cache(device, cache, &cache_file);
            let _ = fs::write(&precision_file, precision.label().to_ascii_lowercase());
            let init_ms = started.elapsed().as_secs_f32() * 1000.0;
            Ok(Self {
                precision,
                pipelines,
                tail,
                mip0,
                samplers,
                cache,
                cache_path: cache_file,
                graph: None,
                graph_key: None,
                init_ms,
                cache_loaded,
                precision_fallback: fallback,
            })
        }
    }

    pub fn pipeline_count(&self) -> usize {
        self.pipelines.items.len() + 2
    }

    pub fn cache_file_name(&self) -> String {
        self.cache_path
            .file_name()
            .map(|name| name.to_string_lossy().into_owned())
            .unwrap_or_default()
    }

    pub fn precision_label(&self) -> &'static str {
        self.precision.label()
    }

    pub fn precision_code(&self) -> f32 {
        self.precision.code()
    }

    pub fn precision_fallback(&self) -> bool {
        self.precision_fallback
    }

    pub fn init_ms(&self) -> f32 {
        self.init_ms
    }

    pub fn cache_loaded(&self) -> bool {
        self.cache_loaded
    }

    pub unsafe fn ensure_graphs(
        &mut self,
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        queue: vk::Queue,
        queue_family: u32,
        width: u32,
        height: u32,
        flow_scale: f32,
        history_views: [vk::ImageView; HISTORY_SLOTS],
    ) -> Result<bool, String> {
        let flow_scale = flow_scale.clamp(0.25, 1.0);
        let key = (width.max(1), height.max(1), flow_scale.to_bits());
        if self.graph_key == Some(key) && self.graph.is_some() {
            return Ok(false);
        }
        device.device_wait_idle().ok();
        self.destroy_graphs(device);
        let graph = ModeGraph::build(
            device,
            memory_properties,
            queue,
            queue_family,
            &self.pipelines,
            &self.samplers,
            &self.tail,
            &self.mip0,
            history_views,
            key.0,
            key.1,
            flow_scale,
        )?;
        self.graph = Some(graph);
        self.graph_key = Some(key);
        Ok(true)
    }

    pub unsafe fn destroy_graphs(&mut self, device: &Device) {
        if let Some(mut graph) = self.graph.take() {
            graph.destroy(device);
        }
        self.graph_key = None;
    }

    pub fn update_pass_timestamp(&self, device: &Device, slot: usize, timestamp: f32) {
        if let Some(graph) = self.graph.as_ref() {
            graph.update_pass_timestamp(device, slot, timestamp);
        }
    }

    pub unsafe fn record_analysis(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        frame_index: u64,
        curr_slot: usize,
    ) {
        if let Some(graph) = self.graph.as_ref() {
            graph.record_analysis(
                device,
                command,
                &self.pipelines,
                frame_index,
                curr_slot,
                &self.tail,
                &self.mip0,
            );
        }
    }

    pub unsafe fn record_generate_flow(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        frame_index: u64,
    ) {
        if let Some(graph) = self.graph.as_ref() {
            graph.record_generate_flow(
                device,
                command,
                &self.pipelines,
                frame_index,
            );
        }
    }

    pub unsafe fn record_generate_final(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        pass_index: usize,
        prev_slot: usize,
        curr_slot: usize,
    ) {
        if let Some(graph) = self.graph.as_ref() {
            graph.record_generate_final(
                device,
                command,
                &self.pipelines,
                pass_index,
                prev_slot,
                curr_slot,
            );
        }
    }

    pub fn generated_view(&self, pass_index: usize) -> Option<vk::ImageView> {
        let graph = self.graph.as_ref()?;
        Some(graph.generated_view(&graph.arena, pass_index))
    }

    pub fn generated_image(&self, pass_index: usize) -> Option<vk::Image> {
        let graph = self.graph.as_ref()?;
        Some(graph.arena.image(graph.generated[pass_index.min(PASS_PROFILES - 1)]))
    }

    pub unsafe fn destroy(&mut self, device: &Device) {
        self.destroy_graphs(device);
        save_cache(device, self.cache, &self.cache_path);
        self.pipelines.destroy(device);
        self.tail.destroy(device);
        self.mip0.destroy(device);
        device.destroy_sampler(self.samplers.edge, None);
        device.destroy_sampler(self.samplers.white, None);
        device.destroy_sampler(self.samplers.black, None);
        device.destroy_pipeline_cache(self.cache, None);
    }
}
