use std::collections::VecDeque;
use std::ffi::{c_char, c_void, CStr};
use std::io::Cursor;
use std::time::Instant;

use ash::{vk, Device, Entry, Instance};

use crate::compositor::{
    acquire_buffer, describe_buffer, release_buffer, release_window, HardwareBufferDesc, LiveConfig,
    PushConstants,
};
use crate::lsfg_runner::LsfgRunner;
use crate::vk11_flow_runner::Vk11FlowRunner;

enum FrameGenRunner {
    Perf(LsfgRunner),
    Vk11(Vk11FlowRunner),
}

impl FrameGenRunner {
    fn pipeline_count(&self) -> usize {
        match self {
            Self::Perf(r) => r.pipeline_count(),
            Self::Vk11(r) => r.pipeline_count(),
        }
    }

    fn cache_file_name(&self) -> String {
        match self {
            Self::Perf(r) => r.cache_file_name(),
            Self::Vk11(r) => r.cache_file_name(),
        }
    }

    fn precision_label(&self) -> &'static str {
        match self {
            Self::Perf(r) => r.precision_label(),
            Self::Vk11(r) => r.precision_label(),
        }
    }

    fn precision_code(&self) -> f32 {
        match self {
            Self::Perf(r) => r.precision_code(),
            Self::Vk11(r) => r.precision_code(),
        }
    }

    fn precision_fallback(&self) -> bool {
        match self {
            Self::Perf(r) => r.precision_fallback(),
            Self::Vk11(r) => r.precision_fallback(),
        }
    }

    fn init_ms(&self) -> f32 {
        match self {
            Self::Perf(r) => r.init_ms(),
            Self::Vk11(r) => r.init_ms(),
        }
    }

    fn cache_loaded(&self) -> bool {
        match self {
            Self::Perf(r) => r.cache_loaded(),
            Self::Vk11(r) => r.cache_loaded(),
        }
    }

    #[allow(clippy::too_many_arguments)]
    unsafe fn ensure_graphs(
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
        match self {
            Self::Perf(r) => r.ensure_graphs(
                device,
                memory_properties,
                queue,
                queue_family,
                width,
                height,
                flow_scale,
                history_views,
            ),
            Self::Vk11(r) => r.ensure_graphs(
                device,
                memory_properties,
                queue,
                queue_family,
                width,
                height,
                flow_scale,
                history_views,
            ),
        }
    }

    unsafe fn destroy_graphs(&mut self, device: &Device) {
        match self {
            Self::Perf(r) => r.destroy_graphs(device),
            Self::Vk11(r) => r.destroy_graphs(device),
        }
    }

    fn update_pass_timestamp(&self, device: &Device, slot: usize, timestamp: f32) {
        match self {
            Self::Perf(r) => r.update_pass_timestamp(device, slot, timestamp),
            Self::Vk11(r) => r.update_pass_timestamp(device, slot, timestamp),
        }
    }

    unsafe fn record_analysis(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        frame_index: u64,
        curr_slot: usize,
    ) {
        match self {
            Self::Perf(r) => r.record_analysis(device, command, frame_index, curr_slot),
            Self::Vk11(r) => r.record_analysis(device, command, frame_index, curr_slot),
        }
    }

    unsafe fn record_generate_flow(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        frame_index: u64,
    ) {
        match self {
            Self::Perf(r) => r.record_generate_flow(device, command, frame_index),
            Self::Vk11(r) => r.record_generate_flow(device, command, frame_index),
        }
    }

    unsafe fn record_generate_final(
        &self,
        device: &Device,
        command: vk::CommandBuffer,
        pass_index: usize,
        prev_slot: usize,
        curr_slot: usize,
    ) {
        match self {
            Self::Perf(r) => {
                r.record_generate_final(device, command, pass_index, prev_slot, curr_slot)
            }
            Self::Vk11(r) => {
                r.record_generate_final(device, command, pass_index, prev_slot, curr_slot)
            }
        }
    }

    fn generated_view(&self, pass_index: usize) -> Option<vk::ImageView> {
        match self {
            Self::Perf(r) => r.generated_view(pass_index),
            Self::Vk11(r) => r.generated_view(pass_index),
        }
    }

    fn generated_image(&self, pass_index: usize) -> Option<vk::Image> {
        match self {
            Self::Perf(r) => r.generated_image(pass_index),
            Self::Vk11(r) => r.generated_image(pass_index),
        }
    }

    unsafe fn destroy(&mut self, device: &Device) {
        match self {
            Self::Perf(r) => r.destroy(device),
            Self::Vk11(r) => r.destroy(device),
        }
    }
}

type GetAhbProperties = unsafe extern "system" fn(
    vk::Device,
    *const c_void,
    *mut vk::AndroidHardwareBufferPropertiesANDROID,
) -> vk::Result;

const AHB_EXTENSION: &[u8] = b"VK_ANDROID_external_memory_android_hardware_buffer\0";
const DISPLAY_TIMING_EXTENSION: &[u8] = b"VK_GOOGLE_display_timing\0";
const QUEUE_FAMILY_FOREIGN_EXTENSION: &[u8] = b"VK_EXT_queue_family_foreign\0";
const QUERY_PER_COMPUTE: u32 = 3;
const QUERY_PER_DRAW: u32 = 3;
const COMPUTE_SLOTS: usize = 2;
const DRAW_SLOTS: usize = 4;
const GENERATED_SLOTS: usize = 4;
const QUERY_COUNT: u32 =
    COMPUTE_SLOTS as u32 * QUERY_PER_COMPUTE + DRAW_SLOTS as u32 * QUERY_PER_DRAW;
const FENCE_TIMEOUT_NS: u64 = 2_000_000_000;
const MAX_IMPORT_CACHE: usize = 8;
const HISTORY_SLOTS: usize = 3;
const PROBE_WIDTH: u32 = 16;
const PROBE_HEIGHT: u32 = 16;

static RUNTIME_REPORT: std::sync::OnceLock<std::sync::Mutex<String>> = std::sync::OnceLock::new();
static IMPORT_DIAG: std::sync::OnceLock<std::sync::Mutex<String>> = std::sync::OnceLock::new();
static SWAPCHAIN_DIAG: std::sync::OnceLock<std::sync::Mutex<String>> = std::sync::OnceLock::new();
static SCHED_DIAG: std::sync::OnceLock<std::sync::Mutex<String>> = std::sync::OnceLock::new();

fn store_diag(slot: &std::sync::OnceLock<std::sync::Mutex<String>>, text: String) {
    let lock = slot.get_or_init(|| std::sync::Mutex::new(String::new()));
    if let Ok(mut guard) = lock.lock() {
        *guard = text;
    }
}

fn read_diag(slot: &std::sync::OnceLock<std::sync::Mutex<String>>) -> String {
    slot.get_or_init(|| std::sync::Mutex::new(String::new()))
        .lock()
        .map(|guard| guard.clone())
        .unwrap_or_default()
}

fn store_runtime_report(text: String) {
    store_diag(&RUNTIME_REPORT, text);
}

fn store_import_diag(text: String) {
    store_diag(&IMPORT_DIAG, text);
}

fn store_swapchain_diag(text: String) {
    store_diag(&SWAPCHAIN_DIAG, text);
}

pub fn store_sched_diag(text: String) {
    store_diag(&SCHED_DIAG, text);
}

pub fn runtime_report() -> String {
    let mut report = read_diag(&RUNTIME_REPORT);
    let import_diag = read_diag(&IMPORT_DIAG);
    if !import_diag.is_empty() {
        if !report.is_empty() {
            report.push('\n');
        }
        report.push_str(&import_diag);
    }
    let swapchain_diag = read_diag(&SWAPCHAIN_DIAG);
    if !swapchain_diag.is_empty() {
        if !report.is_empty() {
            report.push('\n');
        }
        report.push_str(&swapchain_diag);
    }
    let sched_diag = read_diag(&SCHED_DIAG);
    if !sched_diag.is_empty() {
        if !report.is_empty() {
            report.push('\n');
        }
        report.push_str(&sched_diag);
    }
    report
}

fn compute_query_base(slot: usize) -> u32 {
    slot as u32 * QUERY_PER_COMPUTE
}

fn draw_query_base(slot: usize) -> u32 {
    COMPUTE_SLOTS as u32 * QUERY_PER_COMPUTE + slot as u32 * QUERY_PER_DRAW
}

extern "C" {
    fn __android_log_write(prio: i32, tag: *const c_char, text: *const c_char) -> i32;
}

pub fn log_warn(message: &str) {
    if let Ok(text) = std::ffi::CString::new(message) {
        unsafe {
            __android_log_write(5, b"GameZNative\0".as_ptr() as *const c_char, text.as_ptr());
        }
    }
}

pub fn log_frame_cost(
    average_us: u64,
    latest_us: u64,
    window_frames: u64,
    vsync_us: u64,
    submits: u64,
    dropped: u64,
    work: u64,
    presents: u64,
) {
    log_warn(&format!(
        "on_frame avg={average_us}us latest={latest_us}us ticks={window_frames} vsyncAvg={vsync_us}us submits={submits} dropped={dropped} workTicks={work} presents={presents}"
    ));
}

const VERTEX_SHADER: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/fullscreen.vert.spv"));
const PRESENT_VERTEX_SHADER: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/present.vert.spv"));
const COPY_SHADER: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/copy.frag.spv"));
const RCAS_SHADER: &[u8] = include_bytes!(concat!(env!("OUT_DIR"), "/rcas_present.frag.spv"));

struct HistoryTarget {
    image: vk::Image,
    memory: vk::DeviceMemory,
    view: vk::ImageView,
    sampler: vk::Sampler,
}

unsafe impl Send for HistoryTarget {}

struct YcbcrCopyPipeline {
    set_layout: vk::DescriptorSetLayout,
    pipeline_layout: vk::PipelineLayout,
    pipeline: vk::Pipeline,
    descriptor_pool: vk::DescriptorPool,
    descriptor_set: vk::DescriptorSet,
}

struct Frame {
    buffer: *mut c_void,
    image: vk::Image,
    memory: vk::DeviceMemory,
    view: vk::ImageView,
    sampler: vk::Sampler,
    conversion: vk::SamplerYcbcrConversion,
    has_conversion: bool,
    ycbcr_copy: Option<YcbcrCopyPipeline>,
    width: u32,
    height: u32,
}

unsafe impl Send for Frame {}

struct PresentMeta {
    present_id: u32,
    arrival_ns: i64,
    t: f32,
    real: bool,
}

pub struct VulkanCompositor {
    #[allow(dead_code)]
    entry: Entry,
    instance: Instance,
    surface_loader: ash::khr::surface::Instance,
    surface: vk::SurfaceKHR,
    physical_device: vk::PhysicalDevice,
    memory_properties: vk::PhysicalDeviceMemoryProperties,
    timestamp_period: f32,
    device: Device,
    swapchain_loader: ash::khr::swapchain::Device,
    queue: vk::Queue,
    queue_family: u32,
    swapchain: vk::SwapchainKHR,
    swapchain_format: vk::Format,
    swapchain_color_space: vk::ColorSpaceKHR,
    present_mode: vk::PresentModeKHR,
    extent: vk::Extent2D,
    render_pass: vk::RenderPass,
    copy_render_pass: vk::RenderPass,
    rcas_pipeline: vk::Pipeline,
    present_copy_pipeline: vk::Pipeline,
    rcas_layout: vk::DescriptorSetLayout,
    rcas_pipeline_layout: vk::PipelineLayout,
    rcas_history_sets: [vk::DescriptorSet; HISTORY_SLOTS],
    rcas_generated_sets: [vk::DescriptorSet; GENERATED_SLOTS],
    copy_pipeline: vk::Pipeline,
    copy_layout: vk::DescriptorSetLayout,
    copy_pipeline_layout: vk::PipelineLayout,
    copy_sets: [vk::DescriptorSet; COMPUTE_SLOTS],
    descriptor_pool: vk::DescriptorPool,
    history: Vec<HistoryTarget>,
    history_framebuffers: Vec<vk::Framebuffer>,
    history_prev: usize,
    history_curr: usize,
    history_next: usize,
    frame_seq: u64,
    draw_cycle: [u64; DRAW_SLOTS],
    upload_buffers: [*mut c_void; COMPUTE_SLOTS],
    upload_tokens: [i64; COMPUTE_SLOTS],
    copy_token_done: i64,
    gd_runs: u64,
    accepted_captures: u64,
    gen_ticks: u64,
    history_format: vk::Format,
    import_cache: std::collections::HashMap<u64, Frame>,
    frame_curr: Option<u64>,
    frame_prev: Option<u64>,
    cache_hits: u64,
    cache_misses: u64,
    command_pool: vk::CommandPool,
    compute_command_buffers: Vec<vk::CommandBuffer>,
    draw_command_buffers: Vec<vk::CommandBuffer>,
    compute_fences: Vec<vk::Fence>,
    render_fences: Vec<vk::Fence>,
    acquire_semaphores: Vec<vk::Semaphore>,
    render_finished_semaphores: Vec<vk::Semaphore>,
    acquire_timeouts: u64,
    compute_pending: Vec<bool>,
    render_pending: Vec<bool>,
    compute_index: usize,
    draw_index: usize,
    readback_slot: Option<usize>,
    surface_width: u32,
    surface_height: u32,
    pre_transform: vk::SurfaceTransformFlagsKHR,
    surface_current_transform: vk::SurfaceTransformFlagsKHR,
    suboptimal_count: u64,
    framebuffers: Vec<vk::Framebuffer>,
    image_views: Vec<vk::ImageView>,
    swapchain_images: Vec<vk::Image>,
    luma_image: vk::Image,
    luma_memory: vk::DeviceMemory,
    luma_initialized: bool,
    readback_tick: u32,
    readback_buffer: vk::Buffer,
    readback_memory: vk::DeviceMemory,
    readback_ptr: *mut u8,
    query_pool: vk::QueryPool,
    query_supported: bool,
    foreign_queue_family: u32,
    flow_ms: f32,
    gen_ms: f32,
    sharpen_ms: f32,
    gd_ms: f32,
    valid_frame_count: u32,
    non_zero_luma: bool,
    frame_signature: f32,
    last_present: Instant,
    get_ahb_properties: GetAhbProperties,
    window: *mut c_void,
    last_input_width: u32,
    last_input_height: u32,
    display_timing: Option<ash::google::display_timing::Device>,
    refresh_duration_ns: u64,
    refresh_probe: Instant,
    present_times: VecDeque<u64>,
    present_history: VecDeque<u64>,
    present_deltas: VecDeque<u64>,
    latest_actual_present_ns: u64,
    last_delta_log: Instant,
    next_present_id: u32,
    measured_out_fps: f32,
    last_timing_sample: Option<Instant>,
    nearest_sampler: vk::Sampler,
    linear_sampler: vk::Sampler,
    draw_seq: [u64; DRAW_SLOTS],
    draw_seq_counter: u64,
    timing_seq_read: u64,
    compute_seq: [u64; COMPUTE_SLOTS],
    compute_seq_counter: u64,
    compute_seq_read: u64,
    lat_first_ms: f32,
    lat_mid_ms: f32,
    lat_real_ms: f32,
    present_meta: VecDeque<PresentMeta>,
    lsfg: Option<FrameGenRunner>,
    lsfg_frames: u64,
    lsfg_analysis_frame: u64,
    lsfg_generated_count: u32,
    lsfg_cycle_active_prev: bool,
    lsfg_last_flow_scale: f32,
    lsfg_warmup: u32,
    generation_ready: bool,
    last_capture_timestamp_ns: i64,
    last_buffer_key: u64,
    duplicate_frames: u64,
    duplicate_log_seq: u64,
    sharp_push_count: u64,
}


impl VulkanCompositor {
    pub fn new(
        window: *mut c_void,
        width: u32,
        height: u32,
        shader_dir: &str,
        cache_path: &str,
    ) -> Result<Self, ()> {
        if window.is_null() {
            return Err(());
        }
        unsafe {
            let entry = match Entry::load() {
                Ok(entry) => entry,
                Err(_) => {
                    log_warn("init failed: vulkan entry load");
                    return Err(());
                }
            };
            let create_instance = |api: u32| -> Result<Instance, vk::Result> {
                let app_info = vk::ApplicationInfo::default()
                    .application_name(c"GameZ")
                    .application_version(vk::make_api_version(0, 1, 0, 0))
                    .engine_name(c"GameZ compositor")
                    .engine_version(vk::make_api_version(0, 1, 0, 0))
                    .api_version(api);
                let instance_extensions = [
                    ash::khr::surface::NAME.as_ptr(),
                    ash::khr::android_surface::NAME.as_ptr(),
                ];
                let instance_info = vk::InstanceCreateInfo::default()
                    .application_info(&app_info)
                    .enabled_layer_names(&[])
                    .enabled_extension_names(&instance_extensions);
                entry.create_instance(&instance_info, None)
            };
            let (instance, instance_is_13) = match create_instance(vk::make_api_version(0, 1, 3, 0)) {
                Ok(instance) => (instance, true),
                Err(_) => match create_instance(vk::make_api_version(0, 1, 1, 0)) {
                    Ok(instance) => (instance, false),
                    Err(_) => {
                        log_warn("init failed: create instance");
                        return Err(());
                    }
                },
            };
            let android_surface = ash::khr::android_surface::Instance::new(&entry, &instance);
            let surface_info =
                vk::AndroidSurfaceCreateInfoKHR::default().window(window as *mut c_void);
            let surface = match android_surface.create_android_surface(&surface_info, None) {
                Ok(surface) => surface,
                Err(error) => {
                    log_warn(&format!("init failed: create android surface {error:?}"));
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let surface_loader = ash::khr::surface::Instance::new(&entry, &instance);
            let devices = match instance.enumerate_physical_devices() {
                Ok(devices) => devices,
                Err(_) => {
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let mut selected: Option<(vk::PhysicalDevice, u32)> = None;
            'device_select: for physical in devices {
                let properties = instance.get_physical_device_properties(physical);
                if properties.api_version < vk::make_api_version(0, 1, 1, 0) {
                    continue;
                }
                if !has_device_extension(&instance, physical, AHB_EXTENSION) {
                    continue;
                }
                let families = instance.get_physical_device_queue_family_properties(physical);
                for (index, family) in families.iter().enumerate() {
                    if !family
                        .queue_flags
                        .contains(vk::QueueFlags::GRAPHICS | vk::QueueFlags::COMPUTE)
                    {
                        continue;
                    }
                    let present = surface_loader
                        .get_physical_device_surface_support(
                            physical,
                            index as u32,
                            surface,
                        )
                        .unwrap_or(false);
                    if present {
                        selected = Some((physical, index as u32));
                        break 'device_select;
                    }
                }
            }
            let (physical_device, queue_family) = match selected {
                Some(value) => value,
                None => {
                    log_warn("init failed: no device with AHB extension and present support");
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let memory_properties = instance.get_physical_device_memory_properties(physical_device);
            let device_properties = instance.get_physical_device_properties(physical_device);
            let timestamp_period = device_properties.limits.timestamp_period;
            let timestamp_valid = instance
                .get_physical_device_queue_family_properties(physical_device)
                .get(queue_family as usize)
                .map(|family| family.timestamp_valid_bits > 0)
                .unwrap_or(false);
            let device_api = device_properties.api_version;
            let mut query12 = vk::PhysicalDeviceVulkan12Features::default();
            let mut query16 = vk::PhysicalDevice16BitStorageFeatures::default();
            let mut query_ycbcr = vk::PhysicalDeviceSamplerYcbcrConversionFeatures::default();
            let mut query_features = vk::PhysicalDeviceFeatures2::default()
                .push_next(&mut query12)
                .push_next(&mut query16)
                .push_next(&mut query_ycbcr);
            instance.get_physical_device_features2(physical_device, &mut query_features);
            let core_features = query_features.features;
            let supports_api_12 = instance_is_13 && device_api >= vk::make_api_version(0, 1, 2, 0);
            let supports_api_13 = instance_is_13 && device_api >= vk::make_api_version(0, 1, 3, 0);
            let fp16_float = supports_api_12 && query12.shader_float16 == vk::TRUE;
            let fp16_storage = supports_api_12
                && query16.storage_buffer16_bit_access == vk::TRUE
                && query16.uniform_and_storage_buffer16_bit_access == vk::TRUE;
            let supports_fp16 = fp16_float;
            let supports_lsfg_features = supports_api_13
                && query12.vulkan_memory_model == vk::TRUE
                && query12.buffer_device_address == vk::TRUE
                && core_features.shader_storage_image_write_without_format == vk::TRUE;
            let available_extensions = instance
                .enumerate_device_extension_properties(physical_device)
                .unwrap_or_default();
            let has_extension = |name: &[u8]| -> bool {
                let wanted = CStr::from_bytes_with_nul_unchecked(name);
                available_extensions.iter().any(|property| {
                    let value = CStr::from_ptr(property.extension_name.as_ptr());
                    value == wanted
                })
            };
            let has_queue_family_foreign = has_extension(QUEUE_FAMILY_FOREIGN_EXTENSION);
            let foreign_queue_family = if has_queue_family_foreign {
                vk::QUEUE_FAMILY_FOREIGN_EXT
            } else {
                vk::QUEUE_FAMILY_EXTERNAL
            };
            let has_display_timing = has_extension(DISPLAY_TIMING_EXTENSION);
            let vendor_id = device_properties.vendor_id;
            let device_id = device_properties.device_id;
            let driver_version = device_properties.driver_version;
            let device_name = CStr::from_ptr(device_properties.device_name.as_ptr())
                .to_string_lossy()
                .into_owned();
            let hardware_key = format!("{vendor_id}_{device_id}_{driver_version}");
            let format_check = check_lsfg_formats(&instance, physical_device);
            let vk11_format_check = check_vk11_formats(&instance, physical_device);
            let (flow_tier, flow_scale) = recommended_flow_scale(vendor_id, &device_name, width.max(height));
            let mut active_extensions = vec!["swapchain", "ahb"];
            if has_display_timing {
                active_extensions.push("display_timing");
            }
            if has_queue_family_foreign {
                active_extensions.push("queue_family_foreign");
            }
            log_warn(&format!(
                "caps gpu=\"{}\" vendor={:#06x} device={:#06x} driver={} api={}.{}.{} ext=[{}] robustness2=absent queueFamily={} displayTiming={} fp16={} float16={} storage16={} lsfgApi={} storageWriteNoFmt={} vmm={} bda={} tier={} flowScale={:.2} formats={} tsPeriod={:.3}",
                device_name,
                vendor_id,
                device_id,
                driver_version,
                (device_api >> 22) & 0x7f,
                (device_api >> 12) & 0x3ff,
                device_api & 0xfff,
                active_extensions.join(","),
                if has_queue_family_foreign { "foreign_ext" } else { "external" },
                has_display_timing,
                supports_fp16,
                fp16_float,
                fp16_storage,
                supports_api_13,
                core_features.shader_storage_image_write_without_format == vk::TRUE,
                query12.vulkan_memory_model == vk::TRUE,
                query12.buffer_device_address == vk::TRUE,
                flow_tier,
                flow_scale,
                format_error(&format_check).unwrap_or("ok"),
                timestamp_period
            ));
            let queue_priority = [1.0f32];
            let queue_infos = [vk::DeviceQueueCreateInfo::default()
                .queue_family_index(queue_family)
                .queue_priorities(&queue_priority)];
            let mut device_extensions = vec![
                ash::khr::swapchain::NAME.as_ptr(),
                AHB_EXTENSION.as_ptr() as *const c_char,
            ];
            if has_display_timing {
                device_extensions.push(DISPLAY_TIMING_EXTENSION.as_ptr() as *const c_char);
            }
            if has_queue_family_foreign {
                device_extensions.push(QUEUE_FAMILY_FOREIGN_EXTENSION.as_ptr() as *const c_char);
            }
            let mut features_ycbcr = vk::PhysicalDeviceSamplerYcbcrConversionFeatures::default()
                .sampler_ycbcr_conversion(query_ycbcr.sampler_ycbcr_conversion == vk::TRUE);
            let mut features12 = vk::PhysicalDeviceVulkan12Features::default();
            let has_16bit_storage = query16.storage_buffer16_bit_access == vk::TRUE
                || query16.uniform_and_storage_buffer16_bit_access == vk::TRUE;
            let mut features16 = vk::PhysicalDevice16BitStorageFeatures::default()
                .storage_buffer16_bit_access(query16.storage_buffer16_bit_access == vk::TRUE)
                .uniform_and_storage_buffer16_bit_access(
                    query16.uniform_and_storage_buffer16_bit_access == vk::TRUE,
                );
            let mut core_enabled = vk::PhysicalDeviceFeatures::default();
            core_enabled.shader_storage_image_write_without_format =
                core_features.shader_storage_image_write_without_format;
            core_enabled.shader_storage_image_read_without_format =
                core_features.shader_storage_image_read_without_format;
            if supports_api_12 {
                features12 = features12
                    .shader_float16(fp16_float)
                    .vulkan_memory_model(query12.vulkan_memory_model == vk::TRUE)
                    .vulkan_memory_model_device_scope(
                        query12.vulkan_memory_model_device_scope == vk::TRUE,
                    )
                    .buffer_device_address(query12.buffer_device_address == vk::TRUE);
            }
            let mut device_info = vk::DeviceCreateInfo::default()
                .queue_create_infos(&queue_infos)
                .enabled_extension_names(&device_extensions)
                .enabled_features(&core_enabled);
            if query_ycbcr.sampler_ycbcr_conversion == vk::TRUE {
                device_info = device_info.push_next(&mut features_ycbcr);
            }
            if has_16bit_storage {
                device_info = device_info.push_next(&mut features16);
            }
            if supports_api_12 {
                device_info = device_info.push_next(&mut features12);
            }
            let device = match instance.create_device(physical_device, &device_info, None) {
                Ok(device) => device,
                Err(error) => {
                    log_warn(&format!("init failed: create device {error:?}"));
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let queue = device.get_device_queue(queue_family, 0);
            let swapchain_loader = ash::khr::swapchain::Device::new(&instance, &device);
            let caps = match surface_loader
                .get_physical_device_surface_capabilities(physical_device, surface)
            {
                Ok(caps) => caps,
                Err(_) => {
                    device.destroy_device(None);
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let formats = match surface_loader
                .get_physical_device_surface_formats(physical_device, surface)
            {
                Ok(formats) => formats,
                Err(error) => {
                    log_warn(&format!("init failed: surface formats {error:?}"));
                    return Err(());
                }
            };
            let format = choose_format(&formats);
            let present_modes = surface_loader
                .get_physical_device_surface_present_modes(physical_device, surface)
                .unwrap_or_default();
            let present_mode = choose_present_mode(&present_modes);
            let pre_transform = choose_pre_transform(&caps);
            let extent = choose_extent(&caps, width, height, pre_transform);
            let image_count = choose_image_count(&caps);
            let composite_alpha = choose_composite_alpha(&caps);
            let swapchain_info = vk::SwapchainCreateInfoKHR::default()
                .surface(surface)
                .min_image_count(image_count)
                .image_format(format.format)
                .image_color_space(format.color_space)
                .image_extent(extent)
                .image_array_layers(1)
                .image_usage(
                    vk::ImageUsageFlags::COLOR_ATTACHMENT | vk::ImageUsageFlags::TRANSFER_SRC,
                )
                .image_sharing_mode(vk::SharingMode::EXCLUSIVE)
                .pre_transform(pre_transform)
                .composite_alpha(composite_alpha)
                .present_mode(present_mode)
                .clipped(true);
            let swapchain = match swapchain_loader.create_swapchain(&swapchain_info, None) {
                Ok(swapchain) => swapchain,
                Err(error) => {
                    log_warn(&format!("init failed: create swapchain {error:?}"));
                    device.destroy_device(None);
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let swapchain_images = match swapchain_loader.get_swapchain_images(swapchain) {
                Ok(images) => images,
                Err(_) => {
                    swapchain_loader.destroy_swapchain(swapchain, None);
                    device.destroy_device(None);
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let attachment = vk::AttachmentDescription::default()
                .format(format.format)
                .samples(vk::SampleCountFlags::TYPE_1)
                .load_op(vk::AttachmentLoadOp::DONT_CARE)
                .store_op(vk::AttachmentStoreOp::STORE)
                .stencil_load_op(vk::AttachmentLoadOp::DONT_CARE)
                .stencil_store_op(vk::AttachmentStoreOp::DONT_CARE)
                .initial_layout(vk::ImageLayout::UNDEFINED)
                .final_layout(vk::ImageLayout::PRESENT_SRC_KHR);
            let color_reference = [vk::AttachmentReference::default()
                .attachment(0)
                .layout(vk::ImageLayout::COLOR_ATTACHMENT_OPTIMAL)];
            let subpass = vk::SubpassDescription::default()
                .pipeline_bind_point(vk::PipelineBindPoint::GRAPHICS)
                .color_attachments(&color_reference);
            let dependency = vk::SubpassDependency::default()
                .src_subpass(vk::SUBPASS_EXTERNAL)
                .dst_subpass(0)
                .src_stage_mask(vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT)
                .dst_stage_mask(vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT)
                .dst_access_mask(vk::AccessFlags::COLOR_ATTACHMENT_WRITE);
            let attachments = [attachment];
            let subpasses = [subpass];
            let dependencies = [dependency];
            let render_pass_info = vk::RenderPassCreateInfo::default()
                .attachments(&attachments)
                .subpasses(&subpasses)
                .dependencies(&dependencies);
            let render_pass = match device.create_render_pass(&render_pass_info, None) {
                Ok(render_pass) => render_pass,
                Err(_) => {
                    swapchain_loader.destroy_swapchain(swapchain, None);
                    device.destroy_device(None);
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let history_format = vk::Format::R8G8B8A8_UNORM;
            let copy_attachment = vk::AttachmentDescription::default()
                .format(history_format)
                .samples(vk::SampleCountFlags::TYPE_1)
                .load_op(vk::AttachmentLoadOp::DONT_CARE)
                .store_op(vk::AttachmentStoreOp::STORE)
                .stencil_load_op(vk::AttachmentLoadOp::DONT_CARE)
                .stencil_store_op(vk::AttachmentStoreOp::DONT_CARE)
                .initial_layout(vk::ImageLayout::UNDEFINED)
                .final_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL);
            let copy_color_reference = [vk::AttachmentReference::default()
                .attachment(0)
                .layout(vk::ImageLayout::COLOR_ATTACHMENT_OPTIMAL)];
            let copy_subpass = vk::SubpassDescription::default()
                .pipeline_bind_point(vk::PipelineBindPoint::GRAPHICS)
                .color_attachments(&copy_color_reference);
            let copy_attachments = [copy_attachment];
            let copy_subpasses = [copy_subpass];
            let copy_render_pass = match device.create_render_pass(
                &vk::RenderPassCreateInfo::default()
                    .attachments(&copy_attachments)
                    .subpasses(&copy_subpasses),
                None,
            ) {
                Ok(pass) => pass,
                Err(_) => {
                    device.destroy_render_pass(render_pass, None);
                    swapchain_loader.destroy_swapchain(swapchain, None);
                    device.destroy_device(None);
                    surface_loader.destroy_surface(surface, None);
                    instance.destroy_instance(None);
                    return Err(());
                }
            };
            let view_range = vk::ImageSubresourceRange::default()
                .aspect_mask(vk::ImageAspectFlags::COLOR)
                .base_mip_level(0)
                .level_count(1)
                .base_array_layer(0)
                .layer_count(1);
            let mut image_views = Vec::with_capacity(swapchain_images.len());
            for image in &swapchain_images {
                let view_info = vk::ImageViewCreateInfo::default()
                    .image(*image)
                    .view_type(vk::ImageViewType::TYPE_2D)
                    .format(format.format)
                    .subresource_range(view_range);
                image_views.push(device.create_image_view(&view_info, None).map_err(|_| ())?);
            }
            let mut framebuffers = Vec::with_capacity(image_views.len());
            for view in &image_views {
                let view_attachments = [*view];
                let framebuffer_info = vk::FramebufferCreateInfo::default()
                    .render_pass(render_pass)
                    .attachments(&view_attachments)
                    .width(extent.width)
                    .height(extent.height)
                    .layers(1);
                framebuffers.push(device.create_framebuffer(&framebuffer_info, None).map_err(|_| ())?);
            }
            let push_ranges = [vk::PushConstantRange::default()
                .stage_flags(vk::ShaderStageFlags::VERTEX | vk::ShaderStageFlags::FRAGMENT)
                .offset(0)
                .size(std::mem::size_of::<PushConstants>() as u32)];
            let image_binding = |binding: u32| {
                vk::DescriptorSetLayoutBinding::default()
                    .binding(binding)
                    .descriptor_type(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
                    .descriptor_count(1)
                    .stage_flags(vk::ShaderStageFlags::FRAGMENT)
            };
            let rcas_bindings = [image_binding(0)];
            let rcas_layout = device
                .create_descriptor_set_layout(
                    &vk::DescriptorSetLayoutCreateInfo::default().bindings(&rcas_bindings),
                    None,
                )
                .map_err(|_| ())?;
            let rcas_pipeline_layout = device
                .create_pipeline_layout(
                    &vk::PipelineLayoutCreateInfo::default()
                        .set_layouts(&[rcas_layout])
                        .push_constant_ranges(&push_ranges),
                    None,
                )
                .map_err(|_| ())?;
            let copy_bindings = [image_binding(0)];
            let copy_layout = device
                .create_descriptor_set_layout(
                    &vk::DescriptorSetLayoutCreateInfo::default().bindings(&copy_bindings),
                    None,
                )
                .map_err(|_| ())?;
            let copy_pipeline_layout = device
                .create_pipeline_layout(
                    &vk::PipelineLayoutCreateInfo::default()
                        .set_layouts(&[copy_layout])
                        .push_constant_ranges(&push_ranges),
                    None,
                )
                .map_err(|_| ())?;
            let vertex_spirv = ash::util::read_spv(&mut Cursor::new(VERTEX_SHADER)).map_err(|_| ())?;
            let vertex_module = create_shader_module(&device, &vertex_spirv)?;
            let present_vertex_spirv =
                ash::util::read_spv(&mut Cursor::new(PRESENT_VERTEX_SHADER)).map_err(|_| ())?;
            let present_vertex_module = create_shader_module(&device, &present_vertex_spirv)?;
            let vertex_input = vk::PipelineVertexInputStateCreateInfo::default();
            let input_assembly = vk::PipelineInputAssemblyStateCreateInfo::default()
                .topology(vk::PrimitiveTopology::TRIANGLE_LIST)
                .primitive_restart_enable(false);
            let viewport_state = vk::PipelineViewportStateCreateInfo::default()
                .viewport_count(1)
                .scissor_count(1);
            let rasterization = vk::PipelineRasterizationStateCreateInfo::default()
                .depth_clamp_enable(false)
                .rasterizer_discard_enable(false)
                .polygon_mode(vk::PolygonMode::FILL)
                .cull_mode(vk::CullModeFlags::NONE)
                .front_face(vk::FrontFace::COUNTER_CLOCKWISE)
                .depth_bias_enable(false)
                .line_width(1.0);
            let multisample = vk::PipelineMultisampleStateCreateInfo::default()
                .rasterization_samples(vk::SampleCountFlags::TYPE_1);
            let blend_attachment = vk::PipelineColorBlendAttachmentState::default()
                .blend_enable(false)
                .color_write_mask(vk::ColorComponentFlags::RGBA);
            let blend_attachments = [blend_attachment];
            let color_blend =
                vk::PipelineColorBlendStateCreateInfo::default().attachments(&blend_attachments);
            let dynamic_states = [vk::DynamicState::VIEWPORT, vk::DynamicState::SCISSOR];
            let dynamic_state =
                vk::PipelineDynamicStateCreateInfo::default().dynamic_states(&dynamic_states);
            let create_graphics_pipeline = |vert_module: vk::ShaderModule,
                                            frag_spirv: &[u32],
                                            layout: vk::PipelineLayout,
                                            pass: vk::RenderPass|
             -> Result<vk::Pipeline, ()> {
                let module = create_shader_module(&device, frag_spirv)?;
                let stages = [
                    vk::PipelineShaderStageCreateInfo::default()
                        .stage(vk::ShaderStageFlags::VERTEX)
                        .module(vert_module)
                        .name(c"main"),
                    vk::PipelineShaderStageCreateInfo::default()
                        .stage(vk::ShaderStageFlags::FRAGMENT)
                        .module(module)
                        .name(c"main"),
                ];
                let info = vk::GraphicsPipelineCreateInfo::default()
                    .stages(&stages)
                    .vertex_input_state(&vertex_input)
                    .input_assembly_state(&input_assembly)
                    .viewport_state(&viewport_state)
                    .rasterization_state(&rasterization)
                    .multisample_state(&multisample)
                    .color_blend_state(&color_blend)
                    .dynamic_state(&dynamic_state)
                    .layout(layout)
                    .render_pass(pass)
                    .subpass(0);
                let pipeline = device
                    .create_graphics_pipelines(vk::PipelineCache::null(), &[info], None)
                    .map_err(|_| ())?[0];
                device.destroy_shader_module(module, None);
                Ok(pipeline)
            };
            let rcas_spirv = ash::util::read_spv(&mut Cursor::new(RCAS_SHADER)).map_err(|_| ())?;
            let copy_spirv = ash::util::read_spv(&mut Cursor::new(COPY_SHADER)).map_err(|_| ())?;
            let rcas_pipeline = create_graphics_pipeline(
                present_vertex_module,
                &rcas_spirv,
                rcas_pipeline_layout,
                render_pass,
            )?;
            let present_copy_pipeline = create_graphics_pipeline(
                present_vertex_module,
                &copy_spirv,
                rcas_pipeline_layout,
                render_pass,
            )?;
            let copy_pipeline = create_graphics_pipeline(
                vertex_module,
                &copy_spirv,
                copy_pipeline_layout,
                copy_render_pass,
            )?;
            device.destroy_shader_module(present_vertex_module, None);
            device.destroy_shader_module(vertex_module, None);
            let pool_sizes = [vk::DescriptorPoolSize::default()
                .ty(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
                .descriptor_count(16)];
            let descriptor_pool = device
                .create_descriptor_pool(
                    &vk::DescriptorPoolCreateInfo::default()
                        .max_sets(12)
                        .pool_sizes(&pool_sizes),
                    None,
                )
                .map_err(|_| ())?;
            let allocate_one = |layout: vk::DescriptorSetLayout| -> Result<vk::DescriptorSet, ()> {
                let sets = device
                    .allocate_descriptor_sets(
                        &vk::DescriptorSetAllocateInfo::default()
                            .descriptor_pool(descriptor_pool)
                            .set_layouts(&[layout]),
                    )
                    .map_err(|_| ())?;
                sets.into_iter().next().ok_or(())
            };
            let copy_sets = [allocate_one(copy_layout)?, allocate_one(copy_layout)?];
            let rcas_history_sets = [
                allocate_one(rcas_layout)?,
                allocate_one(rcas_layout)?,
                allocate_one(rcas_layout)?,
            ];
            let rcas_generated_sets = [
                allocate_one(rcas_layout)?,
                allocate_one(rcas_layout)?,
                allocate_one(rcas_layout)?,
                allocate_one(rcas_layout)?,
            ];
            let nearest_sampler = device
                .create_sampler(
                    &vk::SamplerCreateInfo::default()
                        .mag_filter(vk::Filter::NEAREST)
                        .min_filter(vk::Filter::NEAREST)
                        .mipmap_mode(vk::SamplerMipmapMode::NEAREST)
                        .address_mode_u(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                        .address_mode_v(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                        .address_mode_w(vk::SamplerAddressMode::CLAMP_TO_EDGE),
                    None,
                )
                .map_err(|_| ())?;
            let linear_sampler = device
                .create_sampler(
                    &vk::SamplerCreateInfo::default()
                        .mag_filter(vk::Filter::LINEAR)
                        .min_filter(vk::Filter::LINEAR)
                        .mipmap_mode(vk::SamplerMipmapMode::NEAREST)
                        .address_mode_u(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                        .address_mode_v(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                        .address_mode_w(vk::SamplerAddressMode::CLAMP_TO_EDGE),
                    None,
                )
                .map_err(|_| ())?;
            let command_pool = device
                .create_command_pool(
                    &vk::CommandPoolCreateInfo::default()
                        .queue_family_index(queue_family)
                        .flags(vk::CommandPoolCreateFlags::RESET_COMMAND_BUFFER),
                    None,
                )
                .map_err(|_| ())?;
            let history_bundle = create_history(
                &device,
                &memory_properties,
                width.max(1),
                height.max(1),
                history_format,
                copy_render_pass,
            )?;
            let command_info = vk::CommandBufferAllocateInfo::default()
                .command_pool(command_pool)
                .level(vk::CommandBufferLevel::PRIMARY)
                .command_buffer_count((COMPUTE_SLOTS + DRAW_SLOTS) as u32);
            let command_buffers = device
                .allocate_command_buffers(&command_info)
                .map_err(|_| ())?;
            let compute_command_buffers = command_buffers[..COMPUTE_SLOTS].to_vec();
            let draw_command_buffers =
                command_buffers[COMPUTE_SLOTS..COMPUTE_SLOTS + DRAW_SLOTS].to_vec();
            initialize_history(
                &device,
                queue,
                compute_command_buffers[0],
                &history_bundle.0,
            );
            let mut compute_fences = Vec::with_capacity(COMPUTE_SLOTS);
            let mut render_fences = Vec::with_capacity(DRAW_SLOTS);
            for _ in 0..COMPUTE_SLOTS {
                compute_fences.push(
                    device
                        .create_fence(
                            &vk::FenceCreateInfo::default().flags(vk::FenceCreateFlags::SIGNALED),
                            None,
                        )
                        .map_err(|_| ())?,
                );
            }
            for _ in 0..DRAW_SLOTS {
                render_fences.push(
                    device
                        .create_fence(
                            &vk::FenceCreateInfo::default().flags(vk::FenceCreateFlags::SIGNALED),
                            None,
                        )
                        .map_err(|_| ())?,
                );
            }
            let acquire_semaphores = create_semaphores(&device, DRAW_SLOTS)?;
            let render_finished_semaphores = create_semaphores(&device, swapchain_images.len())?;
            let readback_info = vk::BufferCreateInfo::default()
                .size(1024)
                .usage(vk::BufferUsageFlags::TRANSFER_DST)
                .sharing_mode(vk::SharingMode::EXCLUSIVE);
            let readback_buffer = device.create_buffer(&readback_info, None).map_err(|_| ())?;
            let readback_requirements = device.get_buffer_memory_requirements(readback_buffer);
            let host_visible = (0..memory_properties.memory_type_count)
                .find(|index| {
                    let flag = 1u32 << index;
                    (readback_requirements.memory_type_bits & flag) != 0
                        && memory_properties.memory_types[*index as usize]
                            .property_flags
                            .contains(
                                vk::MemoryPropertyFlags::HOST_VISIBLE
                                    | vk::MemoryPropertyFlags::HOST_COHERENT,
                            )
                })
                .ok_or(())?;
            let readback_memory = device
                .allocate_memory(
                    &vk::MemoryAllocateInfo::default()
                        .allocation_size(readback_requirements.size)
                        .memory_type_index(host_visible),
                    None,
                )
                .map_err(|_| ())?;
            device
                .bind_buffer_memory(readback_buffer, readback_memory, 0)
                .map_err(|_| ())?;
            let readback_ptr = device
                .map_memory(readback_memory, 0, 1024, vk::MemoryMapFlags::empty())
                .map_err(|_| ())? as *mut u8;
            let luma_info = vk::ImageCreateInfo::default()
                .image_type(vk::ImageType::TYPE_2D)
                .format(format.format)
                .extent(vk::Extent3D {
                    width: PROBE_WIDTH,
                    height: PROBE_HEIGHT,
                    depth: 1,
                })
                .mip_levels(1)
                .array_layers(1)
                .samples(vk::SampleCountFlags::TYPE_1)
                .tiling(vk::ImageTiling::OPTIMAL)
                .usage(vk::ImageUsageFlags::TRANSFER_DST | vk::ImageUsageFlags::TRANSFER_SRC)
                .sharing_mode(vk::SharingMode::EXCLUSIVE)
                .initial_layout(vk::ImageLayout::UNDEFINED);
            let luma_image = device.create_image(&luma_info, None).map_err(|_| ())?;
            let luma_requirements = device.get_image_memory_requirements(luma_image);
            let luma_memory_type = (0..memory_properties.memory_type_count)
                .find(|index| {
                    let flag = 1u32 << index;
                    memory_properties.memory_types[*index as usize]
                        .property_flags
                        .contains(vk::MemoryPropertyFlags::DEVICE_LOCAL)
                        && (luma_requirements.memory_type_bits & flag) != 0
                })
                .ok_or(())?;
            let luma_memory = device
                .allocate_memory(
                    &vk::MemoryAllocateInfo::default()
                        .allocation_size(luma_requirements.size)
                        .memory_type_index(luma_memory_type),
                    None,
                )
                .map_err(|_| ())?;
            device
                .bind_image_memory(luma_image, luma_memory, 0)
                .map_err(|_| ())?;
            let query_pool = device
                .create_query_pool(
                    &vk::QueryPoolCreateInfo::default()
                        .query_type(vk::QueryType::TIMESTAMP)
                        .query_count(QUERY_COUNT),
                    None,
                )
                .unwrap_or(vk::QueryPool::null());
            let query_supported = timestamp_valid && query_pool != vk::QueryPool::null();
            let raw = instance.get_device_proc_addr(
                device.handle(),
                c"vkGetAndroidHardwareBufferPropertiesANDROID".as_ptr(),
            );
            if raw.is_none() {
                log_warn("init failed: vkGetAndroidHardwareBufferPropertiesANDROID missing");
                return Err(());
            }
            let get_ahb_properties: GetAhbProperties = std::mem::transmute(raw.unwrap());
            let display_timing = if has_display_timing {
                Some(ash::google::display_timing::Device::new(&instance, &device))
            } else {
                None
            };
            let refresh_duration_ns = display_timing
                .as_ref()
                .and_then(|timing| timing.get_refresh_cycle_duration(swapchain).ok())
                .map(|duration| duration.refresh_duration)
                .unwrap_or(0);
            let perf_runner = if shader_dir.is_empty() {
                log_warn("lsfg disabled: shaderDirSet=false");
                None
            } else if let Err(reason) = &format_check {
                log_warn(&format!("lsfg disabled code=FORMAT_UNSUPPORTED {reason}"));
                None
            } else if !supports_lsfg_features {
                log_warn(&format!(
                    "lsfg disabled code=VULKAN_FEATURES api13={} features={}",
                    supports_api_13, supports_lsfg_features
                ));
                None
            } else {
                match LsfgRunner::new(&device, shader_dir, cache_path, supports_fp16, &hardware_key) {
                    Ok(runner) => {
                        log_warn(&format!(
                            "lsfg pipelines ready set={} pipelines={} fallback={} initMs={:.2} cacheLoaded={} cacheFile={} cacheKey={}",
                            runner.precision_label(),
                            runner.pipeline_count(),
                            runner.precision_fallback(),
                            runner.init_ms(),
                            runner.cache_loaded(),
                            runner.cache_file_name(),
                            hardware_key
                        ));
                        Some(FrameGenRunner::Perf(runner))
                    }
                    Err(error) => {
                        log_warn(&format!("lsfg pipelines unavailable code=PIPELINE_BUILD {error}"));
                        None
                    }
                }
            };
            let lsfg = match perf_runner {
                Some(runner) => Some(runner),
                None if vk11_format_check.is_ok() => {
                    match Vk11FlowRunner::new(&device, cache_path, &hardware_key) {
                        Ok(runner) => {
                            log_warn(&format!(
                                "vk11 flow pipelines ready set={} pipelines={} fallback={} initMs={:.2} cacheLoaded={} cacheFile={} cacheKey={}",
                                runner.precision_label(),
                                runner.pipeline_count(),
                                runner.precision_fallback(),
                                runner.init_ms(),
                                runner.cache_loaded(),
                                runner.cache_file_name(),
                                hardware_key
                            ));
                            Some(FrameGenRunner::Vk11(runner))
                        }
                        Err(error) => {
                            log_warn(&format!("vk11 flow pipelines unavailable {error}"));
                            None
                        }
                    }
                }
                None => {
                    if let Err(reason) = &vk11_format_check {
                        log_warn(&format!("vk11 flow disabled code=FORMAT_UNSUPPORTED {reason}"));
                    }
                    None
                }
            };
            let reported_formats = match lsfg.as_ref() {
                Some(FrameGenRunner::Perf(_)) => format_error(&format_check).unwrap_or("ok"),
                Some(FrameGenRunner::Vk11(_)) => format_error(&vk11_format_check).unwrap_or("ok"),
                None => format_error(&vk11_format_check)
                    .or_else(|| format_error(&format_check))
                    .unwrap_or("ok"),
            };
            let runtime_report = {
                let precision = lsfg
                    .as_ref()
                    .map(|runner| format!(
                        "set={} fallback={} pipelines={} initMs={:.2} cacheLoaded={}",
                        runner.precision_label(),
                        runner.precision_fallback(),
                        runner.pipeline_count(),
                        runner.init_ms(),
                        runner.cache_loaded()
                    ))
                    .unwrap_or_else(|| "unavailable".to_string());
                let cache_name = lsfg
                    .as_ref()
                    .map(|runner| runner.cache_file_name())
                    .unwrap_or_default();
                format!(
                    "vulkan_device={device_name}\nvulkan_vendor={vendor_id:#06x}\nvulkan_device_id={device_id:#06x}\nvulkan_driver={driver_version}\nvulkan_api={}.{}.{}\nvulkan_extensions={}\nrobustness2=disabled\nqueue_family={}\ndisplay_timing={}\nfp16_features=float16:{fp16_float},storage16:{fp16_storage}\nprecision={precision}\npipeline_cache={cache_name}\nformats={reported_formats}\ngpu_tier={flow_tier}\nrecommended_flow_scale={flow_scale:.2}",
                    (device_api >> 22) & 0x7f,
                    (device_api >> 12) & 0x3ff,
                    device_api & 0xfff,
                    active_extensions.join(","),
                    if has_queue_family_foreign { "foreign_ext" } else { "external" },
                    if has_display_timing { "google_display_timing" } else { "achoreographer_fallback" }
                )
            };
            store_runtime_report(runtime_report);
            store_swapchain_diag(format!(
                "swapchain=extent={}x{} fmt={} cs={} preTransform={} currentTransform={} suboptimal=0",
                extent.width,
                extent.height,
                format.format.as_raw(),
                format.color_space.as_raw(),
                pre_transform.as_raw(),
                caps.current_transform.as_raw()
            ));
            let compositor = Self {
                entry,
                instance,
                surface_loader,
                surface,
                physical_device,
                memory_properties,
                timestamp_period,
                device,
                swapchain_loader,
                queue,
                queue_family,
                swapchain,
                swapchain_format: format.format,
                swapchain_color_space: format.color_space,
                present_mode,
                extent,
                render_pass,
                copy_render_pass,
                rcas_pipeline,
                present_copy_pipeline,
                rcas_layout,
                rcas_pipeline_layout,
                rcas_history_sets,
                rcas_generated_sets,
                copy_pipeline,
                copy_layout,
                copy_pipeline_layout,
                copy_sets,
                descriptor_pool,
                history: history_bundle.0,
                history_framebuffers: history_bundle.1,
                history_prev: 0,
                history_curr: 1,
                history_next: 2,
                frame_seq: 0,
                draw_cycle: [0; DRAW_SLOTS],
                upload_buffers: [std::ptr::null_mut(); COMPUTE_SLOTS],
                upload_tokens: [0; COMPUTE_SLOTS],
                copy_token_done: 0,
                gd_runs: 0,
                accepted_captures: 0,
                gen_ticks: 0,
                history_format,
                import_cache: std::collections::HashMap::new(),
                frame_curr: None,
                frame_prev: None,
                cache_hits: 0,
                cache_misses: 0,
                command_pool,
                compute_command_buffers,
                draw_command_buffers,
                compute_fences,
                render_fences,
                acquire_semaphores,
                render_finished_semaphores,
                acquire_timeouts: 0,
                compute_pending: vec![false; COMPUTE_SLOTS],
                render_pending: vec![false; DRAW_SLOTS],
                compute_index: 0,
                draw_index: 0,
                readback_slot: None,
                surface_width: width.max(1),
                surface_height: height.max(1),
                pre_transform,
                surface_current_transform: caps.current_transform,
                suboptimal_count: 0,
                framebuffers,
                image_views,
                swapchain_images,
                luma_image,
                luma_memory,
                luma_initialized: false,
                readback_tick: 0,
                readback_buffer,
                readback_memory,
                readback_ptr,
                query_pool,
                query_supported,
                foreign_queue_family,
                flow_ms: 0.0,
                gen_ms: 0.0,
                sharpen_ms: 0.0,
                gd_ms: 0.0,
                valid_frame_count: 0,
                non_zero_luma: false,
                frame_signature: 0.0,
                last_present: Instant::now(),
                get_ahb_properties,
                window,
                last_input_width: 0,
                last_input_height: 0,
                display_timing,
                refresh_duration_ns,
                refresh_probe: Instant::now(),
                present_times: VecDeque::with_capacity(512),
                present_history: VecDeque::with_capacity(4096),
                present_deltas: VecDeque::with_capacity(16),
                latest_actual_present_ns: 0,
                last_delta_log: Instant::now(),
                next_present_id: 1,
                measured_out_fps: 0.0,
                last_timing_sample: None,
                nearest_sampler,
                linear_sampler,
                draw_seq: [0; DRAW_SLOTS],
                draw_seq_counter: 0,
                timing_seq_read: 0,
                compute_seq: [0; COMPUTE_SLOTS],
                compute_seq_counter: 0,
                compute_seq_read: 0,
                lat_first_ms: 0.0,
                lat_mid_ms: 0.0,
                lat_real_ms: 0.0,
                present_meta: VecDeque::with_capacity(32),
                lsfg,
                lsfg_frames: 0,
                lsfg_analysis_frame: 0,
                lsfg_generated_count: 0,
                lsfg_cycle_active_prev: false,
                lsfg_last_flow_scale: 0.5,
                lsfg_warmup: 0,
                generation_ready: false,
                last_capture_timestamp_ns: 0,
                last_buffer_key: 0,
                duplicate_frames: 0,
                duplicate_log_seq: 0,
                sharp_push_count: 0,
            };
            compositor.update_history_descriptors();
            Ok(compositor)
        }
    }

    pub fn lsfg_ready(&self) -> bool {
        self.lsfg.is_some()
    }

    pub fn lsfg_precision_code(&self) -> f32 {
        self.lsfg
            .as_ref()
            .map(|runner| runner.precision_code())
            .unwrap_or(0.0)
    }

    pub fn lsfg_init_ms(&self) -> f32 {
        self.lsfg.as_ref().map(|runner| runner.init_ms()).unwrap_or(0.0)
    }

    pub fn lsfg_cache_loaded(&self) -> bool {
        self.lsfg
            .as_ref()
            .map(|runner| runner.cache_loaded())
            .unwrap_or(false)
    }

    fn update_copy_descriptor(&self, slot: usize) {
        let source = match self.frame_curr.and_then(|key| self.import_cache.get(&key)) {
            Some(frame) => frame,
            None => return,
        };
        if source.ycbcr_copy.is_some() {
            return;
        }
        let info = vk::DescriptorImageInfo::default()
            .image_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
            .image_view(source.view)
            .sampler(source.sampler);
        let write = vk::WriteDescriptorSet::default()
            .dst_set(self.copy_sets[slot % COMPUTE_SLOTS])
            .dst_binding(0)
            .descriptor_type(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
            .image_info(std::slice::from_ref(&info));
        unsafe { self.device.update_descriptor_sets(&[write], &[]) };
    }

    fn update_history_descriptors(&self) {
        if self.history.len() < HISTORY_SLOTS {
            return;
        }
        for index in 0..HISTORY_SLOTS {
            let target = &self.history[index];
            let info = vk::DescriptorImageInfo::default()
                .image_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                .image_view(target.view)
                .sampler(target.sampler);
            let write = vk::WriteDescriptorSet::default()
                .dst_set(self.rcas_history_sets[index])
                .dst_binding(0)
                .descriptor_type(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
                .image_info(std::slice::from_ref(&info));
            unsafe { self.device.update_descriptor_sets(&[write], &[]) };
        }
    }

    fn update_generated_descriptors(&self) {
        let Some(runner) = self.lsfg.as_ref() else {
            return;
        };
        for pass in 0..GENERATED_SLOTS {
            let Some(view) = runner.generated_view(pass) else {
                continue;
            };
            let info = vk::DescriptorImageInfo::default()
                .image_layout(vk::ImageLayout::GENERAL)
                .image_view(view)
                .sampler(self.linear_sampler);
            let write = vk::WriteDescriptorSet::default()
                .dst_set(self.rcas_generated_sets[pass])
                .dst_binding(0)
                .descriptor_type(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
                .image_info(std::slice::from_ref(&info));
            unsafe { self.device.update_descriptor_sets(&[write], &[]) };
        }
    }

    unsafe fn acquire_import(
        &mut self,
        buffer: *mut c_void,
        desc: &HardwareBufferDesc,
    ) -> Result<u64, ()> {
        let width = desc.width.max(1);
        let height = desc.height.max(1);
        let key = crate::compositor::buffer_key(buffer);
        if let Some(existing) = self.import_cache.get(&key) {
            if existing.width == width && existing.height == height {
                self.cache_hits += 1;
                return Ok(key);
            }
            self.cache_misses += 1;
            if let Some(stale) = self.import_cache.remove(&key) {
                self.destroy_frame(stale);
            }
            let frame = self.import_frame(buffer, desc)?;
            self.import_cache.insert(key, frame);
            return Ok(key);
        }
        self.cache_misses += 1;
        let frame = self.import_frame(buffer, desc)?;
        if self.import_cache.len() >= MAX_IMPORT_CACHE {
            self.evict_imports(key);
        }
        self.import_cache.insert(key, frame);
        Ok(key)
    }

    unsafe fn evict_imports(&mut self, keep: u64) {
        let keys: Vec<u64> = self
            .import_cache
            .keys()
            .copied()
            .filter(|key| {
                *key != keep && Some(*key) != self.frame_curr && Some(*key) != self.frame_prev
            })
            .collect();
        for key in keys {
            if let Some(frame) = self.import_cache.remove(&key) {
                self.destroy_frame(frame);
            }
        }
    }

    pub fn cache_hits(&self) -> u64 {
        self.cache_hits
    }

    pub fn cache_misses(&self) -> u64 {
        self.cache_misses
    }

    pub fn current_history_slot(&self) -> usize {
        self.history_curr
    }

    pub fn prev_history_slot(&self) -> usize {
        self.history_prev
    }

    pub fn acquire_timeouts(&self) -> u64 {
        self.acquire_timeouts
    }

    pub fn gen_per_capture(&self) -> f32 {
        if self.accepted_captures > 0 {
            self.gen_ticks as f32 / self.accepted_captures as f32
        } else {
            0.0
        }
    }

    pub fn clear_flow_timings(&mut self) {
        self.flow_ms = 0.0;
        self.gd_ms = 0.0;
        self.gen_ms = 0.0;
    }

    pub fn recent_present_deltas_ms(&self) -> String {
        let len = self.present_deltas.len();
        let skip = len.saturating_sub(6);
        self.present_deltas
            .iter()
            .skip(skip)
            .map(|delta| format!("{:.1}", *delta as f64 / 1_000_000.0))
            .collect::<Vec<String>>()
            .join(",")
    }

    pub fn prepare_analysis(
        &mut self,
        buffer: *mut c_void,
        config: &LiveConfig,
        timestamp_ns: i64,
        upload_token: i64,
    ) -> Result<u32, ()> {
        if buffer.is_null() {
            return Err(());
        }
        unsafe {
            self.poll_fences();
            self.poll_upload_completion();
            let desc: HardwareBufferDesc = describe_buffer(buffer);
            let width = desc.width.max(1);
            let height = desc.height.max(1);
            let size_changed = self.last_input_width != width || self.last_input_height != height;
            if size_changed {
                self.device.device_wait_idle().ok();
                self.release_all_uploads();
                self.destroy_frames();
                if let Some(runner) = self.lsfg.as_mut() {
                    runner.destroy_graphs(&self.device);
                }
                self.lsfg_generated_count = 0;
                if self.recreate_history(width, height).is_err() {
                    log_warn("history target recreation failed");
                    let _ = self.recreate_swapchain();
                    return Err(());
                }
                self.update_history_descriptors();
                self.history_prev = 0;
                self.history_curr = 1;
                self.history_next = 2;
                self.frame_seq = 0;
                for cycle in self.draw_cycle.iter_mut() {
                    *cycle = 0;
                }
                self.lsfg_frames = 0;
                self.lsfg_analysis_frame = 0;
                self.lsfg_warmup = 0;
                self.lsfg_cycle_active_prev = false;
                self.generation_ready = false;
                self.last_capture_timestamp_ns = 0;
                self.last_buffer_key = 0;
            }
            let key = match self.acquire_import(buffer, &desc) {
                Ok(key) => key,
                Err(()) => {
                    log_warn("hardware buffer import failed");
                    let _ = self.recreate_swapchain();
                    return Err(());
                }
            };
            if timestamp_ns > 0
                && self.last_capture_timestamp_ns > 0
                && timestamp_ns <= self.last_capture_timestamp_ns
            {
                self.duplicate_frames = self.duplicate_frames.wrapping_add(1);
                self.duplicate_log_seq = self.duplicate_log_seq.wrapping_add(1);
                if self.duplicate_log_seq <= 3 || self.duplicate_log_seq % 240 == 0 {
                    log_warn(&format!(
                        "duplicate capture timestamp skipped total={} size={}x{}",
                        self.duplicate_frames, width, height
                    ));
                }
                return Err(());
            }
            if timestamp_ns > 0 {
                self.last_capture_timestamp_ns = timestamp_ns;
            }
            self.last_buffer_key = key;
            self.frame_prev = self.frame_curr;
            self.frame_curr = Some(key);
            self.wait_draws_before_cycle(self.frame_seq.saturating_sub(1));
            let staging = self.history_next;
            let old_prev = self.history_prev;
            self.history_prev = self.history_curr;
            self.history_curr = staging;
            self.history_next = old_prev;
            self.frame_seq = self.frame_seq.wrapping_add(1);
            self.last_input_width = width;
            self.last_input_height = height;
            let multiplier = config.multiplier.clamp(1.0, 3.0);
            let active = multiplier > 1.001 && self.lsfg.is_some();
            let mut status = 1u32;
            if active {
                let history_views = [
                    self.history[0].view,
                    self.history[1].view,
                    self.history[2].view,
                ];
                let flow_scale = config.flow_scale.clamp(0.25, 1.0);
                let mut graph_result: Option<Result<bool, String>> = None;
                if let Some(runner) = self.lsfg.as_mut() {
                    graph_result = Some(runner.ensure_graphs(
                        &self.device,
                        &self.memory_properties,
                        self.queue,
                        self.queue_family,
                        width,
                        height,
                        flow_scale,
                        history_views,
                    ));
                }
                match graph_result {
                    Some(Ok(created)) => {
                        if created || !self.lsfg_cycle_active_prev {
                            self.lsfg_frames = self.history_curr as u64;
                            self.lsfg_warmup = 2;
                        }
                        if created {
                            self.update_generated_descriptors();
                            log_warn(&format!(
                                "lsfg graph ready {}x{} flowScale={:.2} mode=PERF set={}",
                                width,
                                height,
                                flow_scale,
                                self.lsfg
                                    .as_ref()
                                    .map(|runner| runner.precision_label())
                                    .unwrap_or("none")
                            ));
                        }
                        if self.lsfg_warmup > 0 {
                            self.lsfg_warmup -= 1;
                            status = 1;
                        } else {
                            status = 2;
                        }
                        self.lsfg_cycle_active_prev = true;
                        self.lsfg_last_flow_scale = flow_scale;
                    }
                    Some(Err(error)) => {
                        log_warn(&format!("lsfg graph creation failed: {error}"));
                        if let Some(mut runner) = self.lsfg.take() {
                            runner.destroy(&self.device);
                        }
                        self.lsfg_cycle_active_prev = false;
                        self.lsfg_warmup = 0;
                        status = 1;
                    }
                    None => {
                        self.lsfg_cycle_active_prev = false;
                        self.lsfg_warmup = 0;
                        status = 1;
                    }
                }
            } else {
                self.lsfg_cycle_active_prev = false;
                self.lsfg_warmup = 0;
            }
            self.generation_ready = status == 2;
            self.lsfg_generated_count = if status == 2 { GENERATED_SLOTS as u32 } else { 0 };
            self.lsfg_analysis_frame = self.lsfg_frames;
            self.record_compute_analysis(active, buffer, upload_token)?;
            if active {
                self.lsfg_frames = self.lsfg_frames.wrapping_add(1);
                self.gd_runs = self.gd_runs.wrapping_add(1);
                self.accepted_captures = self.accepted_captures.wrapping_add(1);
            }
            Ok(status)
        }
    }

    unsafe fn wait_draws_before_cycle(&mut self, max_cycle: u64) {
        for slot in 0..DRAW_SLOTS {
            if self.render_pending[slot] && self.draw_cycle[slot] <= max_cycle {
                let fence = self.render_fences[slot];
                let _ = self.device.wait_for_fences(&[fence], true, FENCE_TIMEOUT_NS);
                self.render_pending[slot] = false;
            }
        }
    }

    pub unsafe fn poll_upload_completion(&mut self) -> i64 {
        for slot in 0..COMPUTE_SLOTS {
            if !self.upload_buffers[slot].is_null()
                && self.device.get_fence_status(self.compute_fences[slot]) == Ok(true)
            {
                let ptr = self.upload_buffers[slot];
                let token = self.upload_tokens[slot];
                self.upload_buffers[slot] = std::ptr::null_mut();
                self.upload_tokens[slot] = 0;
                if token > self.copy_token_done {
                    self.copy_token_done = token;
                }
                release_buffer(ptr);
            }
        }
        self.copy_token_done
    }

    pub unsafe fn release_all_uploads(&mut self) -> i64 {
        for slot in 0..COMPUTE_SLOTS {
            if !self.upload_buffers[slot].is_null() {
                let ptr = self.upload_buffers[slot];
                let token = self.upload_tokens[slot];
                self.upload_buffers[slot] = std::ptr::null_mut();
                self.upload_tokens[slot] = 0;
                if token > self.copy_token_done {
                    self.copy_token_done = token;
                }
                release_buffer(ptr);
            }
        }
        self.copy_token_done
    }

    pub fn reset_warmup(&mut self) {
        self.lsfg_cycle_active_prev = false;
        self.lsfg_warmup = 2;
        self.generation_ready = false;
        self.lsfg_generated_count = 0;
    }

    pub fn sharpness_push_count(&self) -> u64 {
        self.sharp_push_count
    }

    unsafe fn record_compute_analysis(
        &mut self,
        run_analysis: bool,
        upload_buffer: *mut c_void,
        upload_token: i64,
    ) -> Result<(), ()> {
        let slot = self.claim_compute_slot();
        self.update_copy_descriptor(slot);
        let command = self.compute_command_buffers[slot];
        let source = self
            .frame_curr
            .and_then(|key| self.import_cache.get(&key))
            .ok_or(())?;
        let source_image = source.image;
        let source_width = source.width.max(1);
        let source_height = source.height.max(1);
        let ycbcr_copy = source
            .ycbcr_copy
            .as_ref()
            .map(|entry| (entry.pipeline, entry.pipeline_layout, entry.descriptor_set));
        let history_target = self.history.get(self.history_curr).ok_or(())?;
        let history_image = history_target.image;
        let history_framebuffer = *self.history_framebuffers.get(self.history_curr).ok_or(())?;
        let query_base = compute_query_base(slot);
        self.device
            .reset_command_buffer(command, vk::CommandBufferResetFlags::empty())
            .map_err(|_| ())?;
        self.device
            .begin_command_buffer(command, &vk::CommandBufferBeginInfo::default())
            .map_err(|_| ())?;
        if self.query_supported {
            self.device
                .cmd_reset_query_pool(command, self.query_pool, query_base, QUERY_PER_COMPUTE);
        }
        let range = vk::ImageSubresourceRange::default()
            .aspect_mask(vk::ImageAspectFlags::COLOR)
            .base_mip_level(0)
            .level_count(1)
            .base_array_layer(0)
            .layer_count(1);
        let history_dependency = vk::MemoryBarrier::default()
            .src_access_mask(
                vk::AccessFlags::SHADER_WRITE
                    | vk::AccessFlags::SHADER_READ
                    | vk::AccessFlags::COLOR_ATTACHMENT_WRITE,
            )
            .dst_access_mask(
                vk::AccessFlags::SHADER_WRITE
                    | vk::AccessFlags::SHADER_READ
                    | vk::AccessFlags::COLOR_ATTACHMENT_WRITE
                    | vk::AccessFlags::TRANSFER_WRITE
                    | vk::AccessFlags::TRANSFER_READ,
            );
        let history_write = vk::ImageMemoryBarrier::default()
            .old_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
            .new_layout(vk::ImageLayout::COLOR_ATTACHMENT_OPTIMAL)
            .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .image(history_image)
            .subresource_range(range)
            .src_access_mask(vk::AccessFlags::SHADER_READ | vk::AccessFlags::SHADER_WRITE)
            .dst_access_mask(vk::AccessFlags::COLOR_ATTACHMENT_WRITE);
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::COMPUTE_SHADER
                | vk::PipelineStageFlags::FRAGMENT_SHADER
                | vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT,
            vk::PipelineStageFlags::COMPUTE_SHADER
                | vk::PipelineStageFlags::FRAGMENT_SHADER
                | vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT
                | vk::PipelineStageFlags::TRANSFER,
            vk::DependencyFlags::empty(),
            &[history_dependency],
            &[],
            &[],
        );
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::COMPUTE_SHADER | vk::PipelineStageFlags::FRAGMENT_SHADER,
            vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT,
            vk::DependencyFlags::empty(),
            &[],
            &[],
            &[history_write],
        );
        let acquire_barrier = vk::ImageMemoryBarrier::default()
            .old_layout(vk::ImageLayout::UNDEFINED)
            .new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
            .src_queue_family_index(self.foreign_queue_family)
            .dst_queue_family_index(self.queue_family)
            .image(source_image)
            .subresource_range(range)
            .dst_access_mask(vk::AccessFlags::SHADER_READ);
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::TOP_OF_PIPE,
            vk::PipelineStageFlags::FRAGMENT_SHADER,
            vk::DependencyFlags::empty(),
            &[],
            &[],
            &[acquire_barrier],
        );
        let history_extent = vk::Extent2D {
            width: source_width,
            height: source_height,
        };
        let copy_begin = vk::RenderPassBeginInfo::default()
            .render_pass(self.copy_render_pass)
            .framebuffer(history_framebuffer)
            .render_area(vk::Rect2D {
                offset: vk::Offset2D { x: 0, y: 0 },
                extent: history_extent,
            });
        self.device
            .cmd_begin_render_pass(command, &copy_begin, vk::SubpassContents::INLINE);
        let (copy_pipeline, copy_layout, copy_set) = match ycbcr_copy {
            Some(triple) => triple,
            None => (
                self.copy_pipeline,
                self.copy_pipeline_layout,
                self.copy_sets[slot % COMPUTE_SLOTS],
            ),
        };
        self.device.cmd_bind_pipeline(
            command,
            vk::PipelineBindPoint::GRAPHICS,
            copy_pipeline,
        );
        let copy_viewport = vk::Viewport {
            x: 0.0,
            y: 0.0,
            width: source_width as f32,
            height: source_height as f32,
            min_depth: 0.0,
            max_depth: 1.0,
        };
        let copy_scissor = vk::Rect2D {
            offset: vk::Offset2D { x: 0, y: 0 },
            extent: history_extent,
        };
        self.device
            .cmd_set_viewport(command, 0, &[copy_viewport]);
        self.device
            .cmd_set_scissor(command, 0, &[copy_scissor]);
        self.device.cmd_bind_descriptor_sets(
            command,
            vk::PipelineBindPoint::GRAPHICS,
            copy_layout,
            0,
            &[copy_set],
            &[],
        );
        self.device.cmd_draw(command, 3, 1, 0, 0);
        self.device.cmd_end_render_pass(command);
        let history_barrier = vk::ImageMemoryBarrier::default()
            .old_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
            .new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
            .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .image(history_image)
            .subresource_range(range)
            .src_access_mask(vk::AccessFlags::COLOR_ATTACHMENT_WRITE)
            .dst_access_mask(vk::AccessFlags::SHADER_READ);
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT,
            vk::PipelineStageFlags::COMPUTE_SHADER | vk::PipelineStageFlags::FRAGMENT_SHADER,
            vk::DependencyFlags::empty(),
            &[],
            &[],
            &[history_barrier],
        );
        if self.query_supported {
            self.device.cmd_write_timestamp(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                self.query_pool,
                query_base,
            );
        }
        if run_analysis {
            let execution = vk::MemoryBarrier::default()
                .src_access_mask(
                    vk::AccessFlags::SHADER_WRITE | vk::AccessFlags::SHADER_READ,
                )
                .dst_access_mask(
                    vk::AccessFlags::SHADER_WRITE | vk::AccessFlags::SHADER_READ,
                );
            self.device.cmd_pipeline_barrier(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                vk::DependencyFlags::empty(),
                &[execution],
                &[],
                &[],
            );
            if let Some(runner) = self.lsfg.as_ref() {
                runner.record_analysis(
                    &self.device,
                    command,
                    self.lsfg_frames,
                    self.history_curr,
                );
            }
            if self.query_supported {
                self.device.cmd_write_timestamp(
                    command,
                    vk::PipelineStageFlags::COMPUTE_SHADER,
                    self.query_pool,
                    query_base + 1,
                );
            }
            if let Some(runner) = self.lsfg.as_ref() {
                runner.record_generate_flow(&self.device, command, self.lsfg_frames);
            }
            if self.query_supported {
                self.device.cmd_write_timestamp(
                    command,
                    vk::PipelineStageFlags::COMPUTE_SHADER,
                    self.query_pool,
                    query_base + 2,
                );
            }
        } else if self.query_supported {
            self.device.cmd_write_timestamp(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                self.query_pool,
                query_base + 1,
            );
            self.device.cmd_write_timestamp(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                self.query_pool,
                query_base + 2,
            );
        }
        self.device.end_command_buffer(command).map_err(|_| ())?;
        let command_buffers = [command];
        let submit = vk::SubmitInfo::default().command_buffers(&command_buffers);
        let fence = self.compute_fences[slot];
        let _ = self.device.reset_fences(&[fence]);
        self.device
            .queue_submit(self.queue, &[submit], fence)
            .map_err(|_| {
                log_warn("compute submission failed");
            })?;
        self.compute_pending[slot] = true;
        self.compute_seq_counter = self.compute_seq_counter.wrapping_add(1);
        self.compute_seq[slot] = self.compute_seq_counter;
        self.upload_buffers[slot] = upload_buffer;
        self.upload_tokens[slot] = upload_token;
        Ok(())
    }

    pub fn present_real(
        &mut self,
        config: &LiveConfig,
        desired_present_ns: u64,
        arrival_ns: i64,
        history_slot: usize,
    ) -> bool {
        self.present_frame(
            config,
            1.0,
            true,
            desired_present_ns,
            arrival_ns,
            history_slot,
        )
    }

    pub fn present_generated(
        &mut self,
        t: f32,
        config: &LiveConfig,
        desired_present_ns: u64,
        arrival_ns: i64,
    ) -> bool {
        if !self.generation_ready {
            return false;
        }
        let slot = self.history_curr;
        self.present_frame(
            config,
            t.clamp(0.0, 1.0),
            false,
            desired_present_ns,
            arrival_ns,
            slot,
        )
    }

    fn present_frame(
        &mut self,
        config: &LiveConfig,
        t: f32,
        real: bool,
        desired_present_ns: u64,
        arrival_ns: i64,
        history_slot: usize,
    ) -> bool {
        if !self.has_frames() || self.swapchain == vk::SwapchainKHR::null() {
            return false;
        }
        unsafe {
            let slot = self.claim_draw_slot();
            let acquire_sem = match self.acquire_semaphores.get(slot).copied() {
                Some(semaphore) => semaphore,
                None => return false,
            };
            let image_index = match self.acquire_image(acquire_sem) {
                Ok(index) => index,
                Err(()) => return false,
            };
            let present_sem = match self.render_finished_semaphores.get(image_index as usize).copied() {
                Some(semaphore) => semaphore,
                None => {
                    self.reset_acquire_semaphore(slot);
                    return false;
                }
            };
            let mut submitted = false;
            let drawn = self.record_draw(
                slot,
                image_index,
                acquire_sem,
                present_sem,
                &mut submitted,
                t,
                real,
                config,
                desired_present_ns,
                arrival_ns,
                history_slot,
            );
            if drawn.is_err() && !submitted {
                self.reset_acquire_semaphore(slot);
            }
            drawn.is_ok()
        }
    }

    unsafe fn record_draw(
        &mut self,
        slot: usize,
        image_index: u32,
        acquire_sem: vk::Semaphore,
        present_sem: vk::Semaphore,
        submitted: &mut bool,
        t: f32,
        real: bool,
        config: &LiveConfig,
        desired_present_ns: u64,
        arrival_ns: i64,
        history_slot: usize,
    ) -> Result<(), ()> {
        let command = self.draw_command_buffers[slot];
        self.draw_cycle[slot] = self.frame_seq;
        let source_slot = if history_slot < self.history.len() {
            history_slot
        } else {
            self.history_curr
        };
        let curr_history = self.history.get(source_slot).ok_or(())?;
        let curr_image = curr_history.image;
        let curr_width = self.last_input_width.max(1);
        let curr_height = self.last_input_height.max(1);
        let has_generated = !real
            && self.generation_ready
            && self
                .lsfg
                .as_ref()
                .and_then(|runner| runner.generated_view(slot))
                .is_some();
        let rcas_set = if has_generated {
            self.rcas_generated_sets[slot]
        } else {
            self.rcas_history_sets[source_slot]
        };
        let is_real = real || !has_generated;
        let t_clamped = if is_real { 1.0 } else { t.clamp(0.0, 1.0) };
        let query_base = draw_query_base(slot);
        self.device
            .reset_command_buffer(command, vk::CommandBufferResetFlags::empty())
            .map_err(|_| ())?;
        self.device
            .begin_command_buffer(command, &vk::CommandBufferBeginInfo::default())
            .map_err(|_| ())?;
        if self.query_supported {
            self.device
                .cmd_reset_query_pool(command, self.query_pool, query_base, QUERY_PER_DRAW);
            self.device.cmd_write_timestamp(
                command,
                vk::PipelineStageFlags::TOP_OF_PIPE,
                self.query_pool,
                query_base,
            );
        }
        let range = vk::ImageSubresourceRange::default()
            .aspect_mask(vk::ImageAspectFlags::COLOR)
            .base_mip_level(0)
            .level_count(1)
            .base_array_layer(0)
            .layer_count(1);
        if has_generated {
            let generated_image = self
                .lsfg
                .as_ref()
                .and_then(|runner| runner.generated_image(slot))
                .ok_or(())?;
            let war = vk::ImageMemoryBarrier::default()
                .old_layout(vk::ImageLayout::GENERAL)
                .new_layout(vk::ImageLayout::GENERAL)
                .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .image(generated_image)
                .subresource_range(range)
                .src_access_mask(vk::AccessFlags::SHADER_READ)
                .dst_access_mask(vk::AccessFlags::SHADER_WRITE);
            self.device.cmd_pipeline_barrier(
                command,
                vk::PipelineStageFlags::FRAGMENT_SHADER,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                vk::DependencyFlags::empty(),
                &[],
                &[],
                &[war],
            );
            let execution = vk::MemoryBarrier::default()
                .src_access_mask(
                    vk::AccessFlags::SHADER_WRITE | vk::AccessFlags::SHADER_READ,
                )
                .dst_access_mask(
                    vk::AccessFlags::SHADER_WRITE | vk::AccessFlags::SHADER_READ,
                );
            self.device.cmd_pipeline_barrier(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                vk::DependencyFlags::empty(),
                &[execution],
                &[],
                &[],
            );
            let prev_image = self.history.get(self.history_prev).ok_or(())?.image;
            let curr_hist_image = self.history.get(self.history_curr).ok_or(())?.image;
            for history_image in [prev_image, curr_hist_image] {
                let history_read = vk::ImageMemoryBarrier::default()
                    .old_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                    .new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                    .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                    .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                    .image(history_image)
                    .subresource_range(range)
                    .src_access_mask(
                        vk::AccessFlags::COLOR_ATTACHMENT_WRITE | vk::AccessFlags::SHADER_WRITE,
                    )
                    .dst_access_mask(vk::AccessFlags::SHADER_READ);
                self.device.cmd_pipeline_barrier(
                    command,
                    vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT
                        | vk::PipelineStageFlags::COMPUTE_SHADER,
                    vk::PipelineStageFlags::COMPUTE_SHADER | vk::PipelineStageFlags::FRAGMENT_SHADER,
                    vk::DependencyFlags::empty(),
                    &[],
                    &[],
                    &[history_read],
                );
            }
            if let Some(runner) = self.lsfg.as_ref() {
                runner.update_pass_timestamp(&self.device, slot, t_clamped);
                runner.record_generate_final(
                    &self.device,
                    command,
                    slot,
                    self.history_prev,
                    self.history_curr,
                );
            }
            if self.query_supported {
                self.device.cmd_write_timestamp(
                    command,
                    vk::PipelineStageFlags::COMPUTE_SHADER,
                    self.query_pool,
                    query_base + 1,
                );
            }
            let raw = vk::ImageMemoryBarrier::default()
                .old_layout(vk::ImageLayout::GENERAL)
                .new_layout(vk::ImageLayout::GENERAL)
                .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .image(generated_image)
                .subresource_range(range)
                .src_access_mask(vk::AccessFlags::SHADER_WRITE)
                .dst_access_mask(vk::AccessFlags::SHADER_READ);
            self.device.cmd_pipeline_barrier(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                vk::PipelineStageFlags::FRAGMENT_SHADER,
                vk::DependencyFlags::empty(),
                &[],
                &[],
                &[raw],
            );
        } else {
            let source_barrier = vk::ImageMemoryBarrier::default()
                .old_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                .new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .image(curr_image)
                .subresource_range(range)
                .src_access_mask(
                    vk::AccessFlags::SHADER_WRITE | vk::AccessFlags::COLOR_ATTACHMENT_WRITE,
                )
                .dst_access_mask(vk::AccessFlags::SHADER_READ);
            self.device.cmd_pipeline_barrier(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER
                    | vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT,
                vk::PipelineStageFlags::FRAGMENT_SHADER,
                vk::DependencyFlags::empty(),
                &[],
                &[],
                &[source_barrier],
            );
        }
        if !has_generated && self.query_supported {
            self.device.cmd_write_timestamp(
                command,
                vk::PipelineStageFlags::COMPUTE_SHADER,
                self.query_pool,
                query_base + 1,
            );
        }
        let render_area = vk::Rect2D {
            offset: vk::Offset2D { x: 0, y: 0 },
            extent: self.extent,
        };
        let clear_values = [vk::ClearValue {
            color: vk::ClearColorValue {
                float32: [0.0, 0.0, 0.0, 1.0],
            },
        }];
        let render_pass_begin = vk::RenderPassBeginInfo::default()
            .render_pass(self.render_pass)
            .framebuffer(self.framebuffers[image_index as usize])
            .render_area(render_area)
            .clear_values(&clear_values);
        self.device
            .cmd_begin_render_pass(command, &render_pass_begin, vk::SubpassContents::INLINE);
        let srgb_target = is_srgb_format(self.swapchain_format);
        let use_fast_copy =
            !srgb_target && config.sharpness <= 0.001 && config.hdr_intensity <= 0.001;
        let (logical_src_w, logical_src_h) = if is_quarter_turn(self.pre_transform) {
            (curr_height, curr_width)
        } else {
            (curr_width, curr_height)
        };
        let (viewport_x, viewport_y, viewport_width, viewport_height) = fit_viewport(
            logical_src_w,
            logical_src_h,
            self.extent.width,
            self.extent.height,
        );
        if viewport_x != 0
            || viewport_y != 0
            || viewport_width as u32 != self.extent.width
            || viewport_height as u32 != self.extent.height
        {
            let clear_attachment = vk::ClearAttachment {
                aspect_mask: vk::ImageAspectFlags::COLOR,
                color_attachment: 0,
                clear_value: vk::ClearValue {
                    color: vk::ClearColorValue {
                        float32: [0.0, 0.0, 0.0, 1.0],
                    },
                },
            };
            let clear_rect = vk::ClearRect {
                rect: render_area,
                base_array_layer: 0,
                layer_count: 1,
            };
            self.device
                .cmd_clear_attachments(command, &[clear_attachment], &[clear_rect]);
        }
        let viewport = vk::Viewport {
            x: viewport_x as f32,
            y: viewport_y as f32,
            width: viewport_width as f32,
            height: viewport_height as f32,
            min_depth: 0.0,
            max_depth: 1.0,
        };
        let scissor = vk::Rect2D {
            offset: vk::Offset2D {
                x: viewport_x,
                y: viewport_y,
            },
            extent: vk::Extent2D {
                width: viewport_width.max(1) as u32,
                height: viewport_height.max(1) as u32,
            },
        };
        let constants = PushConstants {
            src_texel_size: [1.0 / curr_width as f32, 1.0 / curr_height as f32],
            src_dimensions: [curr_width as f32, curr_height as f32],
            interpolation: transform_mode_code(self.pre_transform),
            sharpness: config.sharpness.clamp(0.0, 1.0),
            reserved: [
                config.hdr_intensity.clamp(0.0, 1.0),
                if srgb_target { 1.0 } else { 0.0 },
            ],
        };
        let constant_bytes = std::slice::from_raw_parts(
            &constants as *const PushConstants as *const u8,
            std::mem::size_of::<PushConstants>(),
        );
        if use_fast_copy {
            self.device.cmd_bind_pipeline(
                command,
                vk::PipelineBindPoint::GRAPHICS,
                self.present_copy_pipeline,
            );
            self.device.cmd_set_viewport(command, 0, &[viewport]);
            self.device.cmd_set_scissor(command, 0, &[scissor]);
            self.device.cmd_push_constants(
                command,
                self.rcas_pipeline_layout,
                vk::ShaderStageFlags::VERTEX | vk::ShaderStageFlags::FRAGMENT,
                0,
                constant_bytes,
            );
        } else {
            self.device.cmd_bind_pipeline(
                command,
                vk::PipelineBindPoint::GRAPHICS,
                self.rcas_pipeline,
            );
            self.device.cmd_set_viewport(command, 0, &[viewport]);
            self.device.cmd_set_scissor(command, 0, &[scissor]);
            self.device.cmd_push_constants(
                command,
                self.rcas_pipeline_layout,
                vk::ShaderStageFlags::VERTEX | vk::ShaderStageFlags::FRAGMENT,
                0,
                constant_bytes,
            );
            self.sharp_push_count = self.sharp_push_count.wrapping_add(1);
        }
        self.device.cmd_bind_descriptor_sets(
            command,
            vk::PipelineBindPoint::GRAPHICS,
            self.rcas_pipeline_layout,
            0,
            &[rcas_set],
            &[],
        );
        self.device.cmd_draw(command, 3, 1, 0, 0);
        self.device.cmd_end_render_pass(command);
        if self.query_supported {
            self.device.cmd_write_timestamp(
                command,
                vk::PipelineStageFlags::BOTTOM_OF_PIPE,
                self.query_pool,
                query_base + 2,
            );
        }
        let swapchain_image = self.swapchain_images[image_index as usize];
        if is_real {
            self.readback_tick = self.readback_tick.wrapping_add(1);
        }
        let do_readback = is_real
            && self.readback_slot.is_none()
            && (self.valid_frame_count < 2 || self.readback_tick % 15 == 0);
        if do_readback {
            self.record_luma_readback(command, swapchain_image, range);
        }
        self.device.end_command_buffer(command).map_err(|_| ())?;
        let command_buffers = [command];
        let wait_semaphores = [acquire_sem];
        let wait_stages = [vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT];
        let signal_semaphores = [present_sem];
        let submit = vk::SubmitInfo::default()
            .wait_semaphores(&wait_semaphores)
            .wait_dst_stage_mask(&wait_stages)
            .command_buffers(&command_buffers)
            .signal_semaphores(&signal_semaphores);
        let fence = self.render_fences[slot];
        let _ = self.device.reset_fences(&[fence]);
        self.device
            .queue_submit(self.queue, &[submit], fence)
            .map_err(|_| {
                log_warn("command submission failed");
            })?;
        *submitted = true;
        self.render_pending[slot] = true;
        if has_generated {
            self.gen_ticks = self.gen_ticks.wrapping_add(1);
        }
        self.draw_seq_counter = self.draw_seq_counter.wrapping_add(1);
        self.draw_seq[slot] = self.draw_seq_counter;
        if do_readback {
            self.readback_slot = Some(slot);
        }
        let present_id = self.next_present_id.max(1);
        self.next_present_id = self.next_present_id.wrapping_add(1).max(1);
        self.present_meta.push_back(PresentMeta {
            present_id,
            arrival_ns,
            t: t_clamped,
            real: is_real,
        });
        while self.present_meta.len() > 48 {
            self.present_meta.pop_front();
        }
        let present_times = [vk::PresentTimeGOOGLE::default()
            .present_id(present_id)
            .desired_present_time(desired_present_ns)];
        let mut times_info = vk::PresentTimesInfoGOOGLE::default().times(&present_times);
        let swapchains = [self.swapchain];
        let image_indices = [image_index];
        let mut present = vk::PresentInfoKHR::default()
            .wait_semaphores(&signal_semaphores)
            .swapchains(&swapchains)
            .image_indices(&image_indices);
        if self.display_timing.is_some() {
            present = present.push_next(&mut times_info);
        }
        let present_result = self.swapchain_loader.queue_present(self.queue, &present);
        if present_result.is_ok() || present_result == Err(vk::Result::SUBOPTIMAL_KHR) {
            crate::compositor::mark_present();
        }
        if let Err(error) = present_result {
            if error == vk::Result::SUBOPTIMAL_KHR {
                self.suboptimal_count = self.suboptimal_count.wrapping_add(1);
                let caps = self
                    .surface_loader
                    .get_physical_device_surface_capabilities(self.physical_device, self.surface);
                if let Ok(caps) = caps {
                    self.surface_current_transform = caps.current_transform;
                    store_swapchain_diag(format!(
                        "swapchain=extent={}x{} fmt={} cs={} preTransform={} currentTransform={} suboptimal={}",
                        self.extent.width,
                        self.extent.height,
                        self.swapchain_format.as_raw(),
                        self.swapchain_color_space.as_raw(),
                        self.pre_transform.as_raw(),
                        self.surface_current_transform.as_raw(),
                        self.suboptimal_count
                    ));
                    let desired_pre = choose_pre_transform(&caps);
                    let desired_extent = choose_extent(
                        &caps,
                        self.surface_width,
                        self.surface_height,
                        desired_pre,
                    );
                    if should_recreate_on_suboptimal_transform(
                        self.extent,
                        desired_extent,
                        self.pre_transform,
                        desired_pre,
                    ) {
                        log_warn("swapchain suboptimal extent or transform changed");
                        let _ = self.recreate_swapchain();
                    } else if self.suboptimal_count == 1 {
                        log_warn(&format!(
                            "swapchain suboptimal transform hint ignored extent={}x{} pre={} current={}",
                            self.extent.width,
                            self.extent.height,
                            self.pre_transform.as_raw(),
                            caps.current_transform.as_raw()
                        ));
                    }
                } else {
                    store_swapchain_diag(format!(
                        "swapchain=extent={}x{} fmt={} cs={} preTransform={} currentTransform={} suboptimal={}",
                        self.extent.width,
                        self.extent.height,
                        self.swapchain_format.as_raw(),
                        self.swapchain_color_space.as_raw(),
                        self.pre_transform.as_raw(),
                        self.surface_current_transform.as_raw(),
                        self.suboptimal_count
                    ));
                }
            } else if error == vk::Result::ERROR_OUT_OF_DATE_KHR {
                log_warn("swapchain out of date");
                let _ = self.recreate_swapchain();
            }
        }
        self.last_present = Instant::now();
        Ok(())
    }

    unsafe fn record_luma_readback(
        &self,
        command: vk::CommandBuffer,
        swapchain_image: vk::Image,
        range: vk::ImageSubresourceRange,
    ) {
        let to_transfer = vk::ImageMemoryBarrier::default()
            .old_layout(vk::ImageLayout::PRESENT_SRC_KHR)
            .new_layout(vk::ImageLayout::TRANSFER_SRC_OPTIMAL)
            .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .image(swapchain_image)
            .subresource_range(range)
            .src_access_mask(vk::AccessFlags::COLOR_ATTACHMENT_WRITE)
            .dst_access_mask(vk::AccessFlags::TRANSFER_READ);
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::COLOR_ATTACHMENT_OUTPUT,
            vk::PipelineStageFlags::TRANSFER,
            vk::DependencyFlags::empty(),
            &[],
            &[],
            &[to_transfer],
        );
        let luma_to_dst = vk::ImageMemoryBarrier::default()
            .old_layout(if self.luma_initialized {
                vk::ImageLayout::TRANSFER_SRC_OPTIMAL
            } else {
                vk::ImageLayout::UNDEFINED
            })
            .new_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL)
            .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .image(self.luma_image)
            .subresource_range(range)
            .src_access_mask(vk::AccessFlags::TRANSFER_READ)
            .dst_access_mask(vk::AccessFlags::TRANSFER_WRITE);
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::TRANSFER,
            vk::PipelineStageFlags::TRANSFER,
            vk::DependencyFlags::empty(),
            &[],
            &[],
            &[luma_to_dst],
        );
        let blit = vk::ImageBlit::default()
            .src_subresource(
                vk::ImageSubresourceLayers::default()
                    .aspect_mask(vk::ImageAspectFlags::COLOR)
                    .mip_level(0)
                    .base_array_layer(0)
                    .layer_count(1),
            )
            .src_offsets([
                vk::Offset3D { x: 0, y: 0, z: 0 },
                vk::Offset3D {
                    x: self.extent.width as i32,
                    y: self.extent.height as i32,
                    z: 1,
                },
            ])
            .dst_subresource(
                vk::ImageSubresourceLayers::default()
                    .aspect_mask(vk::ImageAspectFlags::COLOR)
                    .mip_level(0)
                    .base_array_layer(0)
                    .layer_count(1),
            )
            .dst_offsets([
                vk::Offset3D { x: 0, y: 0, z: 0 },
                vk::Offset3D {
                    x: PROBE_WIDTH as i32,
                    y: PROBE_HEIGHT as i32,
                    z: 1,
                },
            ]);
        self.device.cmd_blit_image(
            command,
            swapchain_image,
            vk::ImageLayout::TRANSFER_SRC_OPTIMAL,
            self.luma_image,
            vk::ImageLayout::TRANSFER_DST_OPTIMAL,
            &[blit],
            vk::Filter::LINEAR,
        );
        let to_luma_src = vk::ImageMemoryBarrier::default()
            .old_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL)
            .new_layout(vk::ImageLayout::TRANSFER_SRC_OPTIMAL)
            .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .image(self.luma_image)
            .subresource_range(range)
            .src_access_mask(vk::AccessFlags::TRANSFER_WRITE)
            .dst_access_mask(vk::AccessFlags::TRANSFER_READ);
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::TRANSFER,
            vk::PipelineStageFlags::TRANSFER,
            vk::DependencyFlags::empty(),
            &[],
            &[],
            &[to_luma_src],
        );
        let copy_region = vk::BufferImageCopy::default()
            .buffer_offset(0)
            .buffer_row_length(0)
            .buffer_image_height(0)
            .image_subresource(
                vk::ImageSubresourceLayers::default()
                    .aspect_mask(vk::ImageAspectFlags::COLOR)
                    .mip_level(0)
                    .base_array_layer(0)
                    .layer_count(1),
            )
            .image_offset(vk::Offset3D { x: 0, y: 0, z: 0 })
            .image_extent(vk::Extent3D {
                width: PROBE_WIDTH,
                height: PROBE_HEIGHT,
                depth: 1,
            });
        self.device.cmd_copy_image_to_buffer(
            command,
            self.luma_image,
            vk::ImageLayout::TRANSFER_SRC_OPTIMAL,
            self.readback_buffer,
            &[copy_region],
        );
        let to_present = vk::ImageMemoryBarrier::default()
            .old_layout(vk::ImageLayout::TRANSFER_SRC_OPTIMAL)
            .new_layout(vk::ImageLayout::PRESENT_SRC_KHR)
            .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
            .image(swapchain_image)
            .subresource_range(range)
            .src_access_mask(vk::AccessFlags::TRANSFER_READ)
            .dst_access_mask(vk::AccessFlags::MEMORY_READ);
        self.device.cmd_pipeline_barrier(
            command,
            vk::PipelineStageFlags::TRANSFER,
            vk::PipelineStageFlags::BOTTOM_OF_PIPE,
            vk::DependencyFlags::empty(),
            &[],
            &[],
            &[to_present],
        );
    }

    pub fn has_frames(&self) -> bool {
        self.history.len() >= HISTORY_SLOTS
            && self.frame_curr.is_some()
            && self.history_curr < self.history.len()
    }

    unsafe fn acquire_image(&mut self, acquire_sem: vk::Semaphore) -> Result<u32, ()> {
        match self.swapchain_loader.acquire_next_image(
            self.swapchain,
            8_000_000,
            acquire_sem,
            vk::Fence::null(),
        ) {
            Ok((index, _)) => Ok(index),
            Err(vk::Result::ERROR_OUT_OF_DATE_KHR) => {
                self.recreate_swapchain()?;
                Err(())
            }
            Err(vk::Result::TIMEOUT) | Err(vk::Result::NOT_READY) => {
                self.acquire_timeouts = self.acquire_timeouts.saturating_add(1);
                if self.acquire_timeouts <= 3 || self.acquire_timeouts % 60 == 0 {
                    log_warn(&format!("acquire image timeout total={}", self.acquire_timeouts));
                }
                Err(())
            }
            Err(error) => {
                self.acquire_timeouts = self.acquire_timeouts.saturating_add(1);
                log_warn(&format!("acquire image failed {error:?}"));
                Err(())
            }
        }
    }

    unsafe fn reset_acquire_semaphore(&mut self, slot: usize) {
        self.device.device_wait_idle().ok();
        if let Ok(fresh) = self
            .device
            .create_semaphore(&vk::SemaphoreCreateInfo::default(), None)
        {
            if let Some(target) = self.acquire_semaphores.get_mut(slot) {
                let stale = std::mem::replace(target, fresh);
                self.device.destroy_semaphore(stale, None);
            } else {
                self.device.destroy_semaphore(fresh, None);
            }
        }
    }

    unsafe fn recreate_acquire_semaphores(&mut self) {
        for semaphore in self.acquire_semaphores.drain(..) {
            self.device.destroy_semaphore(semaphore, None);
        }
        if let Ok(fresh) = create_semaphores(&self.device, DRAW_SLOTS) {
            self.acquire_semaphores = fresh;
        }
    }

    unsafe fn import_frame(
        &self,
        buffer: *mut c_void,
        desc: &HardwareBufferDesc,
    ) -> Result<Frame, ()> {
        acquire_buffer(buffer);
        let mut format_props = vk::AndroidHardwareBufferFormatPropertiesANDROID::default();
        let mut properties = vk::AndroidHardwareBufferPropertiesANDROID::default();
        properties.p_next = &mut format_props as *mut _ as *mut c_void;
        let queried = (self.get_ahb_properties)(self.device.handle(), buffer, &mut properties);
        if queried != vk::Result::SUCCESS {
            release_buffer(buffer);
            return Err(());
        }
        let external_format = format_props.external_format;
        let use_external_format =
            format_props.format == vk::Format::UNDEFINED && external_format != 0;
        let image_format = if use_external_format {
            vk::Format::UNDEFINED
        } else {
            format_props.format
        };
        if image_format == vk::Format::UNDEFINED && !use_external_format {
            log_warn(&format!(
                "ahb import unsupported format={} ext={external_format}",
                format_props.format.as_raw()
            ));
            release_buffer(buffer);
            return Err(());
        }
        let width = desc.width.max(1);
        let height = desc.height.max(1);
        let range = vk::ImageSubresourceRange::default()
            .aspect_mask(vk::ImageAspectFlags::COLOR)
            .base_mip_level(0)
            .level_count(1)
            .base_array_layer(0)
            .layer_count(1);
        let mut external_memory = vk::ExternalMemoryImageCreateInfo::default()
            .handle_types(vk::ExternalMemoryHandleTypeFlags::ANDROID_HARDWARE_BUFFER_ANDROID);
        let mut external_format_info =
            vk::ExternalFormatANDROID::default().external_format(external_format);
        let mut image_info = vk::ImageCreateInfo::default()
            .image_type(vk::ImageType::TYPE_2D)
            .format(image_format)
            .extent(vk::Extent3D {
                width,
                height,
                depth: 1,
            })
            .mip_levels(1)
            .array_layers(1)
            .samples(vk::SampleCountFlags::TYPE_1)
            .tiling(vk::ImageTiling::OPTIMAL)
            .usage(vk::ImageUsageFlags::SAMPLED)
            .sharing_mode(vk::SharingMode::EXCLUSIVE)
            .initial_layout(vk::ImageLayout::UNDEFINED)
            .push_next(&mut external_memory);
        if use_external_format {
            image_info = image_info.push_next(&mut external_format_info);
        }
        let image = match self.device.create_image(&image_info, None) {
            Ok(image) => image,
            Err(error) => {
                log_warn(&format!(
                    "ahb create_image failed {error:?} fmt={} ext={external_format} useExt={use_external_format} size={width}x{height}",
                    image_format.as_raw()
                ));
                release_buffer(buffer);
                return Err(());
            }
        };
        let requirements = self.device.get_image_memory_requirements(image);
        let memory_type = match self.find_memory_type(properties.memory_type_bits) {
            Some(index) => index,
            None => {
                log_warn(&format!(
                    "ahb memory_type missing bits={} fmt={} ext={external_format}",
                    properties.memory_type_bits,
                    image_format.as_raw()
                ));
                self.device.destroy_image(image, None);
                release_buffer(buffer);
                return Err(());
            }
        };
        let mut import_info =
            vk::ImportAndroidHardwareBufferInfoANDROID::default().buffer(buffer as *mut c_void);
        let mut dedicated = vk::MemoryDedicatedAllocateInfo::default().image(image);
        dedicated.p_next = &mut import_info as *mut _ as *const c_void;
        let allocation_info = vk::MemoryAllocateInfo::default()
            .allocation_size(properties.allocation_size.max(requirements.size))
            .memory_type_index(memory_type)
            .push_next(&mut dedicated);
        let memory = match self.device.allocate_memory(&allocation_info, None) {
            Ok(memory) => memory,
            Err(error) => {
                log_warn(&format!(
                    "ahb allocate_memory failed {error:?} fmt={} ext={external_format} useExt={use_external_format} size={width}x{height}",
                    image_format.as_raw()
                ));
                self.device.destroy_image(image, None);
                release_buffer(buffer);
                return Err(());
            }
        };
        if let Err(error) = self.device.bind_image_memory(image, memory, 0) {
            log_warn(&format!(
                "ahb bind_image_memory failed {error:?} fmt={} ext={external_format} useExt={use_external_format} size={width}x{height}",
                image_format.as_raw()
            ));
            self.device.free_memory(memory, None);
            self.device.destroy_image(image, None);
            release_buffer(buffer);
            return Err(());
        }
        let mut conversion = vk::SamplerYcbcrConversion::null();
        let mut has_conversion = false;
        let mut view_conversion = vk::SamplerYcbcrConversionInfo::default();
        let mut sampler_conversion = vk::SamplerYcbcrConversionInfo::default();
        let sampler_info = if use_external_format {
            let mut format_chain =
                vk::ExternalFormatANDROID::default().external_format(external_format);
            let conversion_info = vk::SamplerYcbcrConversionCreateInfo::default()
                .format(vk::Format::UNDEFINED)
                .ycbcr_model(format_props.suggested_ycbcr_model)
                .ycbcr_range(format_props.suggested_ycbcr_range)
                .components(format_props.sampler_ycbcr_conversion_components)
                .x_chroma_offset(format_props.suggested_x_chroma_offset)
                .y_chroma_offset(format_props.suggested_y_chroma_offset)
                .chroma_filter(vk::Filter::LINEAR)
                .force_explicit_reconstruction(false)
                .push_next(&mut format_chain);
            conversion = match self
                .device
                .create_sampler_ycbcr_conversion(&conversion_info, None)
            {
                Ok(conversion) => conversion,
                Err(error) => {
                    log_warn(&format!(
                        "ahb ycbcr conversion failed {error:?} ext={external_format} size={width}x{height}"
                    ));
                    self.device.free_memory(memory, None);
                    self.device.destroy_image(image, None);
                    release_buffer(buffer);
                    return Err(());
                }
            };
            has_conversion = true;
            view_conversion = vk::SamplerYcbcrConversionInfo::default().conversion(conversion);
            sampler_conversion.conversion = conversion;
            vk::SamplerCreateInfo::default()
                .mag_filter(vk::Filter::LINEAR)
                .min_filter(vk::Filter::LINEAR)
                .mipmap_mode(vk::SamplerMipmapMode::NEAREST)
                .address_mode_u(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                .address_mode_v(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                .address_mode_w(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                .push_next(&mut sampler_conversion)
        } else {
            vk::SamplerCreateInfo::default()
                .mag_filter(vk::Filter::LINEAR)
                .min_filter(vk::Filter::LINEAR)
                .mipmap_mode(vk::SamplerMipmapMode::NEAREST)
                .address_mode_u(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                .address_mode_v(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                .address_mode_w(vk::SamplerAddressMode::CLAMP_TO_EDGE)
        };
        let sampler = match self.device.create_sampler(&sampler_info, None) {
            Ok(sampler) => sampler,
            Err(error) => {
                log_warn(&format!(
                    "ahb create_sampler failed {error:?} fmt={} ext={external_format} useExt={use_external_format}",
                    image_format.as_raw()
                ));
                if has_conversion {
                    self.device.destroy_sampler_ycbcr_conversion(conversion, None);
                }
                self.device.free_memory(memory, None);
                self.device.destroy_image(image, None);
                release_buffer(buffer);
                return Err(());
            }
        };
        let mut view_info = vk::ImageViewCreateInfo::default()
            .image(image)
            .view_type(vk::ImageViewType::TYPE_2D)
            .format(image_format)
            .subresource_range(range);
        if use_external_format {
            view_info = view_info.push_next(&mut view_conversion);
        }
        let view = match self.device.create_image_view(&view_info, None) {
            Ok(view) => view,
            Err(error) => {
                log_warn(&format!(
                    "ahb create_image_view failed {error:?} fmt={} ext={external_format} useExt={use_external_format} size={width}x{height}",
                    image_format.as_raw()
                ));
                self.device.destroy_sampler(sampler, None);
                if has_conversion {
                    self.device.destroy_sampler_ycbcr_conversion(conversion, None);
                }
                self.device.free_memory(memory, None);
                self.device.destroy_image(image, None);
                release_buffer(buffer);
                return Err(());
            }
        };
        let ycbcr_copy = if use_external_format {
            match create_ycbcr_copy_pipeline(&self.device, self.copy_render_pass, sampler, view) {
                Ok(pipeline) => Some(pipeline),
                Err(()) => {
                    log_warn(&format!(
                        "ahb ycbcr copy pipeline failed fmt={} ext={external_format} size={width}x{height}",
                        image_format.as_raw()
                    ));
                    self.device.destroy_image_view(view, None);
                    self.device.destroy_sampler(sampler, None);
                    if has_conversion {
                        self.device.destroy_sampler_ycbcr_conversion(conversion, None);
                    }
                    self.device.free_memory(memory, None);
                    self.device.destroy_image(image, None);
                    release_buffer(buffer);
                    return Err(());
                }
            }
        } else {
            None
        };
        store_import_diag(format!(
            "ahb_import=fmt={} ext={external_format} useExt={use_external_format} ahbFmt={} size={width}x{height} stride={}",
            image_format.as_raw(),
            desc.format,
            desc.stride
        ));
        Ok(Frame {
            buffer,
            image,
            memory,
            view,
            sampler,
            conversion,
            has_conversion,
            ycbcr_copy,
            width,
            height,
        })
    }

    unsafe fn destroy_frame(&mut self, frame: Frame) {
        if let Some(ycbcr) = frame.ycbcr_copy {
            self.device.destroy_descriptor_pool(ycbcr.descriptor_pool, None);
            self.device.destroy_pipeline(ycbcr.pipeline, None);
            self.device.destroy_pipeline_layout(ycbcr.pipeline_layout, None);
            self.device.destroy_descriptor_set_layout(ycbcr.set_layout, None);
        }
        self.device.destroy_sampler(frame.sampler, None);
        self.device.destroy_image_view(frame.view, None);
        if frame.has_conversion {
            self.device
                .destroy_sampler_ycbcr_conversion(frame.conversion, None);
        }
        self.device.free_memory(frame.memory, None);
        self.device.destroy_image(frame.image, None);
        release_buffer(frame.buffer);
    }

    fn destroy_frames(&mut self) {
        let frames: Vec<Frame> = self.import_cache.drain().map(|(_, frame)| frame).collect();
        for frame in frames {
            unsafe { self.destroy_frame(frame) };
        }
        self.frame_curr = None;
        self.frame_prev = None;
    }

    unsafe fn poll_fences(&mut self) {
        for index in 0..self.compute_pending.len() {
            if self.compute_pending[index]
                && self.device.get_fence_status(self.compute_fences[index]) == Ok(true)
            {
                self.compute_pending[index] = false;
            }
        }
        for index in 0..self.render_pending.len() {
            if self.render_pending[index]
                && self.device.get_fence_status(self.render_fences[index]) == Ok(true)
            {
                self.render_pending[index] = false;
            }
        }
    }

    unsafe fn claim_compute_slot(&mut self) -> usize {
        let start = self.compute_index;
        for offset in 0..COMPUTE_SLOTS {
            let slot = (start + offset) % COMPUTE_SLOTS;
            if !self.compute_pending[slot]
                || self.device.get_fence_status(self.compute_fences[slot]) == Ok(true)
            {
                self.compute_pending[slot] = false;
                self.compute_index = (slot + 1) % COMPUTE_SLOTS;
                return slot;
            }
        }
        let slot = start;
        let fence = self.compute_fences[slot];
        let _ = self.device.wait_for_fences(&[fence], true, FENCE_TIMEOUT_NS);
        self.compute_pending[slot] = false;
        self.compute_index = (slot + 1) % COMPUTE_SLOTS;
        slot
    }

    unsafe fn claim_draw_slot(&mut self) -> usize {
        let start = self.draw_index;
        for offset in 0..DRAW_SLOTS {
            let slot = (start + offset) % DRAW_SLOTS;
            if self.readback_slot == Some(slot)
                && self.device.get_fence_status(self.render_fences[slot]) == Ok(true)
            {
                self.poll_readback();
            }
            if self.readback_slot == Some(slot) {
                continue;
            }
            if !self.render_pending[slot]
                || self.device.get_fence_status(self.render_fences[slot]) == Ok(true)
            {
                self.render_pending[slot] = false;
                self.draw_index = (slot + 1) % DRAW_SLOTS;
                return slot;
            }
        }
        let slot = start;
        if self.readback_slot == Some(slot) {
            let fence = self.render_fences[slot];
            let _ = self.device.wait_for_fences(&[fence], true, FENCE_TIMEOUT_NS);
            self.poll_readback();
            if self.readback_slot == Some(slot) {
                self.readback_slot = None;
            }
        }
        let fence = self.render_fences[slot];
        let _ = self.device.wait_for_fences(&[fence], true, FENCE_TIMEOUT_NS);
        self.render_pending[slot] = false;
        self.draw_index = (slot + 1) % DRAW_SLOTS;
        slot
    }

    pub unsafe fn poll_readback(&mut self) {
        self.poll_timings();
        let slot = match self.readback_slot {
            Some(slot) => slot,
            None => return,
        };
        let fence = self.render_fences[slot];
        if self.device.get_fence_status(fence) != Ok(true) {
            return;
        }
        self.render_pending[slot] = false;
        self.readback_slot = None;
        self.luma_initialized = true;
        let mut max_luma = 0.0f32;
        let mut signature = 0.0f32;
        for index in 0..(PROBE_WIDTH * PROBE_HEIGHT) as usize {
            let base = self.readback_ptr.add(index * 4);
            let red = *base as f32 / 255.0;
            let green = *base.add(1) as f32 / 255.0;
            let blue = *base.add(2) as f32 / 255.0;
            let luma = 0.5 * green + 0.25 * (red + blue);
            signature += luma;
            if luma > max_luma {
                max_luma = luma;
            }
        }
        self.frame_signature = signature;
        self.non_zero_luma = max_luma > 0.03;
        if self.non_zero_luma {
            self.valid_frame_count = (self.valid_frame_count + 1).min(8);
        } else {
            self.valid_frame_count = 0;
        }
    }

    unsafe fn poll_timings(&mut self) {
        if !self.query_supported {
            return;
        }
        let period = self.timestamp_period as f64;
        let to_ms = |ticks: u64| (ticks as f64 * period / 1e6) as f32;
        let mut compute_ready: Vec<(u64, usize)> = Vec::new();
        for slot in 0..COMPUTE_SLOTS {
            let seq = self.compute_seq[slot];
            if seq > self.compute_seq_read
                && self.device.get_fence_status(self.compute_fences[slot]) == Ok(true)
            {
                compute_ready.push((seq, slot));
            }
        }
        compute_ready.sort_unstable();
        for (seq, slot) in compute_ready {
            let mut compute_results = [0u64; QUERY_PER_COMPUTE as usize];
            let compute_read = self.device.get_query_pool_results(
                self.query_pool,
                compute_query_base(slot),
                &mut compute_results,
                vk::QueryResultFlags::TYPE_64,
            );
            if compute_read.is_err() {
                continue;
            }
            self.compute_seq_read = seq;
            let flow = to_ms(compute_results[1].saturating_sub(compute_results[0]));
            if flow > 0.05 && flow < 50.0 {
                self.flow_ms = if self.flow_ms <= 0.0 {
                    flow
                } else {
                    self.flow_ms * 0.7 + flow * 0.3
                };
            }
            let gd = to_ms(compute_results[2].saturating_sub(compute_results[1]));
            if gd > 0.05 && gd < 50.0 {
                self.gd_ms = if self.gd_ms <= 0.0 {
                    gd
                } else {
                    self.gd_ms * 0.7 + gd * 0.3
                };
            }
        }
        let mut draw_ready: Vec<(u64, usize)> = Vec::new();
        for slot in 0..DRAW_SLOTS {
            let seq = self.draw_seq[slot];
            if seq > self.timing_seq_read
                && self.device.get_fence_status(self.render_fences[slot]) == Ok(true)
            {
                draw_ready.push((seq, slot));
            }
        }
        draw_ready.sort_unstable();
        for (seq, slot) in draw_ready {
            let mut results = [0u64; QUERY_PER_DRAW as usize];
            let draw_read = self.device.get_query_pool_results(
                self.query_pool,
                draw_query_base(slot),
                &mut results,
                vk::QueryResultFlags::TYPE_64,
            );
            if draw_read.is_err() {
                continue;
            }
            self.timing_seq_read = seq;
            let gen_sample = to_ms(results[1].saturating_sub(results[0]));
            if gen_sample > 0.15 && gen_sample < 50.0 {
                self.gen_ms = if self.gen_ms <= 0.0 {
                    gen_sample
                } else {
                    self.gen_ms * 0.7 + gen_sample * 0.3
                };
            }
            let sharpen_sample = to_ms(results[2].saturating_sub(results[1]));
            if sharpen_sample > 0.0 && sharpen_sample < 50.0 {
                self.sharpen_ms = if self.sharpen_ms <= 0.0 {
                    sharpen_sample
                } else {
                    self.sharpen_ms * 0.7 + sharpen_sample * 0.3
                };
            }
        }
    }

    pub fn flow_ms(&self) -> f32 {
        self.flow_ms
    }

    pub fn gpu_budget_ms(&self) -> f32 {
        let ratio = if self.accepted_captures > 0 {
            (self.gen_ticks as f64 / self.accepted_captures as f64).clamp(0.0, 3.0) as f32
        } else {
            0.0
        };
        let frames = 1.0 + ratio;
        (self.flow_ms + self.gd_ms + self.gen_ms * ratio + self.sharpen_ms * frames) / frames
    }

    pub fn gd_ms(&self) -> f32 {
        self.gd_ms
    }

    pub fn gen_ms(&self) -> f32 {
        self.gen_ms
    }

    pub fn sharpen_ms(&self) -> f32 {
        self.sharpen_ms
    }

    pub fn lat_mid_ms(&self) -> f32 {
        self.lat_mid_ms
    }

    pub fn lat_real_ms(&self) -> f32 {
        self.lat_real_ms
    }

    #[allow(dead_code)]
    pub fn latest_actual_present_ns(&self) -> u64 {
        self.latest_actual_present_ns
    }

    pub fn refresh_duration_ns(&self) -> u64 {
        self.refresh_duration_ns
    }

    pub fn google_display_timing(&self) -> bool {
        self.display_timing.is_some()
    }

    pub fn sample_presentations(&mut self) {
        if self.swapchain == vk::SwapchainKHR::null() {
            return;
        }
        if self.refresh_probe.elapsed().as_millis() >= 500 {
            self.refresh_probe = Instant::now();
            let measured_cycle = self
                .display_timing
                .as_ref()
                .and_then(|timing| unsafe { timing.get_refresh_cycle_duration(self.swapchain) }.ok())
                .map(|duration| duration.refresh_duration)
                .unwrap_or(0);
            if measured_cycle > 0 {
                let previous = self.refresh_duration_ns;
                let changed = previous == 0
                    || (measured_cycle as f64 - previous as f64).abs() / previous as f64 > 0.02;
                if changed {
                    self.refresh_duration_ns = measured_cycle;
                    log_warn(&format!(
                        "display refresh updated refreshMs={:.2}",
                        measured_cycle as f64 / 1e6
                    ));
                }
            }
        }
        let timing = match self.display_timing.as_ref() {
            Some(timing) => timing,
            None => return,
        };
        let records = match unsafe { timing.get_past_presentation_timing(self.swapchain) } {
            Ok(records) => records,
            Err(_) => return,
        };
        for record in records {
            if record.actual_present_time != 0 {
                self.last_timing_sample = Some(Instant::now());
                if record.present_id != 0 {
                    if let Some(index) = self
                        .present_meta
                        .iter()
                        .position(|meta| meta.present_id == record.present_id)
                    {
                        if let Some(meta) = self.present_meta.remove(index) {
                            let actual = record.actual_present_time as i64;
                            if meta.arrival_ns > 0 && actual > meta.arrival_ns {
                                let latency_ms = (actual - meta.arrival_ns) as f64 / 1e6;
                                if latency_ms > 0.0 && latency_ms < 250.0 {
                                    let value = latency_ms as f32;
                                    let target = if meta.real {
                                        &mut self.lat_real_ms
                                    } else if meta.t < 0.45 {
                                        &mut self.lat_first_ms
                                    } else {
                                        &mut self.lat_mid_ms
                                    };
                                    *target = if *target <= 0.0 {
                                        value
                                    } else {
                                        *target * 0.7 + value * 0.3
                                    };
                                }
                            }
                        }
                    }
                }
                while self.present_meta.len() > 24 {
                    self.present_meta.pop_front();
                }
                if record.actual_present_time > self.latest_actual_present_ns {
                    self.latest_actual_present_ns = record.actual_present_time;
                }
                if let Some(previous) = self.present_times.back() {
                    if record.actual_present_time > *previous {
                        let delta_ns = record.actual_present_time - *previous;
                        if delta_ns < 200_000_000 {
                            self.present_deltas.push_back(delta_ns);
                            while self.present_deltas.len() > 12 {
                                self.present_deltas.pop_front();
                            }
                        }
                    }
                }
                self.present_times.push_back(record.actual_present_time);
                let monotonic = self
                    .present_history
                    .back()
                    .map(|last| record.actual_present_time > *last)
                    .unwrap_or(true);
                if monotonic {
                    self.present_history.push_back(record.actual_present_time);
                    while let Some(front) = self.present_history.front() {
                        if record
                            .actual_present_time
                            .saturating_sub(*front)
                            > 30_000_000_000
                        {
                            self.present_history.pop_front();
                        } else {
                            break;
                        }
                    }
                }
            }
        }
        if self.present_deltas.len() >= 12 && self.last_delta_log.elapsed().as_millis() >= 1000 {
            self.last_delta_log = Instant::now();
            let values: Vec<String> = self
                .present_deltas
                .iter()
                .map(|delta| format!("{:.1}", *delta as f64 / 1_000_000.0))
                .collect();
            let gd_per_capture = if self.accepted_captures > 0 {
                self.gd_runs as f64 / self.accepted_captures as f64
            } else {
                0.0
            };
            let gen_per_capture = if self.accepted_captures > 0 {
                self.gen_ticks as f64 / self.accepted_captures as f64
            } else {
                0.0
            };
            let budget_ratio = if self.accepted_captures > 0 {
                (self.gen_ticks as f64 / self.accepted_captures as f64).clamp(0.0, 3.0) as f32
            } else {
                0.0
            };
            let budget_frames = 1.0 + budget_ratio;
            let budget_ms = (self.flow_ms
                + self.gd_ms
                + self.gen_ms * budget_ratio
                + self.sharpen_ms * budget_frames)
                / budget_frames;
            log_warn(&format!(
                "presentDeltaMs=[{}] count={} set={} flowMs={:.2} gdMs={:.2} genPassMs={:.2} genMs={:.2} sharpenMs={:.2} totalGpuMs={:.2} latFirstMs={:.2} latMidMs={:.2} latRealMs={:.2} genCount={} captures={} gdRuns={} genTicks={} gdPerCapture={:.2} genPerCapture={:.2}",
                values.join(","),
                self.present_times.len(),
                self.lsfg
                    .as_ref()
                    .map(|runner| runner.precision_label())
                    .unwrap_or("off"),
                self.flow_ms,
                self.gd_ms,
                self.gen_ms,
                self.gen_ms,
                self.sharpen_ms,
                budget_ms,
                self.lat_first_ms,
                self.lat_mid_ms,
                self.lat_real_ms,
                self.lsfg_generated_count,
                self.accepted_captures,
                self.gd_runs,
                self.gen_ticks,
                gd_per_capture,
                gen_per_capture
            ));
        }
        let latest = match self.present_times.back() {
            Some(value) => *value,
            None => return,
        };
        while let Some(front) = self.present_times.front() {
            if latest.saturating_sub(*front) > 1_000_000_000 {
                self.present_times.pop_front();
            } else {
                break;
            }
        }
        if self.present_times.len() >= 2 {
            let first = *self.present_times.front().unwrap_or(&0);
            let last = *self.present_times.back().unwrap_or(&0);
            let span = last.saturating_sub(first);
            if span > 300_000_000 {
                let count = (self.present_times.len() - 1) as f32;
                let fps = count * 1_000_000_000.0 / span as f32;
                let cap = if self.refresh_duration_ns > 0 {
                    1_000_000_000.0 / self.refresh_duration_ns as f32
                } else {
                    fps
                };
                self.measured_out_fps = fps.min(cap);
            }
        }
    }

    pub fn measured_out_fps(&self) -> f32 {
        match self.last_timing_sample {
            Some(stamp) if stamp.elapsed().as_millis() <= 1500 => self.measured_out_fps,
            _ => 0.0,
        }
    }

    fn window_fps(&self, floor_ns: u64) -> f32 {
        let latest = match self.present_history.back() {
            Some(value) => *value,
            None => return 0.0,
        };
        let mut first: Option<u64> = None;
        let mut count: u64 = 0;
        for stamp in self.present_history.iter().rev() {
            if *stamp < floor_ns {
                break;
            }
            first = Some(*stamp);
            count += 1;
        }
        if count < 2 {
            return 0.0;
        }
        let start = match first {
            Some(value) => value,
            None => return 0.0,
        };
        let span = latest.saturating_sub(start);
        if span < 50_000_000 {
            return 0.0;
        }
        ((count - 1) as f64 * 1_000_000_000.0 / span as f64) as f32
    }

    pub fn frame_stats(&self) -> (f32, f32, f32) {
        let latest = match self.present_history.back() {
            Some(value) => *value,
            None => return (0.0, 0.0, 0.0),
        };
        let current = self.window_fps(latest.saturating_sub(500_000_000));
        let average = self
            .window_fps(latest.saturating_sub(30_000_000_000))
            .max(current);
        let floor_ns = latest.saturating_sub(10_000_000_000);
        let mut intervals: Vec<u64> = Vec::with_capacity(2048);
        let mut previous: Option<u64> = None;
        for stamp in self.present_history.iter() {
            if let Some(prev) = previous {
                if *stamp > prev && *stamp >= floor_ns {
                    let delta = *stamp - prev;
                    if delta < 500_000_000 {
                        intervals.push(delta);
                    }
                }
            }
            previous = Some(*stamp);
        }
        let low1 = if intervals.len() >= 5 {
            intervals.sort_unstable();
            let index = (((intervals.len() - 1) as f64) * 0.99).round() as usize;
            let worst = intervals[index.min(intervals.len() - 1)];
            if worst > 0 {
                (1_000_000_000.0 / worst as f64) as f32
            } else {
                0.0
            }
        } else {
            0.0
        };
        (current, average, low1)
    }

    pub fn frame_intervals(&self, max_samples: u32) -> Vec<f32> {
        let max = max_samples.max(1) as usize;
        let mut intervals: Vec<f32> = Vec::with_capacity(max);
        let mut previous: Option<u64> = None;
        for stamp in self.present_history.iter() {
            if let Some(prev) = previous {
                if *stamp > prev {
                    let delta = (*stamp - prev).min(500_000_000);
                    intervals.push(delta as f32 / 1_000_000.0);
                }
            }
            previous = Some(*stamp);
        }
        if intervals.len() > max {
            intervals.split_off(intervals.len() - max)
        } else {
            intervals
        }
    }

    pub fn dimensions(&self) -> (u32, u32, u32, u32) {
        let (output_width, output_height) = logical_extent(self.extent, self.pre_transform);
        (
            self.last_input_width,
            self.last_input_height,
            output_width,
            output_height,
        )
    }

    pub fn surface_state(&self) -> (u32, u32, u32) {
        (
            self.pre_transform.as_raw(),
            self.extent.width,
            self.extent.height,
        )
    }

    pub fn luma_valid(&self) -> bool {
        self.valid_frame_count >= 2 && self.non_zero_luma
    }

    pub fn frame_signature(&self) -> f32 {
        self.frame_signature
    }

    fn find_memory_type(&self, bits: u32) -> Option<u32> {
        for index in 0..self.memory_properties.memory_type_count {
            let flag = 1u32 << index;
            if bits & flag != 0
                && self.memory_properties.memory_types[index as usize]
                    .property_flags
                    .contains(vk::MemoryPropertyFlags::DEVICE_LOCAL)
            {
                return Some(index);
            }
        }
        None
    }

    pub fn resize(
        &mut self,
        new_window: *mut c_void,
        width: u32,
        height: u32,
    ) -> Result<(), ()> {
        if new_window.is_null() {
            return Err(());
        }
        unsafe {
            if new_window != self.window {
                release_window(new_window);
                return Err(());
            }
            release_window(new_window);
            let target_width = width.max(1);
            let target_height = height.max(1);
            if self.extent.width == target_width
                && self.extent.height == target_height
                && self.surface_width == target_width
                && self.surface_height == target_height
            {
                return Ok(());
            }
            self.resize_swapchain_and_targets(target_width, target_height)
        }
    }

    unsafe fn destroy_swapchain_resources(&mut self) {
        for semaphore in self.render_finished_semaphores.drain(..) {
            self.device.destroy_semaphore(semaphore, None);
        }
        for framebuffer in self.framebuffers.drain(..) {
            self.device.destroy_framebuffer(framebuffer, None);
        }
        for view in self.image_views.drain(..) {
            self.device.destroy_image_view(view, None);
        }
        if self.swapchain != vk::SwapchainKHR::null() {
            self.swapchain_loader.destroy_swapchain(self.swapchain, None);
            self.swapchain = vk::SwapchainKHR::null();
        }
        self.swapchain_images.clear();
    }

    pub fn pause_surface(&mut self) -> bool {
        unsafe {
            self.device.device_wait_idle().ok();
            self.release_all_uploads();
            self.destroy_swapchain_resources();
            self.recreate_acquire_semaphores();
            if !self.window.is_null() {
                release_window(self.window);
                self.window = std::ptr::null_mut();
            }
            if self.surface != vk::SurfaceKHR::null() {
                self.surface_loader.destroy_surface(self.surface, None);
                self.surface = vk::SurfaceKHR::null();
            }
            self.frame_curr = None;
            self.frame_prev = None;
            self.readback_slot = None;
            self.luma_initialized = false;
            self.valid_frame_count = 0;
            self.non_zero_luma = false;
            self.frame_signature = 0.0;
            self.present_meta.clear();
            self.present_times.clear();
            self.present_history.clear();
            self.present_deltas.clear();
            self.latest_actual_present_ns = 0;
            self.measured_out_fps = 0.0;
            self.last_timing_sample = None;
            self.history_prev = 0;
            self.history_curr = 1;
            self.history_next = 2;
            self.frame_seq = 0;
            for cycle in self.draw_cycle.iter_mut() {
                *cycle = 0;
            }
            self.lsfg_frames = 0;
            self.lsfg_analysis_frame = 0;
            self.lsfg_generated_count = 0;
            self.lsfg_cycle_active_prev = false;
            self.lsfg_warmup = 0;
            self.generation_ready = false;
            for flag in self.compute_pending.iter_mut() {
                *flag = false;
            }
            for flag in self.render_pending.iter_mut() {
                *flag = false;
            }
            for seq in self.draw_seq.iter_mut() {
                *seq = 0;
            }
            self.draw_seq_counter = 0;
            self.timing_seq_read = 0;
            for seq in self.compute_seq.iter_mut() {
                *seq = 0;
            }
            self.compute_seq_counter = 0;
            self.compute_seq_read = 0;
            self.compute_index = 0;
            self.draw_index = 0;
            true
        }
    }

    pub fn resume_surface(
        &mut self,
        window: *mut c_void,
        width: u32,
        height: u32,
    ) -> Result<(), ()> {
        if window.is_null() {
            return Err(());
        }
        if self.surface != vk::SurfaceKHR::null() || self.swapchain != vk::SwapchainKHR::null() {
            self.pause_surface();
        }
        if !self.window.is_null() {
            if self.window != window {
                unsafe { release_window(self.window) };
            }
            self.window = std::ptr::null_mut();
        }
        let started = Instant::now();
        unsafe {
            let android_surface =
                ash::khr::android_surface::Instance::new(&self.entry, &self.instance);
            let surface_info = vk::AndroidSurfaceCreateInfoKHR::default().window(window);
            let surface = match android_surface.create_android_surface(&surface_info, None) {
                Ok(surface) => surface,
                Err(error) => {
                    log_warn(&format!("surface resume failed: create surface {error:?}"));
                    release_window(window);
                    return Err(());
                }
            };
            let caps = match self
                .surface_loader
                .get_physical_device_surface_capabilities(self.physical_device, surface)
            {
                Ok(caps) => caps,
                Err(_) => {
                    self.surface_loader.destroy_surface(surface, None);
                    release_window(window);
                    return Err(());
                }
            };
            let formats = match self
                .surface_loader
                .get_physical_device_surface_formats(self.physical_device, surface)
            {
                Ok(formats) => formats,
                Err(_) => {
                    self.surface_loader.destroy_surface(surface, None);
                    release_window(window);
                    return Err(());
                }
            };
            let format = choose_format(&formats);
            if format.format != self.swapchain_format
                || format.color_space != self.swapchain_color_space
            {
                log_warn("surface resume failed: format changed");
                self.surface_loader.destroy_surface(surface, None);
                release_window(window);
                return Err(());
            }
            let pre_transform = choose_pre_transform(&caps);
            let extent = choose_extent(&caps, width.max(1), height.max(1), pre_transform);
            if extent.width == 0 || extent.height == 0 {
                self.surface_loader.destroy_surface(surface, None);
                release_window(window);
                return Err(());
            }
            let image_count = choose_image_count(&caps);
            let composite_alpha = choose_composite_alpha(&caps);
            let info = vk::SwapchainCreateInfoKHR::default()
                .surface(surface)
                .min_image_count(image_count)
                .image_format(self.swapchain_format)
                .image_color_space(self.swapchain_color_space)
                .image_extent(extent)
                .image_array_layers(1)
                .image_usage(
                    vk::ImageUsageFlags::COLOR_ATTACHMENT | vk::ImageUsageFlags::TRANSFER_SRC,
                )
                .image_sharing_mode(vk::SharingMode::EXCLUSIVE)
                .pre_transform(pre_transform)
                .composite_alpha(composite_alpha)
                .present_mode(self.present_mode)
                .clipped(true);
            let swapchain = match self.swapchain_loader.create_swapchain(&info, None) {
                Ok(swapchain) => swapchain,
                Err(error) => {
                    log_warn(&format!("surface resume failed: create swapchain {error:?}"));
                    self.surface_loader.destroy_surface(surface, None);
                    release_window(window);
                    return Err(());
                }
            };
            let images = match self.swapchain_loader.get_swapchain_images(swapchain) {
                Ok(images) => images,
                Err(_) => {
                    self.swapchain_loader.destroy_swapchain(swapchain, None);
                    self.surface_loader.destroy_surface(surface, None);
                    release_window(window);
                    return Err(());
                }
            };
            let range = vk::ImageSubresourceRange::default()
                .aspect_mask(vk::ImageAspectFlags::COLOR)
                .base_mip_level(0)
                .level_count(1)
                .base_array_layer(0)
                .layer_count(1);
            let mut views = Vec::with_capacity(images.len());
            let mut framebuffers = Vec::with_capacity(images.len());
            let mut failed = false;
            for image in &images {
                let view_info = vk::ImageViewCreateInfo::default()
                    .image(*image)
                    .view_type(vk::ImageViewType::TYPE_2D)
                    .format(self.swapchain_format)
                    .subresource_range(range);
                match self.device.create_image_view(&view_info, None) {
                    Ok(view) => views.push(view),
                    Err(_) => {
                        failed = true;
                        break;
                    }
                }
            }
            if !failed {
                for view in &views {
                    let attachments = [*view];
                    let framebuffer_info = vk::FramebufferCreateInfo::default()
                        .render_pass(self.render_pass)
                        .attachments(&attachments)
                        .width(extent.width)
                        .height(extent.height)
                        .layers(1);
                    match self.device.create_framebuffer(&framebuffer_info, None) {
                        Ok(framebuffer) => framebuffers.push(framebuffer),
                        Err(_) => {
                            failed = true;
                            break;
                        }
                    }
                }
            }
            if failed {
                for framebuffer in framebuffers {
                    self.device.destroy_framebuffer(framebuffer, None);
                }
                for view in views {
                    self.device.destroy_image_view(view, None);
                }
                self.swapchain_loader.destroy_swapchain(swapchain, None);
                self.surface_loader.destroy_surface(surface, None);
                release_window(window);
                return Err(());
            }
            let render_finished_semaphores = match create_semaphores(&self.device, images.len()) {
                Ok(semaphores) => semaphores,
                Err(()) => {
                    for framebuffer in framebuffers {
                        self.device.destroy_framebuffer(framebuffer, None);
                    }
                    for view in views {
                        self.device.destroy_image_view(view, None);
                    }
                    self.swapchain_loader.destroy_swapchain(swapchain, None);
                    self.surface_loader.destroy_surface(surface, None);
                    release_window(window);
                    return Err(());
                }
            };
            self.surface = surface;
            self.window = window;
            self.swapchain = swapchain;
            self.extent = extent;
            self.pre_transform = pre_transform;
            self.surface_current_transform = caps.current_transform;
            self.suboptimal_count = 0;
            store_swapchain_diag(format!(
                "swapchain=extent={}x{} fmt={} cs={} preTransform={} currentTransform={} suboptimal=0",
                extent.width,
                extent.height,
                self.swapchain_format.as_raw(),
                self.swapchain_color_space.as_raw(),
                pre_transform.as_raw(),
                caps.current_transform.as_raw()
            ));
            self.surface_width = width.max(1);
            self.surface_height = height.max(1);
            self.swapchain_images = images;
            self.image_views = views;
            self.framebuffers = framebuffers;
            self.render_finished_semaphores = render_finished_semaphores;
            if let Some(timing) = self.display_timing.as_ref() {
                self.refresh_duration_ns = timing
                    .get_refresh_cycle_duration(self.swapchain)
                    .map(|duration| duration.refresh_duration)
                    .unwrap_or(self.refresh_duration_ns);
            }
            self.present_meta.clear();
            self.present_times.clear();
            self.present_history.clear();
            self.present_deltas.clear();
            self.latest_actual_present_ns = 0;
            self.measured_out_fps = 0.0;
            self.last_timing_sample = None;
            self.last_present = Instant::now();
            self.last_delta_log = Instant::now();
            log_warn(&format!(
                "surface resume {}x{} extent={}x{} ms={:.2} cacheLoaded={} lsfgReady={}",
                width,
                height,
                extent.width,
                extent.height,
                started.elapsed().as_secs_f32() * 1000.0,
                self.lsfg
                    .as_ref()
                    .map(|runner| runner.cache_loaded())
                    .unwrap_or(false),
                self.lsfg.is_some()
            ));
            Ok(())
        }
    }

    unsafe fn recreate_history(&mut self, width: u32, height: u32) -> Result<(), ()> {
        for framebuffer in self.history_framebuffers.drain(..) {
            self.device.destroy_framebuffer(framebuffer, None);
        }
        for target in self.history.drain(..) {
            self.device.destroy_sampler(target.sampler, None);
            self.device.destroy_image_view(target.view, None);
            self.device.free_memory(target.memory, None);
            self.device.destroy_image(target.image, None);
        }
        let bundle = create_history(
            &self.device,
            &self.memory_properties,
            width.max(1),
            height.max(1),
            self.history_format,
            self.copy_render_pass,
        )?;
        self.history = bundle.0;
        self.history_framebuffers = bundle.1;
        initialize_history(
            &self.device,
            self.queue,
            self.compute_command_buffers[0],
            &self.history,
        );
        self.history_prev = 0;
        self.history_curr = 1;
        self.history_next = 2;
        self.frame_seq = 0;
        for cycle in self.draw_cycle.iter_mut() {
            *cycle = 0;
        }
        Ok(())
    }

    unsafe fn resize_swapchain_and_targets(
        &mut self,
        width: u32,
        height: u32,
    ) -> Result<(), ()> {
        self.device.device_wait_idle().ok();
        self.release_all_uploads();
        self.destroy_frames();
        if let Some(runner) = self.lsfg.as_mut() {
            runner.destroy_graphs(&self.device);
        }
        self.lsfg_generated_count = 0;
        self.lsfg_frames = 0;
        self.lsfg_cycle_active_prev = false;
        self.lsfg_warmup = 0;
        for semaphore in self.render_finished_semaphores.drain(..) {
            self.device.destroy_semaphore(semaphore, None);
        }
        self.recreate_acquire_semaphores();
        for framebuffer in self.framebuffers.drain(..) {
            self.device.destroy_framebuffer(framebuffer, None);
        }
        for view in self.image_views.drain(..) {
            self.device.destroy_image_view(view, None);
        }
        let caps = self
            .surface_loader
            .get_physical_device_surface_capabilities(self.physical_device, self.surface)
            .map_err(|_| ())?;
        let pre_transform = choose_pre_transform(&caps);
        let extent = choose_extent(&caps, width, height, pre_transform);
        if extent.width == 0 || extent.height == 0 {
            return Err(());
        }
        let image_count = choose_image_count(&caps);
        let composite_alpha = choose_composite_alpha(&caps);
        let info = vk::SwapchainCreateInfoKHR::default()
            .surface(self.surface)
            .min_image_count(image_count)
            .image_format(self.swapchain_format)
            .image_color_space(self.swapchain_color_space)
            .image_extent(extent)
            .image_array_layers(1)
            .image_usage(
                vk::ImageUsageFlags::COLOR_ATTACHMENT | vk::ImageUsageFlags::TRANSFER_SRC,
            )
            .image_sharing_mode(vk::SharingMode::EXCLUSIVE)
            .pre_transform(pre_transform)
            .composite_alpha(composite_alpha)
            .present_mode(self.present_mode)
            .clipped(true)
            .old_swapchain(self.swapchain);
        let swapchain = self
            .swapchain_loader
            .create_swapchain(&info, None)
            .map_err(|_| ())?;
        self.swapchain_loader
            .destroy_swapchain(self.swapchain, None);
        self.swapchain = swapchain;
        self.extent = extent;
        self.surface_width = width.max(1);
        self.surface_height = height.max(1);
        self.pre_transform = pre_transform;
        self.surface_current_transform = caps.current_transform;
        self.suboptimal_count = 0;
        store_swapchain_diag(format!(
            "swapchain=extent={}x{} fmt={} cs={} preTransform={} currentTransform={} suboptimal=0",
            extent.width,
            extent.height,
            self.swapchain_format.as_raw(),
            self.swapchain_color_space.as_raw(),
            pre_transform.as_raw(),
            caps.current_transform.as_raw()
        ));
        let images = self
            .swapchain_loader
            .get_swapchain_images(self.swapchain)
            .map_err(|_| ())?;
        self.render_finished_semaphores = create_semaphores(&self.device, images.len())?;
        self.swapchain_images = images;
        let range = vk::ImageSubresourceRange::default()
            .aspect_mask(vk::ImageAspectFlags::COLOR)
            .base_mip_level(0)
            .level_count(1)
            .base_array_layer(0)
            .layer_count(1);
        for image in &self.swapchain_images {
            let view_info = vk::ImageViewCreateInfo::default()
                .image(*image)
                .view_type(vk::ImageViewType::TYPE_2D)
                .format(self.swapchain_format)
                .subresource_range(range);
            self.image_views
                .push(self.device.create_image_view(&view_info, None).map_err(|_| ())?);
        }
        for view in &self.image_views {
            let attachments = [*view];
            let framebuffer_info = vk::FramebufferCreateInfo::default()
                .render_pass(self.render_pass)
                .attachments(&attachments)
                .width(self.extent.width)
                .height(self.extent.height)
                .layers(1);
            self.framebuffers
                .push(self.device.create_framebuffer(&framebuffer_info, None).map_err(|_| ())?);
        }
        if let Some(timing) = self.display_timing.as_ref() {
            self.refresh_duration_ns = timing
                .get_refresh_cycle_duration(self.swapchain)
                .map(|duration| duration.refresh_duration)
                .unwrap_or(0);
        }
        self.recreate_history(width.max(1), height.max(1))?;
        self.update_history_descriptors();
        self.luma_initialized = false;
        self.readback_tick = 0;
        self.readback_slot = None;
        for flag in self.compute_pending.iter_mut() {
            *flag = false;
        }
        for flag in self.render_pending.iter_mut() {
            *flag = false;
        }
        self.valid_frame_count = 0;
        self.non_zero_luma = false;
        self.frame_signature = 0.0;
        self.flow_ms = 0.0;
        self.gen_ms = 0.0;
        self.sharpen_ms = 0.0;
        self.last_input_width = 0;
        self.last_input_height = 0;
        self.lat_first_ms = 0.0;
        self.lat_mid_ms = 0.0;
        self.lat_real_ms = 0.0;
        self.gd_ms = 0.0;
        self.present_meta.clear();
        self.present_times.clear();
        self.present_history.clear();
        self.present_deltas.clear();
        self.latest_actual_present_ns = 0;
        self.measured_out_fps = 0.0;
        self.last_timing_sample = None;
        Ok(())
    }

    fn recreate_swapchain(&mut self) -> Result<(), ()> {
        let width = if self.surface_width > 0 {
            self.surface_width
        } else {
            self.extent.width
        };
        let height = if self.surface_height > 0 {
            self.surface_height
        } else {
            self.extent.height
        };
        unsafe { self.resize_swapchain_and_targets(width.max(1), height.max(1)) }
    }
}

unsafe fn create_shader_module(device: &Device, spirv: &[u32]) -> Result<vk::ShaderModule, ()> {
    device
        .create_shader_module(
            &vk::ShaderModuleCreateInfo::default().code(spirv),
            None,
        )
        .map_err(|_| ())
}

unsafe fn create_ycbcr_copy_pipeline(
    device: &Device,
    copy_render_pass: vk::RenderPass,
    sampler: vk::Sampler,
    view: vk::ImageView,
) -> Result<YcbcrCopyPipeline, ()> {
    let immutable = [sampler];
    let bindings = [vk::DescriptorSetLayoutBinding::default()
        .binding(0)
        .descriptor_type(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
        .descriptor_count(1)
        .stage_flags(vk::ShaderStageFlags::FRAGMENT)
        .immutable_samplers(&immutable)];
    let set_layout = device
        .create_descriptor_set_layout(
            &vk::DescriptorSetLayoutCreateInfo::default().bindings(&bindings),
            None,
        )
        .map_err(|_| ())?;
    let push_ranges = [vk::PushConstantRange::default()
        .stage_flags(vk::ShaderStageFlags::FRAGMENT)
        .offset(0)
        .size(std::mem::size_of::<PushConstants>() as u32)];
    let pipeline_layout = match device.create_pipeline_layout(
        &vk::PipelineLayoutCreateInfo::default()
            .set_layouts(&[set_layout])
            .push_constant_ranges(&push_ranges),
        None,
    ) {
        Ok(layout) => layout,
        Err(_) => {
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    let vertex_spirv = match ash::util::read_spv(&mut Cursor::new(VERTEX_SHADER)) {
        Ok(words) => words,
        Err(_) => {
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    let copy_spirv = match ash::util::read_spv(&mut Cursor::new(COPY_SHADER)) {
        Ok(words) => words,
        Err(_) => {
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    let vertex_module = match create_shader_module(device, &vertex_spirv) {
        Ok(module) => module,
        Err(()) => {
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    let frag_module = match create_shader_module(device, &copy_spirv) {
        Ok(module) => module,
        Err(()) => {
            device.destroy_shader_module(vertex_module, None);
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    let vertex_input = vk::PipelineVertexInputStateCreateInfo::default();
    let input_assembly = vk::PipelineInputAssemblyStateCreateInfo::default()
        .topology(vk::PrimitiveTopology::TRIANGLE_LIST)
        .primitive_restart_enable(false);
    let viewport_state = vk::PipelineViewportStateCreateInfo::default()
        .viewport_count(1)
        .scissor_count(1);
    let rasterization = vk::PipelineRasterizationStateCreateInfo::default()
        .depth_clamp_enable(false)
        .rasterizer_discard_enable(false)
        .polygon_mode(vk::PolygonMode::FILL)
        .cull_mode(vk::CullModeFlags::NONE)
        .front_face(vk::FrontFace::COUNTER_CLOCKWISE)
        .depth_bias_enable(false)
        .line_width(1.0);
    let multisample = vk::PipelineMultisampleStateCreateInfo::default()
        .rasterization_samples(vk::SampleCountFlags::TYPE_1);
    let blend_attachment = vk::PipelineColorBlendAttachmentState::default()
        .blend_enable(false)
        .color_write_mask(vk::ColorComponentFlags::RGBA);
    let blend_attachments = [blend_attachment];
    let color_blend =
        vk::PipelineColorBlendStateCreateInfo::default().attachments(&blend_attachments);
    let dynamic_states = [vk::DynamicState::VIEWPORT, vk::DynamicState::SCISSOR];
    let dynamic_state =
        vk::PipelineDynamicStateCreateInfo::default().dynamic_states(&dynamic_states);
    let stages = [
        vk::PipelineShaderStageCreateInfo::default()
            .stage(vk::ShaderStageFlags::VERTEX)
            .module(vertex_module)
            .name(c"main"),
        vk::PipelineShaderStageCreateInfo::default()
            .stage(vk::ShaderStageFlags::FRAGMENT)
            .module(frag_module)
            .name(c"main"),
    ];
    let info = vk::GraphicsPipelineCreateInfo::default()
        .stages(&stages)
        .vertex_input_state(&vertex_input)
        .input_assembly_state(&input_assembly)
        .viewport_state(&viewport_state)
        .rasterization_state(&rasterization)
        .multisample_state(&multisample)
        .color_blend_state(&color_blend)
        .dynamic_state(&dynamic_state)
        .layout(pipeline_layout)
        .render_pass(copy_render_pass)
        .subpass(0);
    let pipeline = match device.create_graphics_pipelines(vk::PipelineCache::null(), &[info], None) {
        Ok(pipelines) if !pipelines.is_empty() => pipelines[0],
        _ => {
            device.destroy_shader_module(frag_module, None);
            device.destroy_shader_module(vertex_module, None);
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    device.destroy_shader_module(frag_module, None);
    device.destroy_shader_module(vertex_module, None);
    let pool_sizes = [vk::DescriptorPoolSize::default()
        .ty(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
        .descriptor_count(1)];
    let descriptor_pool = match device.create_descriptor_pool(
        &vk::DescriptorPoolCreateInfo::default()
            .max_sets(1)
            .pool_sizes(&pool_sizes),
        None,
    ) {
        Ok(pool) => pool,
        Err(_) => {
            device.destroy_pipeline(pipeline, None);
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    let descriptor_set = match device.allocate_descriptor_sets(
        &vk::DescriptorSetAllocateInfo::default()
            .descriptor_pool(descriptor_pool)
            .set_layouts(&[set_layout]),
    ) {
        Ok(sets) if !sets.is_empty() => sets[0],
        _ => {
            device.destroy_descriptor_pool(descriptor_pool, None);
            device.destroy_pipeline(pipeline, None);
            device.destroy_pipeline_layout(pipeline_layout, None);
            device.destroy_descriptor_set_layout(set_layout, None);
            return Err(());
        }
    };
    let image_info = vk::DescriptorImageInfo::default()
        .image_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
        .image_view(view);
    let write = vk::WriteDescriptorSet::default()
        .dst_set(descriptor_set)
        .dst_binding(0)
        .descriptor_type(vk::DescriptorType::COMBINED_IMAGE_SAMPLER)
        .image_info(std::slice::from_ref(&image_info));
    device.update_descriptor_sets(&[write], &[]);
    Ok(YcbcrCopyPipeline {
        set_layout,
        pipeline_layout,
        pipeline,
        descriptor_pool,
        descriptor_set,
    })
}

fn should_recreate_on_suboptimal(current_extent: vk::Extent2D, surface_extent: vk::Extent2D) -> bool {
    surface_extent.width != u32::MAX
        && surface_extent.height != u32::MAX
        && surface_extent.width > 0
        && surface_extent.height > 0
        && (surface_extent.width != current_extent.width
            || surface_extent.height != current_extent.height)
}

fn should_recreate_on_suboptimal_transform(
    current_extent: vk::Extent2D,
    surface_extent: vk::Extent2D,
    current_pre: vk::SurfaceTransformFlagsKHR,
    desired_pre: vk::SurfaceTransformFlagsKHR,
) -> bool {
    should_recreate_on_suboptimal(current_extent, surface_extent) || current_pre != desired_pre
}

unsafe fn create_history(
    device: &Device,
    memory_properties: &vk::PhysicalDeviceMemoryProperties,
    width: u32,
    height: u32,
    format: vk::Format,
    copy_render_pass: vk::RenderPass,
) -> Result<(Vec<HistoryTarget>, Vec<vk::Framebuffer>), ()> {
    let extent = vk::Extent3D {
        width: width.max(1),
        height: height.max(1),
        depth: 1,
    };
    let range = vk::ImageSubresourceRange::default()
        .aspect_mask(vk::ImageAspectFlags::COLOR)
        .base_mip_level(0)
        .level_count(1)
        .base_array_layer(0)
        .layer_count(1);
    let mut history = Vec::with_capacity(HISTORY_SLOTS);
    let mut framebuffers = Vec::with_capacity(HISTORY_SLOTS);
    for _ in 0..HISTORY_SLOTS {
        let image_info = vk::ImageCreateInfo::default()
            .image_type(vk::ImageType::TYPE_2D)
            .format(format)
            .extent(extent)
            .mip_levels(1)
            .array_layers(1)
            .samples(vk::SampleCountFlags::TYPE_1)
            .tiling(vk::ImageTiling::OPTIMAL)
            .usage(
                vk::ImageUsageFlags::SAMPLED
                    | vk::ImageUsageFlags::COLOR_ATTACHMENT
                    | vk::ImageUsageFlags::TRANSFER_DST
                    | vk::ImageUsageFlags::TRANSFER_SRC,
            )
            .sharing_mode(vk::SharingMode::EXCLUSIVE)
            .initial_layout(vk::ImageLayout::UNDEFINED);
        let image = device.create_image(&image_info, None).map_err(|_| ())?;
        let requirements = device.get_image_memory_requirements(image);
        let memory_type = (0..memory_properties.memory_type_count)
            .find(|index| {
                let flag = 1u32 << index;
                memory_properties.memory_types[*index as usize]
                    .property_flags
                    .contains(vk::MemoryPropertyFlags::DEVICE_LOCAL)
                    && (requirements.memory_type_bits & flag) != 0
            })
            .ok_or(())?;
        let memory = device
            .allocate_memory(
                &vk::MemoryAllocateInfo::default()
                    .allocation_size(requirements.size)
                    .memory_type_index(memory_type),
                None,
            )
            .map_err(|_| ())?;
        device.bind_image_memory(image, memory, 0).map_err(|_| ())?;
        let view = device
            .create_image_view(
                &vk::ImageViewCreateInfo::default()
                    .image(image)
                    .view_type(vk::ImageViewType::TYPE_2D)
                    .format(format)
                    .subresource_range(range),
                None,
            )
            .map_err(|_| ())?;
        let sampler = device
            .create_sampler(
                &vk::SamplerCreateInfo::default()
                    .mag_filter(vk::Filter::LINEAR)
                    .min_filter(vk::Filter::LINEAR)
                    .mipmap_mode(vk::SamplerMipmapMode::NEAREST)
                    .address_mode_u(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                    .address_mode_v(vk::SamplerAddressMode::CLAMP_TO_EDGE)
                    .address_mode_w(vk::SamplerAddressMode::CLAMP_TO_EDGE),
                None,
            )
            .map_err(|_| ())?;
        let framebuffer = device
            .create_framebuffer(
                &vk::FramebufferCreateInfo::default()
                    .render_pass(copy_render_pass)
                    .attachments(&[view])
                    .width(extent.width)
                    .height(extent.height)
                    .layers(1),
                None,
            )
            .map_err(|_| ())?;
        history.push(HistoryTarget {
            image,
            memory,
            view,
            sampler,
        });
        framebuffers.push(framebuffer);
    }
    Ok((history, framebuffers))
}

unsafe fn initialize_history(
    device: &Device,
    queue: vk::Queue,
    command: vk::CommandBuffer,
    history: &[HistoryTarget],
) {
    if history.is_empty() {
        return;
    }
    if device
        .reset_command_buffer(command, vk::CommandBufferResetFlags::empty())
        .is_err()
    {
        return;
    }
    if device
        .begin_command_buffer(command, &vk::CommandBufferBeginInfo::default())
        .is_err()
    {
        return;
    }
    let range = vk::ImageSubresourceRange::default()
        .aspect_mask(vk::ImageAspectFlags::COLOR)
        .base_mip_level(0)
        .level_count(1)
        .base_array_layer(0)
        .layer_count(1);
    let to_dst: Vec<vk::ImageMemoryBarrier> = history
        .iter()
        .map(|target| {
            vk::ImageMemoryBarrier::default()
                .old_layout(vk::ImageLayout::UNDEFINED)
                .new_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL)
                .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .image(target.image)
                .subresource_range(range)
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
        &to_dst,
    );
    let clear = vk::ClearColorValue {
        float32: [0.0, 0.0, 0.0, 0.0],
    };
    for target in history {
        device.cmd_clear_color_image(
            command,
            target.image,
            vk::ImageLayout::TRANSFER_DST_OPTIMAL,
            &clear,
            &[range],
        );
    }
    let to_read: Vec<vk::ImageMemoryBarrier> = history
        .iter()
        .map(|target| {
            vk::ImageMemoryBarrier::default()
                .old_layout(vk::ImageLayout::TRANSFER_DST_OPTIMAL)
                .new_layout(vk::ImageLayout::SHADER_READ_ONLY_OPTIMAL)
                .src_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .dst_queue_family_index(vk::QUEUE_FAMILY_IGNORED)
                .image(target.image)
                .subresource_range(range)
                .src_access_mask(vk::AccessFlags::TRANSFER_WRITE)
                .dst_access_mask(vk::AccessFlags::SHADER_READ)
        })
        .collect();
    device.cmd_pipeline_barrier(
        command,
        vk::PipelineStageFlags::TRANSFER,
        vk::PipelineStageFlags::COMPUTE_SHADER | vk::PipelineStageFlags::FRAGMENT_SHADER,
        vk::DependencyFlags::empty(),
        &[],
        &[],
        &to_read,
    );
    if device.end_command_buffer(command).is_err() {
        return;
    }
    let command_buffers = [command];
    let submit = vk::SubmitInfo::default().command_buffers(&command_buffers);
    if device
        .queue_submit(queue, &[submit], vk::Fence::null())
        .is_ok()
    {
        let _ = device.queue_wait_idle(queue);
    }
}

fn fit_viewport(
    src_width: u32,
    src_height: u32,
    dst_width: u32,
    dst_height: u32,
) -> (i32, i32, i32, i32) {
    if src_width == 0 || src_height == 0 || dst_width == 0 || dst_height == 0 {
        return (0, 0, dst_width as i32, dst_height as i32);
    }
    let source_aspect = src_width as f32 / src_height as f32;
    let target_aspect = dst_width as f32 / dst_height as f32;
    if (source_aspect - target_aspect).abs() < 0.05 {
        return (0, 0, dst_width as i32, dst_height as i32);
    }
    let (width, height) = if source_aspect > target_aspect {
        (dst_width as f32, dst_width as f32 / source_aspect)
    } else {
        (dst_height as f32 * source_aspect, dst_height as f32)
    };
    let x = (dst_width as f32 - width) * 0.5;
    let y = (dst_height as f32 - height) * 0.5;
    (x as i32, y as i32, width as i32, height as i32)
}

fn choose_image_count(caps: &vk::SurfaceCapabilitiesKHR) -> u32 {
    let desired = (caps.min_image_count + 2).max(4);
    if caps.max_image_count == 0 {
        desired
    } else {
        desired.min(caps.max_image_count)
    }
}

unsafe fn create_semaphores(device: &Device, count: usize) -> Result<Vec<vk::Semaphore>, ()> {
    let mut semaphores = Vec::with_capacity(count);
    for _ in 0..count {
        match device.create_semaphore(&vk::SemaphoreCreateInfo::default(), None) {
            Ok(semaphore) => semaphores.push(semaphore),
            Err(_) => {
                for existing in semaphores {
                    device.destroy_semaphore(existing, None);
                }
                return Err(());
            }
        }
    }
    Ok(semaphores)
}

fn choose_composite_alpha(caps: &vk::SurfaceCapabilitiesKHR) -> vk::CompositeAlphaFlagsKHR {
    let supported = caps.supported_composite_alpha;
    if supported.contains(vk::CompositeAlphaFlagsKHR::OPAQUE) {
        vk::CompositeAlphaFlagsKHR::OPAQUE
    } else if supported.contains(vk::CompositeAlphaFlagsKHR::INHERIT) {
        vk::CompositeAlphaFlagsKHR::INHERIT
    } else if supported.contains(vk::CompositeAlphaFlagsKHR::POST_MULTIPLIED) {
        vk::CompositeAlphaFlagsKHR::POST_MULTIPLIED
    } else {
        vk::CompositeAlphaFlagsKHR::PRE_MULTIPLIED
    }
}

fn has_device_extension(instance: &Instance, physical: vk::PhysicalDevice, name: &[u8]) -> bool {
    let properties = match unsafe { instance.enumerate_device_extension_properties(physical) } {
        Ok(properties) => properties,
        Err(_) => return false,
    };
    let wanted = unsafe { CStr::from_bytes_with_nul_unchecked(name) };
    properties.iter().any(|property| {
        let value = unsafe { CStr::from_ptr(property.extension_name.as_ptr()) };
        value == wanted
    })
}

fn format_error(result: &Result<(), String>) -> Option<&str> {
    result.as_ref().err().map(String::as_str)
}

fn check_vk11_formats(instance: &Instance, physical: vk::PhysicalDevice) -> Result<(), String> {
    let required = vk::FormatFeatureFlags::STORAGE_IMAGE
        | vk::FormatFeatureFlags::SAMPLED_IMAGE_FILTER_LINEAR;
    let formats = [
        ("R8G8B8A8_UNORM", vk::Format::R8G8B8A8_UNORM),
        ("R16G16B16A16_SFLOAT", vk::Format::R16G16B16A16_SFLOAT),
    ];
    let mut missing = Vec::new();
    for (name, format) in formats {
        let properties = unsafe { instance.get_physical_device_format_properties(physical, format) };
        if !properties.optimal_tiling_features.contains(required) {
            missing.push(name);
        }
    }
    if missing.is_empty() {
        Ok(())
    } else {
        Err(format!("missing vk11 STORAGE_IMAGE+LINEAR for {}", missing.join(",")))
    }
}

fn check_lsfg_formats(instance: &Instance, physical: vk::PhysicalDevice) -> Result<(), String> {
    let required = vk::FormatFeatureFlags::STORAGE_IMAGE
        | vk::FormatFeatureFlags::SAMPLED_IMAGE_FILTER_LINEAR;
    let formats = [
        ("R8G8B8A8_UNORM", vk::Format::R8G8B8A8_UNORM),
        ("R8_UNORM", vk::Format::R8_UNORM),
        ("R16G16B16A16_SFLOAT", vk::Format::R16G16B16A16_SFLOAT),
    ];
    let mut missing = Vec::new();
    for (name, format) in formats {
        let properties = unsafe { instance.get_physical_device_format_properties(physical, format) };
        if !properties.optimal_tiling_features.contains(required) {
            missing.push(name);
        }
    }
    if missing.is_empty() {
        Ok(())
    } else {
        Err(format!("missing STORAGE_IMAGE+LINEAR for {}", missing.join(",")))
    }
}

pub fn recommended_flow_scale(vendor_id: u32, device_name: &str, long_edge: u32) -> (&'static str, f32) {
    let lower = device_name.to_lowercase();
    let model = extract_model_number(&lower, "adreno");
    let adreno_flagship = lower.contains("adreno")
        && model.is_some_and(|value| value == 750 || value >= 830);
    let adreno_upper = lower.contains("adreno")
        && model.is_some_and(|value| (725..=740).contains(&value) || (820..=829).contains(&value));
    let immortalis_flagship = lower.contains("immortalis-g720")
        || lower.contains("immortalis-g725")
        || lower.contains("immortalis-g820")
        || lower.contains("immortalis-g925");
    let mali_cores = extract_model_number(&lower, "mc");
    let mali_high_core = mali_cores.map_or(true, |cores| cores >= 4);
    let mali_upper = ((lower.contains("mali-g610")
        || lower.contains("mali-g615")
        || lower.contains("mali-g620")
        || lower.contains("mali-g625"))
        && mali_high_core)
        || lower.contains("mali-g715")
        || lower.contains("mali-g720")
        || lower.contains("mali-g725");
    let xclipse_model = extract_model_number(&lower, "xclipse");
    let xclipse_flagship = xclipse_model.is_some_and(|value| value >= 940);
    let xclipse_upper = xclipse_model.is_some_and(|value| (530..=920).contains(&value));
    if adreno_flagship || immortalis_flagship || xclipse_flagship {
        let scale = if long_edge > 2560 {
            0.35
        } else if long_edge > 1200 {
            0.50
        } else {
            0.65
        };
        ("flagship", scale)
    } else if adreno_upper || mali_upper || xclipse_upper {
        let scale = if long_edge > 2560 { 0.35 } else { 0.50 };
        ("upper-mid", scale)
    } else if lower.contains("adreno") && model.is_some_and(|value| value <= 618) {
        let _ = vendor_id;
        ("mid", 0.25)
    } else {
        let _ = vendor_id;
        ("mid", 0.35)
    }
}

fn extract_model_number(input: &str, marker: &str) -> Option<u32> {
    let position = input.find(marker)?;
    let tail = &input[position + marker.len()..];
    let digits: String = tail
        .chars()
        .skip_while(|character| !character.is_ascii_digit())
        .take_while(|character| character.is_ascii_digit())
        .collect();
    digits.parse::<u32>().ok()
}

fn format_gpu_info(
    vendor_id: u32,
    name: &str,
    scale: f32,
    tier: &str,
    api_version: u32,
    frame_gen_supported: bool,
    engine_mode: &str,
) -> String {
    let api_major = (api_version >> 22) & 0x7f;
    let api_minor = (api_version >> 12) & 0x3ff;
    let supported = if frame_gen_supported { 1 } else { 0 };
    format!("{vendor_id}|{name}|{scale:.2}|{tier}|{api_major}.{api_minor}|{supported}|{engine_mode}")
}

pub fn gpu_info(width: u32, height: u32) -> String {
    unsafe {
        let entry = match Entry::load() {
            Ok(entry) => entry,
            Err(_) => return "0|unknown|0.35|mid|0.0|0|none".to_string(),
        };
        let create_instance = |api: u32| {
            let app_info = vk::ApplicationInfo::default()
                .application_name(c"GameZ")
                .application_version(vk::make_api_version(0, 1, 0, 0))
                .api_version(api);
            entry.create_instance(
                &vk::InstanceCreateInfo::default().application_info(&app_info),
                None,
            )
        };
        let (instance, instance_is_13) = match create_instance(vk::make_api_version(0, 1, 3, 0)) {
            Ok(instance) => (instance, true),
            Err(_) => match create_instance(vk::make_api_version(0, 1, 1, 0)) {
                Ok(instance) => (instance, false),
                Err(_) => return "0|unknown|0.35|mid|0.0|0|none".to_string(),
            },
        };
        let devices = match instance.enumerate_physical_devices() {
            Ok(devices) => devices,
            Err(_) => {
                instance.destroy_instance(None);
                return "0|unknown|0.35|mid|0.0|0|none".to_string();
            }
        };
        let mut chosen: Option<(vk::PhysicalDevice, vk::PhysicalDeviceProperties)> = None;
        for device in &devices {
            let properties = instance.get_physical_device_properties(*device);
            let preferred = properties.device_type == vk::PhysicalDeviceType::DISCRETE_GPU
                || properties.device_type == vk::PhysicalDeviceType::INTEGRATED_GPU;
            if chosen.is_none() || preferred {
                chosen = Some((*device, properties));
                if properties.device_type == vk::PhysicalDeviceType::DISCRETE_GPU {
                    break;
                }
            }
        }
        let Some((physical, properties)) = chosen else {
            instance.destroy_instance(None);
            return "0|unknown|0.35|mid|0.0|0|none".to_string();
        };
        let mut query12 = vk::PhysicalDeviceVulkan12Features::default();
        let mut query_features = vk::PhysicalDeviceFeatures2::default().push_next(&mut query12);
        instance.get_physical_device_features2(physical, &mut query_features);
        let core_features = query_features.features;
        let formats_ok = check_lsfg_formats(&instance, physical).is_ok();
        let vk11_supported = properties.api_version >= vk::make_api_version(0, 1, 1, 0)
            && check_vk11_formats(&instance, physical).is_ok();
        let vk13_supported = instance_is_13
            && properties.api_version >= vk::make_api_version(0, 1, 3, 0)
            && query12.vulkan_memory_model == vk::TRUE
            && query12.buffer_device_address == vk::TRUE
            && core_features.shader_storage_image_write_without_format == vk::TRUE
            && formats_ok;
        let frame_gen_supported = vk13_supported || vk11_supported;
        let engine_mode = if vk13_supported {
            "vk13"
        } else if vk11_supported {
            "vk11"
        } else {
            "none"
        };
        instance.destroy_instance(None);
        let name = CStr::from_ptr(properties.device_name.as_ptr())
            .to_string_lossy()
            .replace('|', "/");
        let long_edge = width.max(height);
        let (tier, scale) = recommended_flow_scale(properties.vendor_id, &name, long_edge);
        format_gpu_info(
            properties.vendor_id,
            &name,
            scale,
            tier,
            properties.api_version,
            frame_gen_supported,
            engine_mode,
        )
    }
}

fn is_srgb_format(format: vk::Format) -> bool {
    matches!(format, vk::Format::R8G8B8A8_SRGB | vk::Format::B8G8R8A8_SRGB)
}

fn choose_format(formats: &[vk::SurfaceFormatKHR]) -> vk::SurfaceFormatKHR {
    if formats.len() == 1 && formats[0].format == vk::Format::UNDEFINED {
        return vk::SurfaceFormatKHR {
            format: vk::Format::R8G8B8A8_UNORM,
            color_space: vk::ColorSpaceKHR::SRGB_NONLINEAR,
        };
    }
    let unorm_preferred = [vk::Format::R8G8B8A8_UNORM, vk::Format::B8G8R8A8_UNORM];
    for format in unorm_preferred {
        if let Some(found) = formats.iter().find(|candidate| {
            candidate.format == format
                && candidate.color_space == vk::ColorSpaceKHR::SRGB_NONLINEAR
        }) {
            return *found;
        }
    }
    let srgb_preferred = [vk::Format::R8G8B8A8_SRGB, vk::Format::B8G8R8A8_SRGB];
    for format in srgb_preferred {
        if let Some(found) = formats.iter().find(|candidate| {
            candidate.format == format
                && candidate.color_space == vk::ColorSpaceKHR::SRGB_NONLINEAR
        }) {
            return *found;
        }
    }
    let any_preferred = [
        vk::Format::R8G8B8A8_UNORM,
        vk::Format::B8G8R8A8_UNORM,
        vk::Format::R8G8B8A8_SRGB,
        vk::Format::B8G8R8A8_SRGB,
    ];
    for format in any_preferred {
        if let Some(found) = formats
            .iter()
            .find(|candidate| candidate.format == format)
        {
            return *found;
        }
    }
    formats[0]
}

fn is_quarter_turn(transform: vk::SurfaceTransformFlagsKHR) -> bool {
    transform == vk::SurfaceTransformFlagsKHR::ROTATE_90
        || transform == vk::SurfaceTransformFlagsKHR::ROTATE_270
}

fn logical_extent(extent: vk::Extent2D, transform: vk::SurfaceTransformFlagsKHR) -> (u32, u32) {
    if is_quarter_turn(transform) {
        (extent.height, extent.width)
    } else {
        (extent.width, extent.height)
    }
}

fn transform_mode_code(transform: vk::SurfaceTransformFlagsKHR) -> f32 {
    if transform == vk::SurfaceTransformFlagsKHR::ROTATE_90 {
        1.0
    } else if transform == vk::SurfaceTransformFlagsKHR::ROTATE_180 {
        2.0
    } else if transform == vk::SurfaceTransformFlagsKHR::ROTATE_270 {
        3.0
    } else {
        0.0
    }
}

fn choose_pre_transform(caps: &vk::SurfaceCapabilitiesKHR) -> vk::SurfaceTransformFlagsKHR {
    let current = caps.current_transform;
    let supported_cardinal = current == vk::SurfaceTransformFlagsKHR::IDENTITY
        || current == vk::SurfaceTransformFlagsKHR::ROTATE_90
        || current == vk::SurfaceTransformFlagsKHR::ROTATE_180
        || current == vk::SurfaceTransformFlagsKHR::ROTATE_270;
    if supported_cardinal && caps.supported_transforms.contains(current) {
        current
    } else {
        vk::SurfaceTransformFlagsKHR::IDENTITY
    }
}

fn choose_present_mode(_modes: &[vk::PresentModeKHR]) -> vk::PresentModeKHR {
    vk::PresentModeKHR::FIFO
}

fn choose_extent(
    caps: &vk::SurfaceCapabilitiesKHR,
    width: u32,
    height: u32,
    pre_transform: vk::SurfaceTransformFlagsKHR,
) -> vk::Extent2D {
    let has_current = caps.current_extent.width != u32::MAX
        && caps.current_extent.height != u32::MAX
        && caps.current_extent.width > 0
        && caps.current_extent.height > 0;
    let min_width = caps.min_image_extent.width.max(1);
    let min_height = caps.min_image_extent.height.max(1);
    let max_width = caps.max_image_extent.width.max(min_width);
    let max_height = caps.max_image_extent.height.max(min_height);
    if is_quarter_turn(pre_transform) {
        let logical_is_landscape = width >= height;
        let (base_width, base_height) = if has_current {
            let current_is_landscape = caps.current_extent.width >= caps.current_extent.height;
            if current_is_landscape == logical_is_landscape {
                (caps.current_extent.height, caps.current_extent.width)
            } else {
                (caps.current_extent.width, caps.current_extent.height)
            }
        } else {
            (height.max(1), width.max(1))
        };
        return vk::Extent2D {
            width: base_width.clamp(min_width, max_width),
            height: base_height.clamp(min_height, max_height),
        };
    }
    let fallback = if has_current {
        caps.current_extent
    } else {
        vk::Extent2D {
            width: min_width,
            height: min_height,
        }
    };
    let requested_width = if width == 0 { fallback.width } else { width };
    let requested_height = if height == 0 { fallback.height } else { height };
    vk::Extent2D {
        width: requested_width.clamp(min_width, max_width),
        height: requested_height.clamp(min_height, max_height),
    }
}

impl Drop for VulkanCompositor {
    fn drop(&mut self) {
        unsafe {
            self.device.device_wait_idle().ok();
            self.release_all_uploads();
            if let Some(mut runner) = self.lsfg.take() {
                runner.destroy(&self.device);
            }
            self.destroy_frames();
            if self.query_supported {
                self.device.destroy_query_pool(self.query_pool, None);
            }
            self.destroy_swapchain_resources();
            if self.surface != vk::SurfaceKHR::null() {
                self.surface_loader.destroy_surface(self.surface, None);
            }
            if !self.window.is_null() {
                release_window(self.window);
            }
            for framebuffer in self.history_framebuffers.drain(..) {
                self.device.destroy_framebuffer(framebuffer, None);
            }
            for target in self.history.drain(..) {
                self.device.destroy_sampler(target.sampler, None);
                self.device.destroy_image_view(target.view, None);
                self.device.free_memory(target.memory, None);
                self.device.destroy_image(target.image, None);
            }
            self.device.destroy_pipeline(self.copy_pipeline, None);
            self.device.destroy_pipeline_layout(self.copy_pipeline_layout, None);
            self.device.destroy_descriptor_set_layout(self.copy_layout, None);
            self.device.destroy_pipeline(self.present_copy_pipeline, None);
            self.device.destroy_pipeline(self.rcas_pipeline, None);
            self.device.destroy_pipeline_layout(self.rcas_pipeline_layout, None);
            self.device.destroy_descriptor_set_layout(self.rcas_layout, None);
            self.device.destroy_descriptor_pool(self.descriptor_pool, None);
            self.device.destroy_sampler(self.nearest_sampler, None);
            self.device.destroy_sampler(self.linear_sampler, None);
            self.device.destroy_render_pass(self.copy_render_pass, None);
            self.device.destroy_render_pass(self.render_pass, None);
            for fence in self.compute_fences.drain(..) {
                self.device.destroy_fence(fence, None);
            }
            for fence in self.render_fences.drain(..) {
                self.device.destroy_fence(fence, None);
            }
            for semaphore in self.acquire_semaphores.drain(..) {
                self.device.destroy_semaphore(semaphore, None);
            }
            self.device.destroy_command_pool(self.command_pool, None);
            self.device.unmap_memory(self.readback_memory);
            self.device.destroy_buffer(self.readback_buffer, None);
            self.device.free_memory(self.readback_memory, None);
            self.device.destroy_image(self.luma_image, None);
            self.device.free_memory(self.luma_memory, None);
            self.device.destroy_device(None);
            self.instance.destroy_instance(None);
        }
    }
}

unsafe impl Send for VulkanCompositor {}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn recommended_flow_scale_classifies_vendors() {
        assert_eq!(recommended_flow_scale(0x13b5, "Mali-G720 MC7", 2712), ("upper-mid", 0.35));
        assert_eq!(recommended_flow_scale(0x13b5, "Mali-G615 MC6", 2400), ("upper-mid", 0.50));
        assert_eq!(recommended_flow_scale(0x13b5, "Mali-G615 MC2", 2400), ("mid", 0.35));
        assert_eq!(recommended_flow_scale(0x13b5, "Immortalis-G720 MC12", 2712), ("flagship", 0.35));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 830", 2400), ("flagship", 0.50));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 750", 2400), ("flagship", 0.50));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 750", 2800), ("flagship", 0.35));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 825", 2400), ("upper-mid", 0.50));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 810", 2400), ("mid", 0.35));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 725", 2400), ("upper-mid", 0.50));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 710", 2400), ("mid", 0.35));
        assert_eq!(recommended_flow_scale(0x5143, "Adreno (TM) 610", 2400), ("mid", 0.25));
        assert_eq!(recommended_flow_scale(0x13b5, "Mali-G52 MC2", 2400), ("mid", 0.35));
    }

    #[test]
    fn suboptimal_recreates_only_on_extent_change() {
        let current = vk::Extent2D { width: 2712, height: 1220 };
        assert!(!should_recreate_on_suboptimal(current, vk::Extent2D { width: 2712, height: 1220 }));
        assert!(!should_recreate_on_suboptimal(current, vk::Extent2D { width: u32::MAX, height: u32::MAX }));
        assert!(!should_recreate_on_suboptimal(current, vk::Extent2D { width: 0, height: 1220 }));
        assert!(should_recreate_on_suboptimal(current, vk::Extent2D { width: 1220, height: 2712 }));
        assert!(should_recreate_on_suboptimal_transform(
            current,
            current,
            vk::SurfaceTransformFlagsKHR::IDENTITY,
            vk::SurfaceTransformFlagsKHR::ROTATE_90,
        ));
        assert!(!should_recreate_on_suboptimal_transform(
            current,
            current,
            vk::SurfaceTransformFlagsKHR::ROTATE_90,
            vk::SurfaceTransformFlagsKHR::ROTATE_90,
        ));
    }

    #[test]
    fn pre_transform_and_extent_follow_supported_cardinal_rotation() {
        let supported = vk::SurfaceTransformFlagsKHR::IDENTITY
            | vk::SurfaceTransformFlagsKHR::ROTATE_90
            | vk::SurfaceTransformFlagsKHR::ROTATE_180
            | vk::SurfaceTransformFlagsKHR::ROTATE_270;
        let caps = vk::SurfaceCapabilitiesKHR {
            current_transform: vk::SurfaceTransformFlagsKHR::ROTATE_90,
            supported_transforms: supported,
            current_extent: vk::Extent2D { width: 1080, height: 2400 },
            min_image_extent: vk::Extent2D { width: 1, height: 1 },
            max_image_extent: vk::Extent2D { width: 4096, height: 4096 },
            ..Default::default()
        };
        assert_eq!(choose_pre_transform(&caps).as_raw(), vk::SurfaceTransformFlagsKHR::ROTATE_90.as_raw());
        assert_eq!(transform_mode_code(vk::SurfaceTransformFlagsKHR::IDENTITY), 0.0);
        assert_eq!(transform_mode_code(vk::SurfaceTransformFlagsKHR::ROTATE_90), 1.0);
        assert_eq!(transform_mode_code(vk::SurfaceTransformFlagsKHR::ROTATE_180), 2.0);
        assert_eq!(transform_mode_code(vk::SurfaceTransformFlagsKHR::ROTATE_270), 3.0);
        let e1 = choose_extent(&caps, 2400, 1080, vk::SurfaceTransformFlagsKHR::ROTATE_90);
        assert_eq!((e1.width, e1.height), (1080, 2400));
        let logical_caps = vk::SurfaceCapabilitiesKHR {
            current_extent: vk::Extent2D { width: 2400, height: 1080 },
            ..caps
        };
        let e_logical = choose_extent(&logical_caps, 2400, 1080, vk::SurfaceTransformFlagsKHR::ROTATE_90);
        assert_eq!((e_logical.width, e_logical.height), (1080, 2400));
        let e_logical_270 = choose_extent(&logical_caps, 2400, 1080, vk::SurfaceTransformFlagsKHR::ROTATE_270);
        assert_eq!((e_logical_270.width, e_logical_270.height), (1080, 2400));
        let unbounded_caps = vk::SurfaceCapabilitiesKHR {
            current_extent: vk::Extent2D { width: u32::MAX, height: u32::MAX },
            ..caps
        };
        let e2 = choose_extent(&unbounded_caps, 2400, 1080, vk::SurfaceTransformFlagsKHR::ROTATE_270);
        assert_eq!((e2.width, e2.height), (1080, 2400));
        let unsupported_caps = vk::SurfaceCapabilitiesKHR {
            supported_transforms: vk::SurfaceTransformFlagsKHR::IDENTITY,
            ..caps
        };
        assert_eq!(choose_pre_transform(&unsupported_caps).as_raw(), vk::SurfaceTransformFlagsKHR::IDENTITY.as_raw());
        let physical = vk::Extent2D { width: 1080, height: 2400 };
        assert_eq!(logical_extent(physical, vk::SurfaceTransformFlagsKHR::ROTATE_90), (2400, 1080));
        assert_eq!(logical_extent(physical, vk::SurfaceTransformFlagsKHR::ROTATE_270), (2400, 1080));
        assert_eq!(logical_extent(physical, vk::SurfaceTransformFlagsKHR::ROTATE_180), (1080, 2400));
        assert_eq!(logical_extent(physical, vk::SurfaceTransformFlagsKHR::IDENTITY), (1080, 2400));
    }

    #[test]
    fn choose_image_count_prefers_four_within_surface_limits() {
        let caps = |min_image_count: u32, max_image_count: u32| vk::SurfaceCapabilitiesKHR {
            min_image_count,
            max_image_count,
            ..Default::default()
        };
        assert_eq!(choose_image_count(&caps(2, 0)), 4);
        assert_eq!(choose_image_count(&caps(2, 6)), 4);
        assert_eq!(choose_image_count(&caps(3, 6)), 5);
        assert_eq!(choose_image_count(&caps(2, 3)), 3);
    }

    #[test]
    fn format_gpu_info_includes_api_and_support_flag() {
        let vk13 = format_gpu_info(
            0x5143,
            "Adreno (TM) 725",
            0.50,
            "upper-mid",
            vk::make_api_version(0, 1, 3, 275),
            true,
            "vk13",
        );
        assert_eq!(vk13, "20803|Adreno (TM) 725|0.50|upper-mid|1.3|1|vk13");

        let vk11 = format_gpu_info(
            0x5143,
            "Adreno (TM) 710",
            0.35,
            "mid",
            vk::make_api_version(0, 1, 1, 128),
            true,
            "vk11",
        );
        assert_eq!(vk11, "20803|Adreno (TM) 710|0.35|mid|1.1|1|vk11");

        let unsupported = format_gpu_info(
            0x5143,
            "Legacy GPU",
            0.25,
            "mid",
            vk::make_api_version(0, 1, 0, 0),
            false,
            "none",
        );
        assert_eq!(unsupported, "20803|Legacy GPU|0.25|mid|1.0|0|none");
    }

    #[test]
    fn choose_format_prefers_srgb_nonlinear_over_wide_gamut() {
        let wide_and_srgb = [
            vk::SurfaceFormatKHR {
                format: vk::Format::R8G8B8A8_UNORM,
                color_space: vk::ColorSpaceKHR::DISPLAY_P3_NONLINEAR_EXT,
            },
            vk::SurfaceFormatKHR {
                format: vk::Format::B8G8R8A8_SRGB,
                color_space: vk::ColorSpaceKHR::SRGB_NONLINEAR,
            },
            vk::SurfaceFormatKHR {
                format: vk::Format::B8G8R8A8_UNORM,
                color_space: vk::ColorSpaceKHR::SRGB_NONLINEAR,
            },
        ];
        let picked = choose_format(&wide_and_srgb);
        assert_eq!(picked.format.as_raw(), vk::Format::B8G8R8A8_UNORM.as_raw());
        assert_eq!(
            picked.color_space.as_raw(),
            vk::ColorSpaceKHR::SRGB_NONLINEAR.as_raw()
        );

        let srgb_only = [
            vk::SurfaceFormatKHR {
                format: vk::Format::R8G8B8A8_UNORM,
                color_space: vk::ColorSpaceKHR::DISPLAY_P3_NONLINEAR_EXT,
            },
            vk::SurfaceFormatKHR {
                format: vk::Format::R8G8B8A8_SRGB,
                color_space: vk::ColorSpaceKHR::SRGB_NONLINEAR,
            },
        ];
        let picked_srgb = choose_format(&srgb_only);
        assert_eq!(
            picked_srgb.format.as_raw(),
            vk::Format::R8G8B8A8_SRGB.as_raw()
        );
        assert_eq!(
            picked_srgb.color_space.as_raw(),
            vk::ColorSpaceKHR::SRGB_NONLINEAR.as_raw()
        );

        assert!(is_srgb_format(vk::Format::R8G8B8A8_SRGB));
        assert!(is_srgb_format(vk::Format::B8G8R8A8_SRGB));
        assert!(!is_srgb_format(vk::Format::R8G8B8A8_UNORM));
        assert!(!is_srgb_format(vk::Format::B8G8R8A8_UNORM));
    }
}
