use std::fs;
use std::io::Cursor;
use std::path::{Path, PathBuf};
use std::sync::atomic::{AtomicU32, AtomicUsize, Ordering};
use std::time::Instant;

use ash::{vk, Device};

const HISTORY_SLOTS: usize = 3;
const PASS_PROFILES: usize = 4;
const PYR_LEVELS: usize = 4;
const FLOW_SLOTS: usize = 2;

const PYR_INIT_SHADER: &[u8] =
    include_bytes!(concat!(env!("OUT_DIR"), "/vk11_pyr_init.comp.spv"));
const PYR_DOWN_SHADER: &[u8] =
    include_bytes!(concat!(env!("OUT_DIR"), "/vk11_pyr_down.comp.spv"));
const FLOW_EST_SHADER: &[u8] =
    include_bytes!(concat!(env!("OUT_DIR"), "/vk11_flow_est.comp.spv"));
const FLOW_SMOOTH_SHADER: &[u8] =
    include_bytes!(concat!(env!("OUT_DIR"), "/vk11_flow_smooth.comp.spv"));
const SYNTH_SHADER: &[u8] =
    include_bytes!(concat!(env!("OUT_DIR"), "/vk11_synthesize.comp.spv"));

#[repr(C)]
#[derive(Clone, Copy)]
struct PyrInitPc {
    dst_size: [u32; 2],
    inv_dst_size: [f32; 2],
}

#[repr(C)]
#[derive(Clone, Copy)]
struct PyrDownPc {
    dst_size: [u32; 2],
    inv_dst_size: [f32; 2],
    inv_src_size: [f32; 2],
}

#[repr(C)]
#[derive(Clone, Copy)]
struct FlowEstPc {
    dst_size: [u32; 2],
    inv_dst_size: [f32; 2],
    inv_coarse_size: [f32; 2],
    level: i32,
    max_flow_uv: f32,
}

#[repr(C)]
#[derive(Clone, Copy)]
struct FlowSmoothPc {
    dst_size: [u32; 2],
    inv_dst_size: [f32; 2],
}

#[repr(C)]
#[derive(Clone, Copy)]
struct SynthPc {
    dst_size: [u32; 2],
    inv_dst_size: [f32; 2],
    t: f32,
    ui_threshold: f32,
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

struct GpuImage {
    image: vk::Image,
    memory: vk::DeviceMemory,
    view: vk::ImageView,
}

impl GpuImage {
    unsafe fn destroy(&self, device: &Device) {
        device.destroy_image_view(self.view, None);
        device.destroy_image(self.image, None);
        device.free_memory(self.memory, None);
    }
}

unsafe fn as_bytes<T>(value: &T) -> &[u8] {
    std::slice::from_raw_parts(value as *const T as *const u8, std::mem::size_of::<T>())
}

fn find_device_local_memory(
    properties: &vk::PhysicalDeviceMemoryProperties,
    type_bits: u32,
) -> Option<u32> {
    (0..properties.memory_type_count)
        .find(|index| {
            (type_bits & (1u32 << index)) != 0
                && properties.memory_types[*index as usize]
                    .property_flags
                    .contains(vk::MemoryPropertyFlags::DEVICE_LOCAL)
        })
        .or_else(|| (0..properties.memory_type_count).find(|index| (type_bits & (1u32 << index)) != 0))
}

unsafe fn create_image(
    device: &Device,
    memory_properties: &vk::PhysicalDeviceMemoryProperties,
    width: u32,
    height: u32,
    format: vk::Format,
    extra_usage: vk::ImageUsageFlags,
) -> Result<GpuImage, String> {
    let info = vk::ImageCreateInfo::default()
        .image_type(vk::ImageType::TYPE_2D)
        .format(format)
        .extent(vk::Extent3D {
            width: width.max(1),
            height: height.max(1),
            depth: 1,
        })
        .mip_levels(1)
        .array_layers(1)
        .samples(vk::SampleCountFlags::TYPE_1)
        .tiling(vk::ImageTiling::OPTIMAL)
        .usage(
            vk::ImageUsageFlags::STORAGE
                | vk::ImageUsageFlags::SAMPLED
                | vk::ImageUsageFlags::TRANSFER_DST
                | extra_usage,
        )
        .sharing_mode(vk::SharingMode::EXCLUSIVE)
        .initial_layout(vk::ImageLayout::UNDEFINED);
    let image = device
        .create_image(&info, None)
        .map_err(|error| format!("vk11 image create failed: {error:?}"))?;
    let requirements = device.get_image_memory_requirements(image);
    let Some(memory_type) = find_device_local_memory(memory_properties, requirements.memory_type_bits)
    else {
        device.destroy_image(image, None);
        return Err("vk11 missing device-local memory type".to_string());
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
            return Err(format!("vk11 memory alloc failed: {error:?}"));
        }
    };
    if let Err(error) = device.bind_image_memory(image, memory, 0) {
        device.free_memory(memory, None);
        device.destroy_image(image, None);
        return Err(format!("vk11 bind memory failed: {error:?}"));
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
            return Err(format!("vk11 view create failed: {error:?}"));
        }
    };
    Ok(GpuImage {
        image,
        memory,
        view,
    })
}

unsafe fn create_compute_pipeline(
    device: &Device,
    spirv: &[u8],
    spec: &str,
    push_size: u32,
    cache: vk::PipelineCache,
) -> Result<ComputePipeline, String> {
    let words = ash::util::read_spv(&mut Cursor::new(spirv))
        .map_err(|error| format!("vk11 invalid spirv: {error}"))?;
    let module = device
        .create_shader_module(&vk::ShaderModuleCreateInfo::default().code(&words), None)
        .map_err(|error| format!("vk11 shader module failed: {error:?}"))?;
    let mut bindings = Vec::with_capacity(spec.len());
    for (index, kind) in spec.chars().enumerate() {
        let descriptor_type = match kind {
            'T' => vk::DescriptorType::COMBINED_IMAGE_SAMPLER,
            'I' => vk::DescriptorType::STORAGE_IMAGE,
            _ => {
                device.destroy_shader_module(module, None);
                return Err(format!("vk11 invalid binding spec {kind}"));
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
            return Err(format!("vk11 set layout failed: {error:?}"));
        }
    };
    let push_ranges = [vk::PushConstantRange::default()
        .stage_flags(vk::ShaderStageFlags::COMPUTE)
        .offset(0)
        .size(push_size)];
    let pipeline_layout = match device.create_pipeline_layout(
        &vk::PipelineLayoutCreateInfo::default()
            .set_layouts(std::slice::from_ref(&set_layout))
            .push_constant_ranges(&push_ranges),
        None,
    ) {
        Ok(layout) => layout,
        Err(error) => {
            device.destroy_descriptor_set_layout(set_layout, None);
            device.destroy_shader_module(module, None);
            return Err(format!("vk11 pipeline layout failed: {error:?}"));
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
            Err("vk11 pipeline creation returned empty".to_string())
        }
        Err((_, error)) => {
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            Err(format!("vk11 compute pipeline failed: {error:?}"))
        }
    }
}

unsafe fn compute_barrier(device: &Device, command: vk::CommandBuffer) {
    let barrier = vk::MemoryBarrier::default()
        .src_access_mask(vk::AccessFlags::SHADER_WRITE | vk::AccessFlags::SHADER_READ)
        .dst_access_mask(vk::AccessFlags::SHADER_WRITE | vk::AccessFlags::SHADER_READ);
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

fn dispatch_groups(width: u32, height: u32) -> (u32, u32) {
    (width.div_ceil(8).max(1), height.div_ceil(8).max(1))
}

fn round_up_8(value: u32) -> u32 {
    (value + 7) & !7
}

fn load_cache(device: &Device, path: &Path) -> (vk::PipelineCache, bool) {
    let initial = fs::read(path).ok();
    let had_bytes = initial.as_ref().is_some_and(|bytes| !bytes.is_empty());
    let mut info = vk::PipelineCacheCreateInfo::default();
    if let Some(bytes) = initial.as_ref() {
        if !bytes.is_empty() {
            info = info.initial_data(bytes);
        }
    }
    if let Ok(cache) = unsafe { device.create_pipeline_cache(&info, None) } {
        return (cache, had_bytes);
    }
    let fallback = unsafe { device.create_pipeline_cache(&vk::PipelineCacheCreateInfo::default(), None) }
        .unwrap_or(vk::PipelineCache::null());
    (fallback, false)
}

fn save_cache(device: &Device, cache: vk::PipelineCache, path: &Path) {
    if cache == vk::PipelineCache::null() {
        return;
    }
    if let Ok(bytes) = unsafe { device.get_pipeline_cache_data(cache) } {
        if !bytes.is_empty() {
            if let Some(parent) = path.parent() {
                let _ = fs::create_dir_all(parent);
            }
            let _ = fs::write(path, bytes);
        }
    }
}

unsafe fn initialize_images_to_general(
    device: &Device,
    queue: vk::Queue,
    queue_family: u32,
    images: &[vk::Image],
) -> Result<(), String> {
    let pool = device
        .create_command_pool(
            &vk::CommandPoolCreateInfo::default().queue_family_index(queue_family),
            None,
        )
        .map_err(|error| format!("vk11 temp pool failed: {error:?}"))?;
    let cmd = match device.allocate_command_buffers(
        &vk::CommandBufferAllocateInfo::default()
            .command_pool(pool)
            .level(vk::CommandBufferLevel::PRIMARY)
            .command_buffer_count(1),
    ) {
        Ok(list) => list[0],
        Err(error) => {
            device.destroy_command_pool(pool, None);
            return Err(format!("vk11 temp cmd failed: {error:?}"));
        }
    };
    let begin = vk::CommandBufferBeginInfo::default()
        .flags(vk::CommandBufferUsageFlags::ONE_TIME_SUBMIT);
    if let Err(error) = device.begin_command_buffer(cmd, &begin) {
        device.destroy_command_pool(pool, None);
        return Err(format!("vk11 temp begin failed: {error:?}"));
    }
    let range = vk::ImageSubresourceRange::default()
        .aspect_mask(vk::ImageAspectFlags::COLOR)
        .base_mip_level(0)
        .level_count(1)
        .base_array_layer(0)
        .layer_count(1);
    let to_general: Vec<vk::ImageMemoryBarrier> = images
        .iter()
        .map(|&image| {
            vk::ImageMemoryBarrier::default()
                .old_layout(vk::ImageLayout::UNDEFINED)
                .new_layout(vk::ImageLayout::GENERAL)
                .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .image(image)
                .subresource_range(range)
                .dst_access_mask(vk::AccessFlags::TRANSFER_WRITE)
        })
        .collect();
    device.cmd_pipeline_barrier(
        cmd,
        vk::PipelineStageFlags::TOP_OF_PIPE,
        vk::PipelineStageFlags::TRANSFER,
        vk::DependencyFlags::empty(),
        &[],
        &[],
        &to_general,
    );
    let clear = vk::ClearColorValue {
        float32: [0.0, 0.0, 0.0, 0.0],
    };
    for &image in images {
        device.cmd_clear_color_image(cmd, image, vk::ImageLayout::GENERAL, &clear, &[range]);
    }
    let ready: Vec<vk::ImageMemoryBarrier> = images
        .iter()
        .map(|&image| {
            vk::ImageMemoryBarrier::default()
                .old_layout(vk::ImageLayout::GENERAL)
                .new_layout(vk::ImageLayout::GENERAL)
                .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .image(image)
                .subresource_range(range)
                .src_access_mask(vk::AccessFlags::TRANSFER_WRITE)
                .dst_access_mask(vk::AccessFlags::SHADER_READ | vk::AccessFlags::SHADER_WRITE)
        })
        .collect();
    device.cmd_pipeline_barrier(
        cmd,
        vk::PipelineStageFlags::TRANSFER,
        vk::PipelineStageFlags::COMPUTE_SHADER,
        vk::DependencyFlags::empty(),
        &[],
        &[],
        &ready,
    );
    if let Err(error) = device.end_command_buffer(cmd) {
        device.destroy_command_pool(pool, None);
        return Err(format!("vk11 temp end failed: {error:?}"));
    }
    let submit = vk::SubmitInfo::default().command_buffers(std::slice::from_ref(&cmd));
    let res = device
        .queue_submit(queue, &[submit], vk::Fence::null())
        .and_then(|_| device.queue_wait_idle(queue));
    device.destroy_command_pool(pool, None);
    res.map_err(|error| format!("vk11 init submit failed: {error:?}"))
}

unsafe fn write_sampled_desc(
    device: &Device,
    set: vk::DescriptorSet,
    binding: u32,
    sampler: vk::Sampler,
    view: vk::ImageView,
    layout: vk::ImageLayout,
) {
    let info = vk::DescriptorImageInfo::default()
        .sampler(sampler)
        .image_view(view)
        .image_layout(layout);
    let write = vk::WriteDescriptorSet::default()
        .dst_set(set)
        .dst_binding(binding)
        .descriptor_type(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
        .image_info(std::slice::from_ref(&info));
    device.update_descriptor_sets(&[write], &[]);
}

unsafe fn write_storage_desc(
    device: &Device,
    set: vk::DescriptorSet,
    binding: u32,
    view: vk::ImageView,
) {
    let info = vk::DescriptorImageInfo::default()
        .image_view(view)
        .image_layout(vk::ImageLayout::GENERAL);
    let write = vk::WriteDescriptorSet::default()
        .dst_set(set)
        .dst_binding(binding)
        .descriptor_type(vk::DescriptorType::STORAGE_IMAGE)
        .image_info(std::slice::from_ref(&info));
    device.update_descriptor_sets(&[write], &[]);
}

struct Vk11Graph {
    width: u32,
    height: u32,
    pyr_sizes: [(u32, u32); PYR_LEVELS],
    pyr: Vec<Vec<GpuImage>>,
    flow_levels: Vec<GpuImage>,
    flow_final: Vec<GpuImage>,
    generated: Vec<GpuImage>,
    descriptor_pool: vk::DescriptorPool,
    pyr_init_sets: [[vk::DescriptorSet; HISTORY_SLOTS]; 2],
    pyr_down_sets: [[vk::DescriptorSet; PYR_LEVELS - 1]; 2],
    flow_est_sets: [[vk::DescriptorSet; PYR_LEVELS]; 2],
    flow_smooth_sets: [vk::DescriptorSet; 2],
    synth_sets: [[[[vk::DescriptorSet; HISTORY_SLOTS]; HISTORY_SLOTS]; FLOW_SLOTS]; PASS_PROFILES],
}

impl Vk11Graph {
    #[allow(clippy::too_many_arguments)]
    unsafe fn build(
        device: &Device,
        memory_properties: &vk::PhysicalDeviceMemoryProperties,
        queue: vk::Queue,
        queue_family: u32,
        sampler: vk::Sampler,
        pyr_init: &ComputePipeline,
        pyr_down: &ComputePipeline,
        flow_est: &ComputePipeline,
        flow_smooth: &ComputePipeline,
        synthesize: &ComputePipeline,
        history_views: [vk::ImageView; HISTORY_SLOTS],
        width: u32,
        height: u32,
        flow_scale: f32,
    ) -> Result<Self, String> {
        let eff_scale = flow_scale * 0.75;
        let base_w = round_up_8(((width as f32 * eff_scale).round() as u32).clamp(160, 768));
        let base_h = round_up_8(((height as f32 * eff_scale).round() as u32).clamp(96, 432));
        let mut pyr_sizes = [(0u32, 0u32); PYR_LEVELS];
        for level in 0..PYR_LEVELS {
            pyr_sizes[level] = (
                (base_w >> level).max(16),
                (base_h >> level).max(16),
            );
        }
        let mut all_images: Vec<vk::Image> = Vec::new();
        let mut pyr: Vec<Vec<GpuImage>> = Vec::with_capacity(2);
        let mut flow_levels: Vec<GpuImage> = Vec::with_capacity(PYR_LEVELS);
        let mut flow_final: Vec<GpuImage> = Vec::with_capacity(FLOW_SLOTS);
        let mut generated: Vec<GpuImage> = Vec::with_capacity(PASS_PROFILES);
        let cleanup_all = |pyr: &Vec<Vec<GpuImage>>,
                           flow_levels: &Vec<GpuImage>,
                           flow_final: &Vec<GpuImage>,
                           generated: &Vec<GpuImage>| {
            for bank in pyr {
                for img in bank {
                    img.destroy(device);
                }
            }
            for img in flow_levels {
                img.destroy(device);
            }
            for img in flow_final {
                img.destroy(device);
            }
            for img in generated {
                img.destroy(device);
            }
        };
        for _ in 0..2 {
            let mut bank = Vec::with_capacity(PYR_LEVELS);
            for &(pw, ph) in &pyr_sizes {
                match create_image(
                    device,
                    memory_properties,
                    pw,
                    ph,
                    vk::Format::R8G8B8A8_UNORM,
                    vk::ImageUsageFlags::empty(),
                ) {
                    Ok(img) => {
                        all_images.push(img.image);
                        bank.push(img);
                    }
                    Err(error) => {
                        for item in &bank {
                            item.destroy(device);
                        }
                        cleanup_all(&pyr, &flow_levels, &flow_final, &generated);
                        return Err(error);
                    }
                }
            }
            pyr.push(bank);
        }
        for &(pw, ph) in &pyr_sizes {
            match create_image(
                device,
                memory_properties,
                pw,
                ph,
                vk::Format::R16G16B16A16_SFLOAT,
                vk::ImageUsageFlags::empty(),
            ) {
                Ok(img) => {
                    all_images.push(img.image);
                    flow_levels.push(img);
                }
                Err(error) => {
                    cleanup_all(&pyr, &flow_levels, &flow_final, &generated);
                    return Err(error);
                }
            }
        }
        for _ in 0..FLOW_SLOTS {
            match create_image(
                device,
                memory_properties,
                pyr_sizes[0].0,
                pyr_sizes[0].1,
                vk::Format::R16G16B16A16_SFLOAT,
                vk::ImageUsageFlags::empty(),
            ) {
                Ok(img) => {
                    all_images.push(img.image);
                    flow_final.push(img);
                }
                Err(error) => {
                    cleanup_all(&pyr, &flow_levels, &flow_final, &generated);
                    return Err(error);
                }
            }
        }
        for _ in 0..PASS_PROFILES {
            match create_image(
                device,
                memory_properties,
                width,
                height,
                vk::Format::R8G8B8A8_UNORM,
                vk::ImageUsageFlags::TRANSFER_SRC,
            ) {
                Ok(img) => {
                    all_images.push(img.image);
                    generated.push(img);
                }
                Err(error) => {
                    cleanup_all(&pyr, &flow_levels, &flow_final, &generated);
                    return Err(error);
                }
            }
        }
        if let Err(error) = initialize_images_to_general(device, queue, queue_family, &all_images) {
            cleanup_all(&pyr, &flow_levels, &flow_final, &generated);
            return Err(error);
        }
        let max_sets = (2 * HISTORY_SLOTS
            + 2 * (PYR_LEVELS - 1)
            + 2 * PYR_LEVELS
            + 2
            + PASS_PROFILES * FLOW_SLOTS * HISTORY_SLOTS * HISTORY_SLOTS) as u32;
        let pool_sizes = [
            vk::DescriptorPoolSize::default()
                .ty(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
                .descriptor_count(max_sets * 3),
            vk::DescriptorPoolSize::default()
                .ty(vk::DescriptorType::STORAGE_IMAGE)
                .descriptor_count(max_sets),
        ];
        let descriptor_pool = match device.create_descriptor_pool(
            &vk::DescriptorPoolCreateInfo::default()
                .max_sets(max_sets)
                .pool_sizes(&pool_sizes),
            None,
        ) {
            Ok(pool) => pool,
            Err(error) => {
                cleanup_all(&pyr, &flow_levels, &flow_final, &generated);
                return Err(format!("vk11 descriptor pool failed: {error:?}"));
            }
        };
        let alloc_one = |layout: vk::DescriptorSetLayout| -> Result<vk::DescriptorSet, String> {
            device
                .allocate_descriptor_sets(
                    &vk::DescriptorSetAllocateInfo::default()
                        .descriptor_pool(descriptor_pool)
                        .set_layouts(std::slice::from_ref(&layout)),
                )
                .map_err(|error| format!("vk11 descriptor alloc failed: {error:?}"))
                .and_then(|mut list| {
                    list.pop()
                        .ok_or_else(|| "vk11 descriptor alloc returned empty".to_string())
                })
        };
        let mut pyr_init_sets = [[vk::DescriptorSet::null(); HISTORY_SLOTS]; 2];
        let mut pyr_down_sets = [[vk::DescriptorSet::null(); PYR_LEVELS - 1]; 2];
        let mut flow_est_sets = [[vk::DescriptorSet::null(); PYR_LEVELS]; 2];
        let mut flow_smooth_sets = [vk::DescriptorSet::null(); 2];
        let mut synth_sets =
            [[[[vk::DescriptorSet::null(); HISTORY_SLOTS]; HISTORY_SLOTS]; FLOW_SLOTS]; PASS_PROFILES];
        let setup_res = (|| -> Result<(), String> {
            for parity in 0..2 {
                for slot in 0..HISTORY_SLOTS {
                    let set = alloc_one(pyr_init.set_layout)?;
                    write_sampled_desc(
                        device,
                        set,
                        0,
                        sampler,
                        history_views[slot],
                        vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL,
                    );
                    write_storage_desc(device, set, 1, pyr[parity][0].view);
                    pyr_init_sets[parity][slot] = set;
                }
                for level in 1..PYR_LEVELS {
                    let set = alloc_one(pyr_down.set_layout)?;
                    write_sampled_desc(
                        device,
                        set,
                        0,
                        sampler,
                        pyr[parity][level - 1].view,
                        vk::ImageLayout::GENERAL,
                    );
                    write_storage_desc(device, set, 1, pyr[parity][level].view);
                    pyr_down_sets[parity][level - 1] = set;
                }
                let prev_parity = parity ^ 1;
                for level in 0..PYR_LEVELS {
                    let set = alloc_one(flow_est.set_layout)?;
                    write_sampled_desc(
                        device,
                        set,
                        0,
                        sampler,
                        pyr[prev_parity][level].view,
                        vk::ImageLayout::GENERAL,
                    );
                    write_sampled_desc(
                        device,
                        set,
                        1,
                        sampler,
                        pyr[parity][level].view,
                        vk::ImageLayout::GENERAL,
                    );
                    let coarse_view = if level == PYR_LEVELS - 1 {
                        flow_final[prev_parity].view
                    } else {
                        flow_levels[level + 1].view
                    };
                    write_sampled_desc(
                        device,
                        set,
                        2,
                        sampler,
                        coarse_view,
                        vk::ImageLayout::GENERAL,
                    );
                    write_storage_desc(device, set, 3, flow_levels[level].view);
                    flow_est_sets[parity][level] = set;
                }
                let smooth_set = alloc_one(flow_smooth.set_layout)?;
                write_sampled_desc(
                    device,
                    smooth_set,
                    0,
                    sampler,
                    flow_levels[0].view,
                    vk::ImageLayout::GENERAL,
                );
                write_sampled_desc(
                    device,
                    smooth_set,
                    1,
                    sampler,
                    pyr[prev_parity][0].view,
                    vk::ImageLayout::GENERAL,
                );
                write_sampled_desc(
                    device,
                    smooth_set,
                    2,
                    sampler,
                    pyr[parity][0].view,
                    vk::ImageLayout::GENERAL,
                );
                write_storage_desc(device, smooth_set, 3, flow_final[parity].view);
                flow_smooth_sets[parity] = smooth_set;
            }
            for pass in 0..PASS_PROFILES {
                for parity in 0..FLOW_SLOTS {
                    for prev_slot in 0..HISTORY_SLOTS {
                        for curr_slot in 0..HISTORY_SLOTS {
                            let set = alloc_one(synthesize.set_layout)?;
                            write_sampled_desc(
                                device,
                                set,
                                0,
                                sampler,
                                history_views[prev_slot],
                                vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL,
                            );
                            write_sampled_desc(
                                device,
                                set,
                                1,
                                sampler,
                                history_views[curr_slot],
                                vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL,
                            );
                            write_sampled_desc(
                                device,
                                set,
                                2,
                                sampler,
                                flow_final[parity].view,
                                vk::ImageLayout::GENERAL,
                            );
                            write_storage_desc(device, set, 3, generated[pass].view);
                            synth_sets[pass][parity][prev_slot][curr_slot] = set;
                        }
                    }
                }
            }
            Ok(())
        })();
        if let Err(error) = setup_res {
            device.destroy_descriptor_pool(descriptor_pool, None);
            cleanup_all(&pyr, &flow_levels, &flow_final, &generated);
            return Err(error);
        }
        Ok(Self {
            width: width.max(1),
            height: height.max(1),
            pyr_sizes,
            pyr,
            flow_levels,
            flow_final,
            generated,
            descriptor_pool,
            pyr_init_sets,
            pyr_down_sets,
            flow_est_sets,
            flow_smooth_sets,
            synth_sets,
        })
    }

    unsafe fn destroy(&mut self, device: &Device) {
        device.destroy_descriptor_pool(self.descriptor_pool, None);
        for bank in &self.pyr {
            for img in bank {
                img.destroy(device);
            }
        }
        for img in &self.flow_levels {
            img.destroy(device);
        }
        for img in &self.flow_final {
            img.destroy(device);
        }
        for img in &self.generated {
            img.destroy(device);
        }
    }
}

pub struct Vk11FlowRunner {
    pyr_init: ComputePipeline,
    pyr_down: ComputePipeline,
    flow_est: ComputePipeline,
    flow_smooth: ComputePipeline,
    synthesize: ComputePipeline,
    sampler: vk::Sampler,
    cache: vk::PipelineCache,
    cache_path: PathBuf,
    cache_loaded: bool,
    init_ms: f32,
    timestamps: [AtomicU32; PASS_PROFILES],
    last_flow_parity: AtomicUsize,
    graph: Option<Vk11Graph>,
    graph_key: Option<(u32, u32, u32)>,
}

impl Vk11FlowRunner {
    pub fn new(device: &Device, cache_path: &str, hardware_key: &str) -> Result<Self, String> {
        let started = Instant::now();
        let resolved_cache = PathBuf::from(cache_path).join(format!("vk11_{hardware_key}.bin"));
        let (cache, cache_loaded) = load_cache(device, &resolved_cache);
        unsafe {
            let pyr_init = create_compute_pipeline(
                device,
                PYR_INIT_SHADER,
                "TI",
                std::mem::size_of::<PyrInitPc>() as u32,
                cache,
            )?;
            let pyr_down = match create_compute_pipeline(
                device,
                PYR_DOWN_SHADER,
                "TI",
                std::mem::size_of::<PyrDownPc>() as u32,
                cache,
            ) {
                Ok(p) => p,
                Err(error) => {
                    pyr_init.destroy(device);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(error);
                }
            };
            let flow_est = match create_compute_pipeline(
                device,
                FLOW_EST_SHADER,
                "TTTI",
                std::mem::size_of::<FlowEstPc>() as u32,
                cache,
            ) {
                Ok(p) => p,
                Err(error) => {
                    pyr_down.destroy(device);
                    pyr_init.destroy(device);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(error);
                }
            };
            let flow_smooth = match create_compute_pipeline(
                device,
                FLOW_SMOOTH_SHADER,
                "TTTI",
                std::mem::size_of::<FlowSmoothPc>() as u32,
                cache,
            ) {
                Ok(p) => p,
                Err(error) => {
                    flow_est.destroy(device);
                    pyr_down.destroy(device);
                    pyr_init.destroy(device);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(error);
                }
            };
            let synthesize = match create_compute_pipeline(
                device,
                SYNTH_SHADER,
                "TTTI",
                std::mem::size_of::<SynthPc>() as u32,
                cache,
            ) {
                Ok(p) => p,
                Err(error) => {
                    flow_smooth.destroy(device);
                    flow_est.destroy(device);
                    pyr_down.destroy(device);
                    pyr_init.destroy(device);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(error);
                }
            };
            let sampler = match device.create_sampler(
                &vk::SamplerCreateInfo::default()
                    .mag_filter(vk::Filter::LINEAR)
                    .min_filter(vk::Filter::LINEAR)
                    .mipmap_mode(vk::SamplerMipmapMode::NEAREST)
                    .address_mode_u(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                    .address_mode_v(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                    .address_mode_w(vk::SamplerAddressMode::CLAMP_TO_EDGE),
                None,
            ) {
                Ok(sampler) => sampler,
                Err(error) => {
                    synthesize.destroy(device);
                    flow_smooth.destroy(device);
                    flow_est.destroy(device);
                    pyr_down.destroy(device);
                    pyr_init.destroy(device);
                    device.destroy_pipeline_cache(cache, None);
                    return Err(format!("vk11 sampler failed: {error:?}"));
                }
            };
            if !cache_loaded {
                save_cache(device, cache, &resolved_cache);
            }
            let init_ms = started.elapsed().as_secs_f32() * 1000.0;
            Ok(Self {
                pyr_init,
                pyr_down,
                flow_est,
                flow_smooth,
                synthesize,
                sampler,
                cache,
                cache_path: resolved_cache,
                cache_loaded,
                init_ms,
                timestamps: [const { AtomicU32::new(0x3f00_0000) }; PASS_PROFILES],
                last_flow_parity: AtomicUsize::new(0),
                graph: None,
                graph_key: None,
            })
        }
    }

    pub fn pipeline_count(&self) -> usize {
        5
    }

    pub fn cache_file_name(&self) -> String {
        self.cache_path
            .file_name()
            .map(|name| name.to_string_lossy().into_owned())
            .unwrap_or_default()
    }

    pub fn precision_label(&self) -> &'static str {
        "VK11_FLOW"
    }

    pub fn precision_code(&self) -> f32 {
        4.0
    }

    pub fn precision_fallback(&self) -> bool {
        true
    }

    pub fn init_ms(&self) -> f32 {
        self.init_ms
    }

    pub fn cache_loaded(&self) -> bool {
        self.cache_loaded
    }

    #[allow(clippy::too_many_arguments)]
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
        let clamped_scale = flow_scale.clamp(0.25, 1.0);
        let key = (width.max(1), height.max(1), clamped_scale.to_bits());
        if self.graph_key == Some(key) && self.graph.is_some() {
            return Ok(false);
        }
        device.device_wait_idle().ok();
        self.destroy_graphs(device);
        let graph = Vk11Graph::build(
            device,
            memory_properties,
            queue,
            queue_family,
            self.sampler,
            &self.pyr_init,
            &self.pyr_down,
            &self.flow_est,
            &self.flow_smooth,
            &self.synthesize,
            history_views,
            key.0,
            key.1,
            clamped_scale,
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

    pub fn update_pass_timestamp(&self, _device: &Device, slot: usize, timestamp: f32) {
        let clamped = if timestamp.is_finite() {
            timestamp.clamp(0.0, 1.0)
        } else {
            0.5
        };
        self.timestamps[slot.min(PASS_PROFILES - 1)].store(clamped.to_bits(), Ordering::Relaxed);
    }

    pub unsafe fn record_analysis(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        frame_index: u64,
        curr_slot: usize,
    ) {
        let Some(graph) = self.graph.as_ref() else {
            return;
        };
        let parity = (frame_index as usize) & 1;
        let slot = curr_slot.min(HISTORY_SLOTS - 1);
        let (w0, h0) = graph.pyr_sizes[0];
        let init_pc = PyrInitPc {
            dst_size: [w0, h0],
            inv_dst_size: [1.0 / w0 as f32, 1.0 / h0 as f32],
        };
        device.cmd_bind_pipeline(command, vk::PipelineBindPoint::COMPUTE, self.pyr_init.pipeline);
        device.cmd_bind_descriptor_sets(
            command,
            vk::PipelineBindPoint::COMPUTE,
            self.pyr_init.pipeline_layout,
            0,
            &[graph.pyr_init_sets[parity][slot]],
            &[],
        );
        device.cmd_push_constants(
            command,
            self.pyr_init.pipeline_layout,
            vk::ShaderStageFlags::COMPUTE,
            0,
            as_bytes(&init_pc),
        );
        let (gx, gy) = dispatch_groups(w0, h0);
        device.cmd_dispatch(command, gx, gy, 1);
        for level in 1..PYR_LEVELS {
            compute_barrier(device, command);
            let (sw, sh) = graph.pyr_sizes[level - 1];
            let (dw, dh) = graph.pyr_sizes[level];
            let down_pc = PyrDownPc {
                dst_size: [dw, dh],
                inv_dst_size: [1.0 / dw as f32, 1.0 / dh as f32],
                inv_src_size: [1.0 / sw as f32, 1.0 / sh as f32],
            };
            device.cmd_bind_pipeline(
                command,
                vk::PipelineBindPoint::COMPUTE,
                self.pyr_down.pipeline,
            );
            device.cmd_bind_descriptor_sets(
                command,
                vk::PipelineBindPoint::COMPUTE,
                self.pyr_down.pipeline_layout,
                0,
                &[graph.pyr_down_sets[parity][level - 1]],
                &[],
            );
            device.cmd_push_constants(
                command,
                self.pyr_down.pipeline_layout,
                vk::ShaderStageFlags::COMPUTE,
                0,
                as_bytes(&down_pc),
            );
            let (gx, gy) = dispatch_groups(dw, dh);
            device.cmd_dispatch(command, gx, gy, 1);
        }
        compute_barrier(device, command);
    }

    pub unsafe fn record_generate_flow(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        frame_index: u64,
    ) {
        let Some(graph) = self.graph.as_ref() else {
            return;
        };
        let parity = (frame_index as usize) & 1;
        for level in (0..PYR_LEVELS).rev() {
            let (dw, dh) = graph.pyr_sizes[level];
            let (cw, ch) = if level + 1 < PYR_LEVELS {
                graph.pyr_sizes[level + 1]
            } else {
                graph.pyr_sizes[level]
            };
            let max_flow_uv = (3.5
                / graph.pyr_sizes[PYR_LEVELS - 1]
                    .0
                    .min(graph.pyr_sizes[PYR_LEVELS - 1].1) as f32)
                .clamp(0.05, 0.12);
            let est_pc = FlowEstPc {
                dst_size: [dw, dh],
                inv_dst_size: [1.0 / dw as f32, 1.0 / dh as f32],
                inv_coarse_size: [1.0 / cw as f32, 1.0 / ch as f32],
                level: level as i32,
                max_flow_uv,
            };
            device.cmd_bind_pipeline(
                command,
                vk::PipelineBindPoint::COMPUTE,
                self.flow_est.pipeline,
            );
            device.cmd_bind_descriptor_sets(
                command,
                vk::PipelineBindPoint::COMPUTE,
                self.flow_est.pipeline_layout,
                0,
                &[graph.flow_est_sets[parity][level]],
                &[],
            );
            device.cmd_push_constants(
                command,
                self.flow_est.pipeline_layout,
                vk::ShaderStageFlags::COMPUTE,
                0,
                as_bytes(&est_pc),
            );
            let (gx, gy) = dispatch_groups(dw, dh);
            device.cmd_dispatch(command, gx, gy, 1);
            compute_barrier(device, command);
        }
        let (fw, fh) = graph.pyr_sizes[0];
        let smooth_pc = FlowSmoothPc {
            dst_size: [fw, fh],
            inv_dst_size: [1.0 / fw as f32, 1.0 / fh as f32],
        };
        device.cmd_bind_pipeline(
            command,
            vk::PipelineBindPoint::COMPUTE,
            self.flow_smooth.pipeline,
        );
        device.cmd_bind_descriptor_sets(
            command,
            vk::PipelineBindPoint::COMPUTE,
            self.flow_smooth.pipeline_layout,
            0,
            &[graph.flow_smooth_sets[parity]],
            &[],
        );
        device.cmd_push_constants(
            command,
            self.flow_smooth.pipeline_layout,
            vk::ShaderStageFlags::COMPUTE,
            0,
            as_bytes(&smooth_pc),
        );
        let (gx, gy) = dispatch_groups(fw, fh);
        device.cmd_dispatch(command, gx, gy, 1);
        compute_barrier(device, command);
        self.last_flow_parity.store(parity, Ordering::Release);
    }

    pub unsafe fn record_generate_final(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        pass_index: usize,
        prev_slot: usize,
        curr_slot: usize,
    ) {
        let Some(graph) = self.graph.as_ref() else {
            return;
        };
        let pass = pass_index.min(PASS_PROFILES - 1);
        let parity = self.last_flow_parity.load(Ordering::Acquire) & 1;
        let prev = prev_slot.min(HISTORY_SLOTS - 1);
        let curr = curr_slot.min(HISTORY_SLOTS - 1);
        let t = f32::from_bits(self.timestamps[pass].load(Ordering::Relaxed)).clamp(0.0, 1.0);
        let pc = SynthPc {
            dst_size: [graph.width, graph.height],
            inv_dst_size: [1.0 / graph.width as f32, 1.0 / graph.height as f32],
            t,
            ui_threshold: 0.5,
        };
        device.cmd_bind_pipeline(
            command,
            vk::PipelineBindPoint::COMPUTE,
            self.synthesize.pipeline,
        );
        device.cmd_bind_descriptor_sets(
            command,
            vk::PipelineBindPoint::COMPUTE,
            self.synthesize.pipeline_layout,
            0,
            &[graph.synth_sets[pass][parity][prev][curr]],
            &[],
        );
        device.cmd_push_constants(
            command,
            self.synthesize.pipeline_layout,
            vk::ShaderStageFlags::COMPUTE,
            0,
            as_bytes(&pc),
        );
        let gx = graph.width.div_ceil(16).max(1);
        let gy = graph.height.div_ceil(8).max(1);
        device.cmd_dispatch(command, gx, gy, 1);
    }

    pub fn generated_view(&self, pass_index: usize) -> Option<vk::ImageView> {
        let graph = self.graph.as_ref()?;
        Some(graph.generated[pass_index.min(PASS_PROFILES - 1)].view)
    }

    pub fn generated_image(&self, pass_index: usize) -> Option<vk::Image> {
        let graph = self.graph.as_ref()?;
        Some(graph.generated[pass_index.min(PASS_PROFILES - 1)].image)
    }

    pub unsafe fn destroy(&mut self, device: &Device) {
        self.destroy_graphs(device);
        save_cache(device, self.cache, &self.cache_path);
        self.pyr_init.destroy(device);
        self.pyr_down.destroy(device);
        self.flow_est.destroy(device);
        self.flow_smooth.destroy(device);
        self.synthesize.destroy(device);
        device.destroy_sampler(self.sampler, None);
        if self.cache != vk::PipelineCache::null() {
            device.destroy_pipeline_cache(self.cache, None);
        }
    }
}

#[cfg(test)]
mod tests {
    use super::*;
    use ash::Entry;

    unsafe fn find_mem_type(
        props: &vk::PhysicalDeviceMemoryProperties,
        bits: u32,
        flags: vk::MemoryPropertyFlags,
    ) -> u32 {
        (0..props.memory_type_count)
            .find(|i| {
                (bits & (1 << i)) != 0
                    && props.memory_types[*i as usize].property_flags.contains(flags)
            })
            .expect("missing memory type")
    }

    unsafe fn create_host_buffer(
        device: &Device,
        props: &vk::PhysicalDeviceMemoryProperties,
        size: u64,
        usage: vk::BufferUsageFlags,
    ) -> (vk::Buffer, vk::DeviceMemory, *mut u8) {
        let buf = device
            .create_buffer(
                &vk::BufferCreateInfo::default()
                    .size(size)
                    .usage(usage)
                    .sharing_mode(vk::SharingMode::EXCLUSIVE),
                None,
            )
            .expect("buffer create");
        let req = device.get_buffer_memory_requirements(buf);
        let mem_type = find_mem_type(
            props,
            req.memory_type_bits,
            vk::MemoryPropertyFlags::HOST_VISIBLE | vk::MemoryPropertyFlags::HOST_COHERENT,
        );
        let mem = device
            .allocate_memory(
                &vk::MemoryAllocateInfo::default()
                    .allocation_size(req.size)
                    .memory_type_index(mem_type),
                None,
            )
            .expect("buffer alloc");
        device.bind_buffer_memory(buf, mem, 0).expect("buffer bind");
        let ptr = device
            .map_memory(mem, 0, size, vk::MemoryMapFlags::empty())
            .expect("buffer map") as *mut u8;
        (buf, mem, ptr)
    }

    unsafe fn create_history_img(
        device: &Device,
        props: &vk::PhysicalDeviceMemoryProperties,
        width: u32,
        height: u32,
    ) -> GpuImage {
        create_image(
            device,
            props,
            width,
            height,
            vk::Format::R8G8B8A8_UNORM,
            vk::ImageUsageFlags::TRANSFER_DST,
        )
        .expect("history image")
    }

    fn build_frame(width: u32, height: u32, square_x: u32) -> Vec<u8> {
        let mut pixels = vec![0u8; (width * height * 4) as usize];
        for y in 0..height {
            for x in 0..width {
                let idx = ((y * width + x) * 4) as usize;
                let bg = ((x % 64) / 8 + (y % 64) / 8) as u8;
                let mut r = 10u8.saturating_add(bg);
                let mut g = 12u8.saturating_add(bg);
                let mut b = 14u8.saturating_add(bg);
                if x >= square_x && x < square_x + 80 && y >= 240 && y < 320 {
                    r = 250;
                    g = 248;
                    b = 242;
                }
                if x >= 20 && x < 180 && y >= 20 && y < 60 {
                    r = 255;
                    g = 255;
                    b = 255;
                }
                pixels[idx] = r;
                pixels[idx + 1] = g;
                pixels[idx + 2] = b;
                pixels[idx + 3] = 255;
            }
        }
        pixels
    }

    unsafe fn submit_and_wait<F: FnOnce(vk::CommandBuffer)>(
        device: &Device,
        pool: vk::CommandPool,
        queue: vk::Queue,
        record: F,
    ) {
        let cmd = device
            .allocate_command_buffers(
                &vk::CommandBufferAllocateInfo::default()
                    .command_pool(pool)
                    .level(vk::CommandBufferLevel::PRIMARY)
                    .command_buffer_count(1),
            )
            .expect("alloc cmd")[0];
        device
            .begin_command_buffer(
                cmd,
                &vk::CommandBufferBeginInfo::default()
                    .flags(vk::CommandBufferUsageFlags::ONE_TIME_SUBMIT),
            )
            .expect("begin");
        record(cmd);
        device.end_command_buffer(cmd).expect("end");
        let submit = vk::SubmitInfo::default().command_buffers(std::slice::from_ref(&cmd));
        device.queue_submit(queue, &[submit], vk::Fence::null()).expect("submit");
        device.queue_wait_idle(queue).expect("wait");
        device.free_command_buffers(pool, &[cmd]);
    }

    #[test]
    fn vk11_gpu_end_to_end_motion_interpolation_and_timing() {
        unsafe {
            let entry = Entry::load().expect("vulkan entry");
            let app_info = vk::ApplicationInfo::default()
                .application_name(c"GameZVk11Test")
                .api_version(vk::make_api_version(0, 1, 1, 0));
            let instance = entry
                .create_instance(&vk::InstanceCreateInfo::default().application_info(&app_info), None)
                .expect("vk11 instance");
            let physical = instance
                .enumerate_physical_devices()
                .expect("enum devices")[0];
            let props = instance.get_physical_device_properties(physical);
            let mem_props = instance.get_physical_device_memory_properties(physical);
            let families = instance.get_physical_device_queue_family_properties(physical);
            let (q_idx, q_props) = families
                .iter()
                .enumerate()
                .find(|(_, f)| f.queue_flags.contains(vk::QueueFlags::COMPUTE | vk::QueueFlags::TRANSFER))
                .expect("compute queue");
            let prio = [1.0f32];
            let q_info = [vk::DeviceQueueCreateInfo::default()
                .queue_family_index(q_idx as u32)
                .queue_priorities(&prio)];
            let device = instance
                .create_device(
                    physical,
                    &vk::DeviceCreateInfo::default().queue_create_infos(&q_info),
                    None,
                )
                .expect("vk11 device");
            let queue = device.get_device_queue(q_idx as u32, 0);
            let pool = device
                .create_command_pool(
                    &vk::CommandPoolCreateInfo::default()
                        .queue_family_index(q_idx as u32)
                        .flags(vk::CommandPoolCreateFlags::RESET_COMMAND_BUFFER),
                    None,
                )
                .expect("pool");
            let cache_dir = "/data/local/tmp/vk11_test_cache";
            let _ = fs::remove_dir_all(cache_dir);
            let mut runner = Vk11FlowRunner::new(&device, cache_dir, "test").expect("runner new");
            let width = 1280u32;
            let height = 720u32;
            let hist = [
                create_history_img(&device, &mem_props, width, height),
                create_history_img(&device, &mem_props, width, height),
                create_history_img(&device, &mem_props, width, height),
            ];
            let buf_bytes = (width * height * 4) as u64;
            let (up0, up0_mem, up0_ptr) =
                create_host_buffer(&device, &mem_props, buf_bytes, vk::BufferUsageFlags::TRANSFER_SRC);
            let (up1, up1_mem, up1_ptr) =
                create_host_buffer(&device, &mem_props, buf_bytes, vk::BufferUsageFlags::TRANSFER_SRC);
            let (down, down_mem, down_ptr) =
                create_host_buffer(&device, &mem_props, buf_bytes, vk::BufferUsageFlags::TRANSFER_DST);
            let f0 = build_frame(width, height, 200);
            let f1 = build_frame(width, height, 224);
            std::ptr::copy_nonoverlapping(f0.as_ptr(), up0_ptr, f0.len());
            std::ptr::copy_nonoverlapping(f1.as_ptr(), up1_ptr, f1.len());
            let range = vk::ImageSubresourceRange::default()
                .aspect_mask(vk::ImageAspectFlags::COLOR)
                .base_mip_level(0)
                .level_count(1)
                .base_array_layer(0)
                .layer_count(1);
            let copy_region = vk::BufferImageCopy::default()
                .image_subresource(
                    vk::ImageSubresourceLayers::default()
                        .aspect_mask(vk::ImageAspectFlags::COLOR)
                        .mip_level(0)
                        .base_array_layer(0)
                        .layer_count(1),
                )
                .image_extent(vk::Extent3D {
                    width,
                    height,
                    depth: 1,
                });
            submit_and_wait(&device, pool, queue, |cmd| {
                for (img, buf) in [(hist[0].image, up0), (hist[1].image, up1), (hist[2].image, up0)] {
                    let b1 = vk::ImageMemoryBarrier::default()
                        .old_layout(vk::ImageLayout::UNDEFINED)
                        .new_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL)
                        .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .image(img)
                        .subresource_range(range)
                        .dst_access_mask(vk::AccessFlags::TRANSFER_WRITE);
                    device.cmd_pipeline_barrier(
                        cmd,
                        vk::PipelineStageFlags::TOP_OF_PIPE,
                        vk::PipelineStageFlags::TRANSFER,
                        vk::DependencyFlags::empty(),
                        &[],
                        &[],
                        &[b1],
                    );
                    device.cmd_copy_buffer_to_image(
                        cmd,
                        buf,
                        img,
                        vk::ImageLayout::TRANSFER_DST_OPTIMAL,
                        &[copy_region],
                    );
                    let b2 = vk::ImageMemoryBarrier::default()
                        .old_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL)
                        .new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                        .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .image(img)
                        .subresource_range(range)
                        .src_access_mask(vk::AccessFlags::TRANSFER_WRITE)
                        .dst_access_mask(vk::AccessFlags::SHADER_READ);
                    device.cmd_pipeline_barrier(
                        cmd,
                        vk::PipelineStageFlags::TRANSFER,
                        vk::PipelineStageFlags::COMPUTE_SHADER,
                        vk::DependencyFlags::empty(),
                        &[],
                        &[],
                        &[b2],
                    );
                }
            });
            runner
                .ensure_graphs(
                    &device,
                    &mem_props,
                    queue,
                    q_idx as u32,
                    width,
                    height,
                    0.35,
                    [hist[0].view, hist[1].view, hist[2].view],
                )
                .expect("ensure_graphs 1280x720");
            runner.update_pass_timestamp(&device, 0, 0.5);
            submit_and_wait(&device, pool, queue, |cmd| {
                runner.record_analysis(&device, cmd, 0, 0);
            });
            submit_and_wait(&device, pool, queue, |cmd| {
                runner.record_analysis(&device, cmd, 1, 1);
                runner.record_generate_flow(&device, cmd, 1);
                runner.record_generate_final(&device, cmd, 0, 0, 1);
            });
            let gen_img = runner.generated_image(0).expect("gen img");
            submit_and_wait(&device, pool, queue, |cmd| {
                let to_src = vk::ImageMemoryBarrier::default()
                    .old_layout(vk::ImageLayout::GENERAL)
                    .new_layout(vk::ImageLayout::TRANSFER_SRC_OPTIMAL)
                    .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                    .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                    .image(gen_img)
                    .subresource_range(range)
                    .src_access_mask(vk::AccessFlags::SHADER_WRITE)
                    .dst_access_mask(vk::AccessFlags::TRANSFER_READ);
                device.cmd_pipeline_barrier(
                    cmd,
                    vk::PipelineStageFlags::COMPUTE_SHADER,
                    vk::PipelineStageFlags::TRANSFER,
                    vk::DependencyFlags::empty(),
                    &[],
                    &[],
                    &[to_src],
                );
                device.cmd_copy_image_to_buffer(
                    cmd,
                    gen_img,
                    vk::ImageLayout::TRANSFER_SRC_OPTIMAL,
                    down,
                    &[copy_region],
                );
            });
            let luma_at = |x: u32, y: u32| -> f32 {
                let idx = ((y * width + x) * 4) as usize;
                let r = *down_ptr.add(idx) as f32 / 255.0;
                let g = *down_ptr.add(idx + 1) as f32 / 255.0;
                let b = *down_ptr.add(idx + 2) as f32 / 255.0;
                0.299 * r + 0.587 * g + 0.114 * b
            };
            let mid_luma = luma_at(252, 280);
            let trail_luma = luma_at(204, 280);
            let lead_luma = luma_at(300, 280);
            let hud_luma = luma_at(100, 40);
            let hud_edge_out = luma_at(184, 40);
            let sq_left = luma_at(216, 280);
            let sq_right = luma_at(288, 280);
            println!(
                "vk11_motion mid={mid_luma:.3} sqL={sq_left:.3} sqR={sq_right:.3} trail={trail_luma:.3} lead={lead_luma:.3} hud={hud_luma:.3} hudEdgeOut={hud_edge_out:.3}"
            );
            assert!(mid_luma > 0.80, "mid square missing: {mid_luma}");
            assert!(sq_left > 0.70, "left half square missing: {sq_left}");
            assert!(sq_right > 0.70, "right half square missing: {sq_right}");
            assert!(trail_luma < 0.30, "trailing edge ghosted: {trail_luma}");
            assert!(lead_luma < 0.30, "leading edge ghosted: {lead_luma}");
            assert!(hud_luma > 0.90, "static hud corrupted: {hud_luma}");
            assert!(hud_edge_out < 0.15, "static hud bled outward: {hud_edge_out}");
            for img in &hist {
                img.destroy(&device);
            }
            device.unmap_memory(up0_mem);
            device.destroy_buffer(up0, None);
            device.free_memory(up0_mem, None);
            device.unmap_memory(up1_mem);
            device.destroy_buffer(up1, None);
            device.free_memory(up1_mem, None);
            device.unmap_memory(down_mem);
            device.destroy_buffer(down, None);
            device.free_memory(down_mem, None);

            let bw = 2400u32;
            let bh = 1080u32;
            let bhist = [
                create_history_img(&device, &mem_props, bw, bh),
                create_history_img(&device, &mem_props, bw, bh),
                create_history_img(&device, &mem_props, bw, bh),
            ];
            submit_and_wait(&device, pool, queue, |cmd| {
                for img in &bhist {
                    let b = vk::ImageMemoryBarrier::default()
                        .old_layout(vk::ImageLayout::UNDEFINED)
                        .new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                        .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                        .image(img.image)
                        .subresource_range(range)
                        .dst_access_mask(vk::AccessFlags::SHADER_READ);
                    device.cmd_pipeline_barrier(
                        cmd,
                        vk::PipelineStageFlags::TOP_OF_PIPE,
                        vk::PipelineStageFlags::COMPUTE_SHADER,
                        vk::DependencyFlags::empty(),
                        &[],
                        &[],
                        &[b],
                    );
                }
            });
            runner
                .ensure_graphs(
                    &device,
                    &mem_props,
                    queue,
                    q_idx as u32,
                    bw,
                    bh,
                    0.35,
                    [bhist[0].view, bhist[1].view, bhist[2].view],
                )
                .expect("ensure_graphs 2400x1080");
            submit_and_wait(&device, pool, queue, |cmd| {
                runner.record_analysis(&device, cmd, 0, 0);
            });
            let (analysis_ms, synth_ms) = if q_props.timestamp_valid_bits > 0 {
                let qp = device
                    .create_query_pool(
                        &vk::QueryPoolCreateInfo::default()
                            .query_type(vk::QueryType::TIMESTAMP)
                            .query_count(4),
                        None,
                    )
                    .expect("query pool");
                let mut sum_a = 0.0f64;
                let mut sum_s = 0.0f64;
                let iters = 10usize;
                for i in 0..iters {
                    submit_and_wait(&device, pool, queue, |cmd| {
                        device.cmd_reset_query_pool(cmd, qp, 0, 4);
                        device.cmd_write_timestamp(cmd, vk::PipelineStageFlags::TOP_OF_PIPE, qp, 0);
                        runner.record_analysis(&device, cmd, (i + 1) as u64, (i + 1) % 3);
                        runner.record_generate_flow(&device, cmd, (i + 1) as u64);
                        device.cmd_write_timestamp(cmd, vk::PipelineStageFlags::COMPUTE_SHADER, qp, 1);
                        runner.record_generate_final(&device, cmd, 0, i % 3, (i + 1) % 3);
                        device.cmd_write_timestamp(cmd, vk::PipelineStageFlags::COMPUTE_SHADER, qp, 2);
                    });
                    let mut ticks = [0u64; 3];
                    device
                        .get_query_pool_results(qp, 0, &mut ticks, vk::QueryResultFlags::TYPE_64)
                        .expect("query results");
                    let p = props.limits.timestamp_period as f64;
                    sum_a += ticks[1].saturating_sub(ticks[0]) as f64 * p / 1e6;
                    sum_s += ticks[2].saturating_sub(ticks[1]) as f64 * p / 1e6;
                }
                device.destroy_query_pool(qp, None);
                (sum_a / iters as f64, sum_s / iters as f64)
            } else {
                let t0 = Instant::now();
                submit_and_wait(&device, pool, queue, |cmd| {
                    runner.record_analysis(&device, cmd, 1, 1);
                    runner.record_generate_flow(&device, cmd, 1);
                });
                let a = t0.elapsed().as_secs_f64() * 1000.0;
                let t1 = Instant::now();
                submit_and_wait(&device, pool, queue, |cmd| {
                    runner.record_generate_final(&device, cmd, 0, 0, 1);
                });
                let s = t1.elapsed().as_secs_f64() * 1000.0;
                (a, s)
            };
            println!(
                "vk11_gpu_bench_2400x1080 analysis_flow_ms={analysis_ms:.3} synth_ms={synth_ms:.3}"
            );
            assert!(analysis_ms < 6.0, "analysis_flow_ms exceeded budget: {analysis_ms:.3}");
            for img in &bhist {
                img.destroy(&device);
            }
            runner.destroy(&device);
            device.destroy_command_pool(pool, None);
            device.destroy_device(None);
            instance.destroy_instance(None);
            let _ = fs::remove_dir_all(cache_dir);
        }
    }
}
