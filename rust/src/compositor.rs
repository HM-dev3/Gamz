use std::collections::VecDeque;
use std::ffi::{c_char, c_int, c_void};
use std::sync::atomic::{AtomicBool, AtomicI64, AtomicPtr, AtomicU32, AtomicU64, Ordering};
use std::sync::{Arc, Condvar, Mutex, OnceLock};
use std::thread::{self, JoinHandle};
use std::time::{Duration, Instant};

use crate::vulkan_compositor::VulkanCompositor;

#[repr(C)]
#[derive(Default, Clone, Copy)]
pub struct HardwareBufferDesc {
    pub width: u32,
    pub height: u32,
    pub layers: u32,
    pub format: u32,
    pub usage: u64,
    pub stride: u32,
    pub rfu0: u32,
    pub rfu1: u64,
}

#[repr(C)]
#[derive(Default, Clone, Copy)]
pub struct PushConstants {
    pub src_texel_size: [f32; 2],
    pub src_dimensions: [f32; 2],
    pub interpolation: f32,
    pub sharpness: f32,
    pub reserved: [f32; 2],
}

#[repr(C)]
struct Timespec {
    tv_sec: i64,
    tv_nsec: i64,
}

extern "C" {
    fn clock_gettime(clock_id: i32, time: *mut Timespec) -> i32;
}

fn monotonic_ns() -> i64 {
    let mut now = Timespec {
        tv_sec: 0,
        tv_nsec: 0,
    };
    if unsafe { clock_gettime(1, &mut now) } == 0 {
        now.tv_sec * 1_000_000_000 + now.tv_nsec
    } else {
        0
    }
}

#[link(name = "android")]
extern "C" {
    fn ANativeWindow_fromSurface(env: *mut jni::sys::JNIEnv, surface: jni::sys::jobject) -> *mut c_void;
    fn ANativeWindow_release(window: *mut c_void);
    fn AHardwareBuffer_fromHardwareBuffer(env: *mut jni::sys::JNIEnv, buffer: jni::sys::jobject) -> *mut c_void;
    fn AHardwareBuffer_acquire(buffer: *mut c_void);
    fn AHardwareBuffer_release(buffer: *mut c_void);
    fn AHardwareBuffer_describe(buffer: *const c_void, desc: *mut HardwareBufferDesc);
    fn AChoreographer_getInstance() -> *mut c_void;
    fn AChoreographer_postFrameCallback64(
        choreographer: *mut c_void,
        callback: Option<unsafe extern "C" fn(i64, *mut c_void)>,
        data: *mut c_void,
    );
}

#[link(name = "dl")]
extern "C" {
    fn dlopen(filename: *const c_char, flags: c_int) -> *mut c_void;
    fn dlsym(handle: *mut c_void, symbol: *const c_char) -> *mut c_void;
}

type GetBufferId = unsafe extern "C" fn(*mut c_void, *mut u64) -> i32;

fn buffer_id_resolver() -> Option<GetBufferId> {
    static RESOLVER: OnceLock<Option<GetBufferId>> = OnceLock::new();
    *RESOLVER.get_or_init(|| unsafe {
        let library = dlopen(b"libandroid.so\0".as_ptr() as *const c_char, 2);
        if library.is_null() {
            return None;
        }
        let symbol = dlsym(
            library,
            b"AHardwareBuffer_getId\0".as_ptr() as *const c_char,
        );
        if symbol.is_null() {
            None
        } else {
            Some(std::mem::transmute(symbol))
        }
    })
}

pub unsafe fn buffer_key(buffer: *mut c_void) -> u64 {
    if buffer.is_null() {
        return 0;
    }
    match buffer_id_resolver() {
        Some(resolve) => {
            let mut id = 0u64;
            if resolve(buffer, &mut id) == 0 && id != 0 {
                id
            } else {
                buffer as u64
            }
        }
        None => buffer as u64,
    }
}

pub unsafe fn window_from_surface(env: *mut jni::sys::JNIEnv, surface: jni::sys::jobject) -> *mut c_void {
    ANativeWindow_fromSurface(env, surface)
}

pub unsafe fn release_window(window: *mut c_void) {
    if !window.is_null() {
        ANativeWindow_release(window);
    }
}

pub unsafe fn hardware_buffer_from_java(
    env: *mut jni::sys::JNIEnv,
    buffer: jni::sys::jobject,
) -> *mut c_void {
    AHardwareBuffer_fromHardwareBuffer(env, buffer)
}

pub unsafe fn describe_buffer(buffer: *const c_void) -> HardwareBufferDesc {
    let mut desc = HardwareBufferDesc::default();
    AHardwareBuffer_describe(buffer, &mut desc);
    desc
}

pub unsafe fn acquire_buffer(buffer: *mut c_void) {
    AHardwareBuffer_acquire(buffer);
}

pub unsafe fn release_buffer(buffer: *mut c_void) {
    AHardwareBuffer_release(buffer);
}

#[derive(Clone, Copy)]
pub struct LiveConfig {
    pub multiplier: f32,
    pub sharpness: f32,
    pub flow_scale: f32,
    pub hdr_intensity: f32,
}

impl Default for LiveConfig {
    fn default() -> Self {
        Self {
            multiplier: 1.0,
            sharpness: 0.5,
            flow_scale: 0.50,
            hdr_intensity: 0.0,
        }
    }
}

const SHARPNESS_SLOTS: usize = 64;
static LIVE_SHARPNESS: [AtomicU32; SHARPNESS_SLOTS] =
    [const { AtomicU32::new(u32::MAX) }; SHARPNESS_SLOTS];
static LIVE_HDR: [AtomicU32; SHARPNESS_SLOTS] =
    [const { AtomicU32::new(u32::MAX) }; SHARPNESS_SLOTS];
static SHARPNESS_WRITES: AtomicU64 = AtomicU64::new(0);

fn store_live_sharpness(handle: i64, value: f32) {
    let index = handle as usize;
    if index > 0 && index < SHARPNESS_SLOTS {
        let clamped = if value.is_finite() {
            value.clamp(0.0, 1.0)
        } else {
            0.0
        };
        LIVE_SHARPNESS[index].store(clamped.to_bits(), Ordering::Relaxed);
    }
}

fn load_live_sharpness(handle: i64, fallback: f32) -> f32 {
    let index = handle as usize;
    if index > 0 && index < SHARPNESS_SLOTS {
        let bits = LIVE_SHARPNESS[index].load(Ordering::Relaxed);
        if bits != u32::MAX {
            let value = f32::from_bits(bits);
            if value.is_finite() {
                return value.clamp(0.0, 1.0);
            }
        }
    }
    fallback.clamp(0.0, 1.0)
}

fn store_live_hdr(handle: i64, value: f32) {
    let index = handle as usize;
    if index > 0 && index < SHARPNESS_SLOTS {
        let clamped = if value.is_finite() {
            value.clamp(0.0, 1.0)
        } else {
            0.0
        };
        LIVE_HDR[index].store(clamped.to_bits(), Ordering::Relaxed);
    }
}

fn load_live_hdr(handle: i64, fallback: f32) -> f32 {
    let index = handle as usize;
    if index > 0 && index < SHARPNESS_SLOTS {
        let bits = LIVE_HDR[index].load(Ordering::Relaxed);
        if bits != u32::MAX {
            let value = f32::from_bits(bits);
            if value.is_finite() {
                return value.clamp(0.0, 1.0);
            }
        }
    }
    fallback.clamp(0.0, 1.0)
}

pub fn clamp_multiplier(value: f32) -> f32 {
    if value.is_finite() {
        value.clamp(1.0, 3.0)
    } else {
        1.0
    }
}

pub fn set_sharpness(handle: i64, sharpness: f32) {
    store_live_sharpness(handle, sharpness);
    SHARPNESS_WRITES.fetch_add(1, Ordering::Relaxed);
}

pub fn set_hdr_vibrance(handle: i64, enabled: bool, intensity: f32) {
    let value = if enabled { intensity.max(0.0) } else { 0.0 };
    store_live_hdr(handle, value);
}

pub fn frame_intervals(handle: i64, max_samples: u32) -> Vec<f32> {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return Vec::new(),
    };
    let mut entry = shared
        .entry
        .lock()
        .unwrap_or_else(|poisoned| poisoned.into_inner());
    entry.backend.sample_presentations();
    entry.backend.frame_intervals(max_samples)
}

pub fn set_paused(handle: i64, paused: bool) {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return,
    };
    let was = shared.paused.swap(paused, Ordering::AcqRel);
    if was == paused {
        return;
    }
    let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    if paused {
        if let Some(pending) = shared.take_pending() {
            unsafe { release_buffer(pending.buffer) };
            shared.complete_token(pending.token);
        }
        reset_scheduler(&mut entry);
        entry.backend.reset_warmup();
    } else {
        reset_scheduler(&mut entry);
        entry.backend.reset_warmup();
        shared.smoothed_interval_ns.store(0, Ordering::Relaxed);
        shared.last_submit_at_ns.store(0, Ordering::Relaxed);
        shared.set_base_fps(0.0);
    }
    drop(entry);
    shared.wake_all();
    if !paused {
        shared.arm(handle);
    }
}

#[derive(Clone, Copy)]
struct PendingFrame {
    buffer: *mut c_void,
    arrival_ns: i64,
    token: i64,
}

#[derive(Clone, Copy)]
struct PresentSample {
    at_ns: i64,
}

#[derive(Clone, Copy)]
struct PendingTick {
    t: f32,
    desired_ns: i64,
    real_pass: bool,
    history_slot: usize,
}

struct Entry {
    backend: VulkanCompositor,
    config: LiveConfig,
    output_fps: f32,
    submit_fps: f32,
    real_presents: u64,
    gen_presents: u64,
    capture_prev_ns: i64,
    capture_curr_ns: i64,
    capture_valid: bool,
    capture_times: VecDeque<i64>,
    intervals: VecDeque<i64>,
    target_out_ns: i64,
    next_due_ns: i64,
    burst_mode: bool,
    frac_residual: f32,
    last_mult: f32,
    sched_log_seq: u64,
    sched_log_key: String,
    ticks: VecDeque<PendingTick>,
    presented: VecDeque<PresentSample>,
    presented_total: u64,
    overload_max_k: i32,
    overload_streak: u8,
    recover_streak: u8,
    bypass_post: bool,
    flow_clamp_level: u8,
    flow_overload_streak: u8,
    flow_recover_streak: u8,
    skip_flow_active: bool,
    skip_enter_streak: u8,
    skip_exit_streak: u8,
    last_skip_for_refresh: bool,
}

fn should_bypass_post(
    overload_max_k: i32,
    sharpen_ms: f32,
    per_gen_ms: f32,
    target_out_ms: f32,
    currently_bypassed: bool,
) -> bool {
    if currently_bypassed {
        return !(overload_max_k >= 3 && sharpen_ms < 3.5);
    }
    (overload_max_k <= 1 && sharpen_ms > 5.0)
        || (overload_max_k <= 2
            && sharpen_ms > 5.0
            && target_out_ms > 0.0
            && per_gen_ms > target_out_ms * 0.85)
        || sharpen_ms > 7.5
}

fn effective_flow_scale(requested: f32, clamp_level: u8) -> f32 {
    match clamp_level {
        0 => requested,
        1 => requested.min(0.35),
        _ => requested.min(0.25),
    }
}

fn overload_cap_k(
    requested_k: i32,
    flow_ms: f32,
    gd_ms: f32,
    gen_ms: f32,
    sharpen_ms: f32,
    target_out_ms: f32,
    base_fps: f32,
    base_interval_ms: f32,
) -> i32 {
    if requested_k <= 1 || target_out_ms <= 0.0 || base_fps <= 0.0 {
        return requested_k;
    }
    let per_gen_ms = gen_ms.max(0.0) + sharpen_ms.max(0.0);
    let analysis_ms = flow_ms.max(0.0) + gd_ms.max(0.0);
    let cycle_gpu_ms = analysis_ms + per_gen_ms;
    let frame_budget_ms = (base_interval_ms.max(16.6) * 0.72).max(20.0);
    if requested_k >= 2
        && (per_gen_ms > target_out_ms * 1.25
            || (gen_ms > 0.05 && cycle_gpu_ms > frame_budget_ms)
            || (analysis_ms > 16.0 && base_fps < 45.0)
            || sharpen_ms > 8.0)
    {
        return 1;
    }
    if requested_k >= 3
        && (per_gen_ms > target_out_ms * 0.90
            || (gen_ms > 0.05 && cycle_gpu_ms > 17.0 && base_fps < 22.0))
    {
        return 2;
    }
    requested_k
}

fn update_skip_flow_hysteresis(
    currently_skipping: bool,
    enter_streak: &mut u8,
    exit_streak: &mut u8,
    mult: f32,
    smoothed_ns: i64,
    refresh_ns: i64,
    samples: usize,
) -> bool {
    if samples < 3 || smoothed_ns <= 0 || refresh_ns <= 0 {
        *enter_streak = 0;
        *exit_streak = 0;
        return false;
    }
    let ratio = smoothed_ns as f32 / refresh_ns as f32;
    let is_integer = (mult - mult.round()).abs() < 0.02 && mult.round() >= 2.0;
    let (enter_ratio, exit_ratio) = if is_integer {
        (1.55, 1.78)
    } else {
        (1.10, 1.22)
    };
    if !currently_skipping {
        *exit_streak = 0;
        if ratio < enter_ratio {
            *enter_streak = enter_streak.saturating_add(1);
            if *enter_streak >= 4 {
                *enter_streak = 0;
                return true;
            }
        } else {
            *enter_streak = 0;
        }
        false
    } else {
        *enter_streak = 0;
        if ratio > exit_ratio {
            *exit_streak = exit_streak.saturating_add(1);
            if *exit_streak >= 4 {
                *exit_streak = 0;
                return false;
            }
        } else {
            *exit_streak = 0;
        }
        true
    }
}

fn flow_clamp_thresholds_ms(predicted_smoothed_ns: i64) -> (f32, f32) {
    let base_ms = if predicted_smoothed_ns > 0 {
        (predicted_smoothed_ns as f64 / 1e6) as f32
    } else {
        33.3
    };
    let clamp1_ms = (base_ms * 0.52).clamp(9.5, 14.0);
    let clamp2_ms = (base_ms * 0.58).clamp(11.0, 16.0);
    (clamp1_ms, clamp2_ms)
}

#[cfg(test)]
fn should_skip_flow_analysis(mult: f32, smoothed_ns: i64, refresh_ns: i64, samples: usize) -> bool {
    if samples < 3 || smoothed_ns <= 0 || refresh_ns <= 0 {
        return false;
    }
    let ratio = smoothed_ns as f32 / refresh_ns as f32;
    let is_integer = (mult - mult.round()).abs() < 0.02 && mult.round() >= 2.0;
    if is_integer {
        ratio < 1.65
    } else {
        ratio < 1.12
    }
}

fn median_interval(intervals: &VecDeque<i64>) -> Option<i64> {
    if intervals.is_empty() {
        return None;
    }
    let mut values: Vec<i64> = intervals.iter().copied().collect();
    values.sort_unstable();
    let len = values.len();
    if len % 2 == 1 {
        Some(values[len / 2])
    } else {
        Some((values[len / 2 - 1] + values[len / 2]) / 2)
    }
}

fn min_capture_interval_ns(refresh_ns: i64) -> i64 {
    ((refresh_ns.max(1) as f64) * 0.80).round() as i64
}

fn is_valid_capture_interval(delta_ns: i64, refresh_ns: i64) -> bool {
    let min_interval = min_capture_interval_ns(refresh_ns).max(4_000_000);
    delta_ns >= min_interval && delta_ns <= 100_000_000
}

fn scheduler_state_code(
    capture_valid: bool,
    overload_max_k: i32,
    last_skip_for_refresh: bool,
    requested: f32,
) -> f32 {
    if !capture_valid || requested <= 1.001 {
        0.0
    } else if overload_max_k <= 1 {
        2.0
    } else if last_skip_for_refresh {
        1.0
    } else {
        0.0
    }
}

fn reset_scheduler(entry: &mut Entry) {
    entry.ticks.clear();
    entry.capture_valid = false;
    entry.capture_prev_ns = 0;
    entry.capture_curr_ns = 0;
    entry.capture_times.clear();
    entry.intervals.clear();
    entry.target_out_ns = 0;
    entry.next_due_ns = 0;
    entry.burst_mode = false;
    entry.frac_residual = 0.0;
    entry.last_mult = 0.0;
    entry.output_fps = 0.0;
    entry.submit_fps = 0.0;
    entry.real_presents = 0;
    entry.gen_presents = 0;
    entry.sched_log_key.clear();
    entry.overload_max_k = 3;
    entry.overload_streak = 0;
    entry.recover_streak = 0;
    entry.bypass_post = false;
    entry.flow_clamp_level = 0;
    entry.flow_overload_streak = 0;
    entry.flow_recover_streak = 0;
    entry.skip_flow_active = false;
    entry.skip_enter_streak = 0;
    entry.skip_exit_streak = 0;
    entry.last_skip_for_refresh = false;
}

fn push_tick(entry: &mut Entry, t: f32, desired_ns: i64, real: bool, slot: usize) {
    entry.ticks.push_back(PendingTick {
        t,
        desired_ns,
        real_pass: real,
        history_slot: slot,
    });
    while entry.ticks.len() > 8 {
        entry.ticks.pop_front();
    }
}

unsafe impl Send for Entry {}

struct Shared {
    pending: Mutex<Option<PendingFrame>>,
    completed_token: AtomicI64,
    wake: Mutex<()>,
    wake_cv: Condvar,
    shutdown: AtomicBool,
    paused: AtomicBool,
    render_thread: Mutex<Option<JoinHandle<()>>>,
    capture_window_ns: AtomicI64,
    capture_count: AtomicU64,
    last_capture_at_ns: AtomicI64,
    last_submit_at_ns: AtomicI64,
    smoothed_interval_ns: AtomicI64,
    base_fps_bits: AtomicU32,
    scheduled: AtomicBool,
    choreographer: AtomicPtr<c_void>,
    epoch: Instant,
    frames: AtomicU64,
    cost_ns: AtomicU64,
    vsync_ns: AtomicU64,
    window_frames: AtomicU64,
    window_ns: AtomicU64,
    window_vsync_ns: AtomicU64,
    last_vsync_ns: AtomicI64,
    measured_refresh_ns: AtomicI64,
    measured_refresh_samples: AtomicU64,
    vsync_ring: [AtomicU32; 16],
    vsync_ring_idx: AtomicU64,
    submits: AtomicU64,
    dropped: AtomicU64,
    work_ticks: AtomicU64,
    presents: AtomicU64,
    entry: Mutex<Entry>,
}

unsafe impl Send for Shared {}
unsafe impl Sync for Shared {}

impl Shared {
    fn new(backend: VulkanCompositor, choreographer: *mut c_void) -> Arc<Self> {
        Arc::new(Self {
            pending: Mutex::new(None),
            completed_token: AtomicI64::new(0),
            wake: Mutex::new(()),
            wake_cv: Condvar::new(),
            shutdown: AtomicBool::new(false),
            paused: AtomicBool::new(false),
            render_thread: Mutex::new(None),
            capture_window_ns: AtomicI64::new(0),
            capture_count: AtomicU64::new(0),
            last_capture_at_ns: AtomicI64::new(0),
            last_submit_at_ns: AtomicI64::new(0),
            smoothed_interval_ns: AtomicI64::new(0),
            base_fps_bits: AtomicU32::new(0),
            scheduled: AtomicBool::new(false),
            choreographer: AtomicPtr::new(choreographer),
            epoch: Instant::now(),
            frames: AtomicU64::new(0),
            cost_ns: AtomicU64::new(0),
            vsync_ns: AtomicU64::new(0),
            window_frames: AtomicU64::new(0),
            window_ns: AtomicU64::new(0),
            window_vsync_ns: AtomicU64::new(0),
            last_vsync_ns: AtomicI64::new(0),
            measured_refresh_ns: AtomicI64::new(0),
            measured_refresh_samples: AtomicU64::new(0),
            vsync_ring: [const { AtomicU32::new(0) }; 16],
            vsync_ring_idx: AtomicU64::new(0),
            submits: AtomicU64::new(0),
            dropped: AtomicU64::new(0),
            work_ticks: AtomicU64::new(0),
            presents: AtomicU64::new(0),
            entry: Mutex::new(Entry {
                backend,
                config: LiveConfig::default(),
                output_fps: 0.0,
                submit_fps: 0.0,
                real_presents: 0,
                gen_presents: 0,
                capture_prev_ns: 0,
                capture_curr_ns: 0,
                capture_valid: false,
                capture_times: VecDeque::with_capacity(64),
                intervals: VecDeque::with_capacity(8),
                target_out_ns: 0,
                next_due_ns: 0,
                burst_mode: false,
                frac_residual: 0.0,
                last_mult: 0.0,
                sched_log_seq: 0,
                sched_log_key: String::new(),
                ticks: VecDeque::with_capacity(8),
                presented: VecDeque::with_capacity(256),
                presented_total: 0,
                overload_max_k: 3,
                overload_streak: 0,
                recover_streak: 0,
                bypass_post: false,
                flow_clamp_level: 0,
                flow_overload_streak: 0,
                flow_recover_streak: 0,
                skip_flow_active: false,
                skip_enter_streak: 0,
                skip_exit_streak: 0,
                last_skip_for_refresh: false,
            }),
        })
    }

    fn base_fps(&self) -> f32 {
        f32::from_bits(self.base_fps_bits.load(Ordering::Relaxed))
    }

    fn set_base_fps(&self, value: f32) {
        self.base_fps_bits.store(value.to_bits(), Ordering::Relaxed);
    }

    fn complete_token(&self, token: i64) {
        if token > 0 {
            self.completed_token.fetch_max(token, Ordering::AcqRel);
        }
    }

    fn store_pending(&self, frame: PendingFrame) -> Option<PendingFrame> {
        let mut guard = self.pending.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        let stale = guard.replace(frame);
        drop(guard);
        stale
    }

    fn take_pending(&self) -> Option<PendingFrame> {
        self.pending.lock().unwrap_or_else(|poisoned| poisoned.into_inner()).take()
    }

    fn has_pending(&self) -> bool {
        self.pending.lock().unwrap_or_else(|poisoned| poisoned.into_inner()).is_some()
    }

    fn wake_all(&self) {
        let _guard = self.wake.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        self.wake_cv.notify_all();
    }

    fn note_accepted_frame(&self, now_ns: i64) {
        let previous_submit = self.last_submit_at_ns.swap(now_ns, Ordering::Relaxed);
        if previous_submit > 0 && now_ns > previous_submit {
            let delta = now_ns - previous_submit;
            if delta >= 4_000_000 && delta <= 100_000_000 {
                let previous = self.smoothed_interval_ns.load(Ordering::Relaxed);
                let next = if previous <= 0 {
                    delta
                } else {
                    (previous * 15 + delta) / 16
                };
                self.smoothed_interval_ns.store(next, Ordering::Relaxed);
            }
        }
        let count = self.capture_count.fetch_add(1, Ordering::Relaxed) + 1;
        let window_start = self.capture_window_ns.load(Ordering::Relaxed);
        let elapsed = now_ns - window_start;
        if elapsed >= 1_000_000_000 {
            self.capture_window_ns.store(now_ns, Ordering::Relaxed);
            self.capture_count.store(0, Ordering::Relaxed);
            if elapsed > 0 && count > 1 {
                let measured = (count as f32 - 1.0) * 1_000_000_000.0 / elapsed as f32;
                self.set_base_fps(measured.clamp(0.0, 1000.0));
            }
        }
        self.last_capture_at_ns.store(now_ns, Ordering::Relaxed);
    }

    fn arm(&self, handle: i64) {
        let choreographer = self.choreographer.load(Ordering::Acquire);
        if choreographer.is_null() {
            return;
        }
        if self.scheduled.swap(true, Ordering::AcqRel) {
            return;
        }
        unsafe {
            AChoreographer_postFrameCallback64(
                choreographer,
                Some(on_frame),
                handle as *mut c_void,
            );
        }
    }
}

struct Registry {
    next_handle: i64,
    entries: std::collections::HashMap<i64, Arc<Shared>>,
}

unsafe fn raise_render_priority() {
    extern "C" {
        fn setpriority(which: i32, who: u32, prio: i32) -> i32;
    }
    let _ = setpriority(0, 0, -8);
}

fn registry() -> &'static Mutex<Registry> {
    static REGISTRY: OnceLock<Mutex<Registry>> = OnceLock::new();
    REGISTRY.get_or_init(|| {
        Mutex::new(Registry {
            next_handle: 1,
            entries: std::collections::HashMap::new(),
        })
    })
}

fn lookup(handle: i64) -> Option<Arc<Shared>> {
    let guard = registry().lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    guard.entries.get(&handle).cloned()
}

pub fn init(
    window: *mut c_void,
    width: i32,
    height: i32,
    shader_dir: &str,
    cache_path: &str,
) -> i64 {
    if window.is_null() {
        return 0;
    }
    let backend = match VulkanCompositor::new(
        window,
        width.max(1) as u32,
        height.max(1) as u32,
        shader_dir,
        cache_path,
    ) {
        Ok(compositor) => compositor,
        Err(()) => {
            unsafe { release_window(window) };
            return 0;
        }
    };
    let choreographer = unsafe { AChoreographer_getInstance() };
    let shared = Shared::new(backend, choreographer);
    let handle = {
        let mut guard = registry().lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        let handle = guard.next_handle;
        guard.next_handle += 1;
        guard.entries.insert(handle, shared.clone());
        handle
    };
    store_live_sharpness(handle, 0.5);
    store_live_hdr(handle, 0.0);
    let thread_shared = shared.clone();
    if let Ok(thread) = thread::Builder::new()
        .name("gamez-render".to_string())
        .spawn(move || {
            unsafe { raise_render_priority() };
            render_loop(handle, thread_shared)
        })
    {
        *shared.render_thread.lock().unwrap_or_else(|poisoned| poisoned.into_inner()) = Some(thread);
    }
    shared.arm(handle);
    handle
}

pub fn submit(handle: i64, buffer: *mut c_void, timestamp_ns: i64, token: i64) {
    if buffer.is_null() {
        return;
    }
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => {
            unsafe { release_buffer(buffer) };
            return;
        }
    };
    unsafe { acquire_buffer(buffer) };
    shared.submits.fetch_add(1, Ordering::Relaxed);
    let now_abs = monotonic_ns();
    let arrival_ns = if timestamp_ns > 0 && (timestamp_ns - now_abs).abs() < 2_000_000_000 {
        timestamp_ns
    } else {
        now_abs
    };
    if let Some(stale) = shared.store_pending(PendingFrame {
        buffer,
        arrival_ns,
        token,
    }) {
        shared.dropped.fetch_add(1, Ordering::Relaxed);
        unsafe { release_buffer(stale.buffer) };
        shared.complete_token(stale.token);
    }
    shared.wake_all();
}

pub fn completed_copy_token(handle: i64) -> i64 {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return 0,
    };
    let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let done = unsafe { entry.backend.poll_upload_completion() };
    shared.complete_token(done);
    shared.completed_token.load(Ordering::Acquire)
}

fn render_loop(handle: i64, shared: Arc<Shared>) {
    loop {
        {
            let mut guard = shared.wake.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
            loop {
                if shared.shutdown.load(Ordering::Acquire) {
                    return;
                }
                if shared.paused.load(Ordering::Acquire) {
                    if let Some(pending) = shared.take_pending() {
                        unsafe { release_buffer(pending.buffer) };
                        shared.complete_token(pending.token);
                    }
                    let (next, _) = shared
                        .wake_cv
                        .wait_timeout(guard, Duration::from_millis(50))
                        .unwrap_or_else(|poisoned| poisoned.into_inner());
                    guard = next;
                    continue;
                }
                if shared.has_pending() {
                    break;
                }
                let (next, _) = shared
                    .wake_cv
                    .wait_timeout(guard, Duration::from_millis(100))
                    .unwrap_or_else(|poisoned| poisoned.into_inner());
                guard = next;
            }
        }
        if shared.shutdown.load(Ordering::Acquire) {
            return;
        }
        if shared.paused.load(Ordering::Acquire) {
            continue;
        }
        let pending = match shared.take_pending() {
            Some(pending) => pending,
            None => continue,
        };
        let buffer = pending.buffer;
        let arrival_ns = pending.arrival_ns;
        let token = pending.token;
        let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        if shared.paused.load(Ordering::Acquire) {
            unsafe { release_buffer(buffer) };
            shared.complete_token(token);
            continue;
        }
        entry.backend.sample_presentations();
        let mut config = entry.config;
        config.multiplier = clamp_multiplier(config.multiplier);
        config.sharpness = load_live_sharpness(handle, config.sharpness);
        config.hdr_intensity = load_live_hdr(handle, config.hdr_intensity);
        entry.config = config;
        let refresh_ns = effective_refresh_ns(&shared, entry.backend.refresh_duration_ns());
        if config.multiplier <= 1.001 {
            entry.backend.clear_flow_timings();
            let prepared = entry.backend.prepare_analysis(buffer, &config, arrival_ns, token);
            if prepared.is_ok() {
                let accepted_ns = shared.epoch.elapsed().as_nanos() as i64;
                shared.note_accepted_frame(accepted_ns);
                reset_scheduler(&mut entry);
                entry.capture_prev_ns = arrival_ns;
                entry.capture_curr_ns = arrival_ns;
                entry.capture_valid = true;
                entry.capture_times.push_back(arrival_ns);
                let slot = entry.backend.current_history_slot();
                if entry.backend.present_real(&config, 0, arrival_ns, slot) {
                    shared.presents.fetch_add(1, Ordering::Relaxed);
                    record_present(&mut entry, &shared.epoch);
                }
            } else {
                unsafe { release_buffer(buffer) };
                shared.complete_token(token);
            }
            let now_rel = shared.epoch.elapsed().as_nanos() as i64;
            decay(&shared, &mut entry, now_rel);
            continue;
        }
        let predicted_smoothed = median_interval(&entry.intervals).unwrap_or(0);
        let refresh_i64 = refresh_ns.max(1) as i64;
        let skip_for_refresh = if entry.capture_valid {
            let currently_skipping = entry.skip_flow_active;
            let samples = entry.intervals.len();
            let mut enter = entry.skip_enter_streak;
            let mut exit = entry.skip_exit_streak;
            let next_skip = update_skip_flow_hysteresis(
                currently_skipping,
                &mut enter,
                &mut exit,
                config.multiplier,
                predicted_smoothed,
                refresh_i64,
                samples,
            );
            entry.skip_enter_streak = enter;
            entry.skip_exit_streak = exit;
            entry.skip_flow_active = next_skip;
            next_skip
        } else {
            entry.skip_flow_active = false;
            entry.skip_enter_streak = 0;
            entry.skip_exit_streak = 0;
            false
        };
        let (clamp1_ms, clamp2_ms) = flow_clamp_thresholds_ms(predicted_smoothed);
        let analysis_now = entry.backend.flow_ms().max(0.0) + entry.backend.gd_ms().max(0.0);
        let mut flow_clamped_this_frame = false;
        if !skip_for_refresh && entry.capture_valid {
            let current_effective = effective_flow_scale(config.flow_scale, entry.flow_clamp_level);
            if entry.flow_clamp_level == 0 && analysis_now > clamp1_ms && config.flow_scale > 0.36 {
                entry.flow_overload_streak = entry.flow_overload_streak.saturating_add(1);
                entry.flow_recover_streak = 0;
                if entry.flow_overload_streak >= 3 {
                    entry.flow_clamp_level = 1;
                    entry.flow_overload_streak = 0;
                    entry.overload_streak = 0;
                    flow_clamped_this_frame = true;
                    crate::vulkan_compositor::log_warn(&format!(
                        "overload flowScale clamp 0.35 analysisMs={:.2} thresholdMs={:.2} requested={:.2}",
                        analysis_now, clamp1_ms, config.flow_scale
                    ));
                }
            } else if entry.flow_clamp_level < 2 && analysis_now > clamp2_ms && current_effective > 0.26 {
                entry.flow_overload_streak = entry.flow_overload_streak.saturating_add(1);
                entry.flow_recover_streak = 0;
                if entry.flow_overload_streak >= 4 {
                    entry.flow_clamp_level = 2;
                    entry.flow_overload_streak = 0;
                    entry.overload_streak = 0;
                    flow_clamped_this_frame = true;
                    crate::vulkan_compositor::log_warn(&format!(
                        "overload flowScale clamp 0.25 analysisMs={:.2} thresholdMs={:.2} requested={:.2}",
                        analysis_now, clamp2_ms, config.flow_scale
                    ));
                }
            } else if entry.flow_clamp_level > 0 && analysis_now > 0.05 && analysis_now < 7.0 {
                entry.flow_overload_streak = 0;
                entry.flow_recover_streak = entry.flow_recover_streak.saturating_add(1);
                if entry.flow_recover_streak >= 30 {
                    entry.flow_clamp_level = entry.flow_clamp_level.saturating_sub(1);
                    entry.flow_recover_streak = 0;
                }
            } else {
                entry.flow_overload_streak = 0;
                entry.flow_recover_streak = 0;
            }
        }
        if entry.capture_valid && predicted_smoothed > 0 && !skip_for_refresh {
            let requested_k = clamp_multiplier(config.multiplier).round().max(1.0) as i32;
            let base_interval_ms = (predicted_smoothed as f64 / 1e6) as f32;
            let target_out_ms =
                ((predicted_smoothed / requested_k.max(1) as i64).max(refresh_i64) as f64 / 1e6) as f32;
            let flow_ms = entry.backend.flow_ms();
            let gd_ms = entry.backend.gd_ms();
            let gen_ms = entry.backend.gen_ms();
            let sharpen_ms = entry.backend.sharpen_ms();
            let per_gen_ms = gen_ms.max(0.0) + sharpen_ms.max(0.0);
            let analysis_ms = flow_ms.max(0.0) + gd_ms.max(0.0);
            let cycle_gpu_ms = analysis_ms + per_gen_ms;
            let base_fps = shared.base_fps();
            let recommended_k = overload_cap_k(
                requested_k,
                flow_ms,
                gd_ms,
                gen_ms,
                sharpen_ms,
                target_out_ms,
                base_fps,
                base_interval_ms,
            );
            if recommended_k < entry.overload_max_k && !flow_clamped_this_frame {
                entry.overload_streak = entry.overload_streak.saturating_add(1);
                entry.recover_streak = 0;
                if entry.overload_streak >= 8 {
                    entry.overload_max_k = recommended_k.max(1);
                    if entry.overload_max_k <= 1
                        && effective_flow_scale(config.flow_scale, entry.flow_clamp_level) > 0.26
                    {
                        entry.flow_clamp_level = 2;
                        entry.flow_overload_streak = 0;
                        entry.flow_recover_streak = 0;
                    }
                    entry.overload_streak = 0;
                    crate::vulkan_compositor::log_warn(&format!(
                        "overload cap k={} flowMs={:.2} gdMs={:.2} genMs={:.2} sharpenMs={:.2} targetOutMs={:.2} baseFps={:.1}",
                        entry.overload_max_k,
                        flow_ms,
                        gd_ms,
                        gen_ms,
                        sharpen_ms,
                        target_out_ms,
                        base_fps
                    ));
                }
            } else if entry.overload_max_k < 3 {
                entry.overload_streak = 0;
                if base_fps > 0.0
                    && per_gen_ms < target_out_ms * 0.65
                    && cycle_gpu_ms < 14.0
                    && analysis_ms < 12.0
                    && sharpen_ms < 4.0
                {
                    entry.recover_streak = entry.recover_streak.saturating_add(1);
                    if entry.recover_streak >= 20 {
                        entry.overload_max_k = (entry.overload_max_k + 1).min(3);
                        entry.recover_streak = 0;
                    }
                } else {
                    entry.recover_streak = 0;
                }
            } else {
                entry.overload_streak = 0;
                entry.recover_streak = 0;
            }
        }
        let sharpen_now = entry.backend.sharpen_ms();
        let gen_now = entry.backend.gen_ms();
        let per_gen_now = gen_now.max(0.0) + sharpen_now.max(0.0);
        let target_out_now = if entry.target_out_ns > 0 {
            (entry.target_out_ns as f64 / 1e6) as f32
        } else {
            (refresh_i64 as f64 / 1e6) as f32
        };
        entry.bypass_post = should_bypass_post(
            entry.overload_max_k,
            sharpen_now,
            per_gen_now,
            target_out_now,
            entry.bypass_post,
        );
        let active_flow_scale = effective_flow_scale(config.flow_scale, entry.flow_clamp_level);
        entry.last_skip_for_refresh = skip_for_refresh;
        let skip_flow = skip_for_refresh || (entry.capture_valid && entry.overload_max_k <= 1);
        if skip_flow {
            entry.backend.clear_flow_timings();
        }
        let pass_config = if entry.bypass_post {
            LiveConfig {
                sharpness: 0.0,
                hdr_intensity: 0.0,
                flow_scale: active_flow_scale,
                ..config
            }
        } else {
            LiveConfig {
                flow_scale: active_flow_scale,
                ..config
            }
        };
        let analysis_config = if skip_flow {
            LiveConfig {
                multiplier: 1.0,
                ..pass_config
            }
        } else {
            pass_config
        };
        let prepared = entry
            .backend
            .prepare_analysis(buffer, &analysis_config, arrival_ns, token);
        match prepared {
            Ok(status) => {
                let accepted_ns = shared.epoch.elapsed().as_nanos() as i64;
                shared.note_accepted_frame(accepted_ns);
                entry.capture_times.push_back(arrival_ns);
                while let Some(front) = entry.capture_times.front() {
                    if arrival_ns - *front > 1_000_000_000 {
                        entry.capture_times.pop_front();
                    } else {
                        break;
                    }
                }
                let refresh = refresh_ns.max(1) as i64;
                let delta = arrival_ns - entry.capture_prev_ns;
                let min_interval = min_capture_interval_ns(refresh).max(4_000_000);
                let is_burst = entry.capture_valid && delta > 0 && delta < min_interval;
                let prev_valid = entry.capture_valid
                    && arrival_ns > entry.capture_prev_ns
                    && is_valid_capture_interval(delta, refresh);
                if !prev_valid && !is_burst {
                    entry.intervals.clear();
                    entry.frac_residual = 0.0;
                }
                if prev_valid {
                    entry.intervals.push_back(delta);
                    while entry.intervals.len() > 8 {
                        entry.intervals.pop_front();
                    }
                }
                let smoothed = median_interval(&entry.intervals).unwrap_or_else(|| {
                    if prev_valid {
                        (arrival_ns - entry.capture_prev_ns).max(refresh)
                    } else {
                        refresh * 2
                    }
                });
                shared.smoothed_interval_ns.store(smoothed, Ordering::Relaxed);
                entry.capture_curr_ns = arrival_ns;
                let keep_limit = arrival_ns.saturating_sub(refresh * 2);
                let prev_slot = entry.backend.prev_history_slot();
                retain_pending_real_ticks(&mut entry.ticks, prev_slot, keep_limit);
                let mult = clamp_multiplier(config.multiplier);
                if (mult - entry.last_mult).abs() > 0.02 {
                    entry.frac_residual = 0.0;
                    entry.last_mult = mult;
                }
                let ratio = smoothed as f32 / refresh as f32;
                let is_integer = (mult - mult.round()).abs() < 0.02 && mult.round() >= 2.0;
                let slot_now = entry.backend.current_history_slot();
                let mut emitted = [0.0f32; 8];
                let mut emitted_len = 0usize;
                let mode_label: String;
                if skip_flow {
                    entry.ticks.clear();
                    entry.target_out_ns = refresh;
                    entry.burst_mode = false;
                    if entry
                        .backend
                        .present_real(&pass_config, 0, arrival_ns, slot_now)
                    {
                        entry.real_presents = entry.real_presents.saturating_add(1);
                        shared.presents.fetch_add(1, Ordering::Relaxed);
                        record_present(&mut entry, &shared.epoch);
                    }
                    emitted[0] = 1.0;
                    emitted_len = 1;
                    mode_label = "passthrough_direct".to_string();
                } else if status >= 2 && prev_valid {
                    if is_integer {
                        let requested = mult.round() as i32;
                        let mut cap = (ratio + 0.15).floor() as i32;
                        if cap < 1 {
                            cap = 1;
                        }
                        let k = requested.min(cap).min(entry.overload_max_k).max(1);
                        if k >= 2 {
                            let raw_target = ((smoothed as f64) / k as f64).round() as i64;
                            let vsyncs = ((raw_target as f64) / refresh as f64).round() as i64;
                            let aligned = vsyncs >= 1
                                && (raw_target - vsyncs * refresh).abs() <= refresh / 8;
                            if aligned {
                                entry.target_out_ns = (vsyncs * refresh).max(refresh);
                                entry.burst_mode = false;
                            } else {
                                entry.target_out_ns = refresh;
                                entry.burst_mode = true;
                            }
                            for index in 1..=k {
                                let t = index as f32 / k as f32;
                                let real = index == k;
                                let offset = if entry.burst_mode {
                                    refresh.saturating_mul(index as i64)
                                } else {
                                    ((smoothed as f64) * index as f64 / k as f64).round() as i64
                                };
                                let desired = arrival_ns.saturating_add(offset);
                                let tick_t = if real { 1.0 } else { t };
                                push_tick(&mut entry, tick_t, desired, real, slot_now);
                                if emitted_len < emitted.len() {
                                    emitted[emitted_len] = tick_t;
                                    emitted_len += 1;
                                }
                            }
                            mode_label = format!(
                                "int req={:.1} k={} cap={} burst={}",
                                mult, k, cap, entry.burst_mode
                            );
                        } else {
                            let target = refresh;
                            entry.target_out_ns = target;
                            entry.burst_mode = false;
                            let desired = arrival_ns.saturating_add(target);
                            push_tick(&mut entry, 1.0, desired, true, slot_now);
                            emitted[0] = 1.0;
                            emitted_len = 1;
                            mode_label = format!("int req={:.1} k=1 cap={}", mult, cap);
                        }
                    } else {
                        entry.burst_mode = false;
                        let m_eff = mult
                            .min(ratio.max(1.0))
                            .min(entry.overload_max_k as f32)
                            .max(1.0);
                        let inv_m = 1.0 / m_eff;
                        let mut local = if entry.frac_residual > 0.00001 {
                            entry.frac_residual
                        } else {
                            inv_m
                        };
                        let mut guard = 0;
                        let mut produced = false;
                        while local <= 1.0 + 1e-4 && guard < 8 {
                            guard += 1;
                            if local <= 0.06 {
                                local += inv_m;
                                continue;
                            }
                            if local >= 0.94 {
                                let desired = arrival_ns.saturating_add(smoothed);
                                push_tick(&mut entry, 1.0, desired, true, slot_now);
                                if emitted_len < emitted.len() {
                                    emitted[emitted_len] = 1.0;
                                    emitted_len += 1;
                                }
                                local = local + inv_m - 1.0;
                                if local < 0.00001 {
                                    local = 0.0;
                                }
                                produced = true;
                                break;
                            }
                            let offset = ((local as f64) * smoothed as f64).round() as i64;
                            let desired = arrival_ns.saturating_add(offset);
                            push_tick(&mut entry, local, desired, false, slot_now);
                            if emitted_len < emitted.len() {
                                emitted[emitted_len] = local;
                                emitted_len += 1;
                            }
                            local += inv_m;
                            produced = true;
                        }
                        if !produced && entry.frac_residual == 0.0 {
                            let target = smoothed.max(refresh);
                            let desired = arrival_ns.saturating_add(target);
                            push_tick(&mut entry, 1.0, desired, true, slot_now);
                            emitted[0] = 1.0;
                            emitted_len = 1;
                            local = inv_m;
                        }
                        while local > 1.0 {
                            local -= 1.0;
                        }
                        entry.frac_residual = if local < 0.00001 { 0.0 } else { local };
                        let target = ((smoothed as f64) / m_eff as f64).round() as i64;
                        entry.target_out_ns = target.max(refresh);
                        mode_label = format!(
                            "frac req={:.2} eff={:.2} residual={:.3}",
                            mult, m_eff, entry.frac_residual
                        );
                    }
                } else {
                    let target = smoothed.max(refresh);
                    entry.target_out_ns = target;
                    entry.burst_mode = false;
                    let desired = arrival_ns.saturating_add(target);
                    push_tick(&mut entry, 1.0, desired, true, slot_now);
                    emitted[0] = 1.0;
                    emitted_len = 1;
                    mode_label = format!("warmup status={}", status);
                }
                entry.sched_log_seq = entry.sched_log_seq.wrapping_add(1);
                let emitted_values = &emitted[..emitted_len];
                let seq_values: Vec<String> =
                    emitted_values.iter().map(|value| format!("{:.3}", value)).collect();
                let log_key = format!("{}|{}", mode_label, seq_values.join(","));
                if entry.sched_log_seq <= 3
                    || entry.sched_log_seq % 15 == 0
                    || log_key != entry.sched_log_key
                {
                    entry.sched_log_key = log_key;
                    let backend_ms = entry.backend.refresh_duration_ns() as f64 / 1e6;
                    let vsync_ms = shared.measured_refresh_ns.load(Ordering::Relaxed).max(0) as f64 / 1e6;
                    crate::vulkan_compositor::store_sched_diag(format!(
                        "sched=mode={} flowScale={:.2} refreshMs={:.2} backendMs={:.2} vsyncMs={:.2} overloadK={} bypassPost={} acqTimeouts={} genPerCap={:.2} outMeas={:.1} outSub={:.1} realOk={} genOk={} gdMs={:.2} flowMs={:.2} genMs={:.2} shMs={:.2} deltas=[{}]",
                        mode_label,
                        active_flow_scale,
                        refresh as f64 / 1e6,
                        backend_ms,
                        vsync_ms,
                        entry.overload_max_k,
                        entry.bypass_post,
                        entry.backend.acquire_timeouts(),
                        entry.backend.gen_per_capture(),
                        entry.backend.measured_out_fps(),
                        entry.submit_fps,
                        entry.real_presents,
                        entry.gen_presents,
                        entry.backend.gd_ms(),
                        entry.backend.flow_ms(),
                        entry.backend.gen_ms(),
                        entry.backend.sharpen_ms(),
                        entry.backend.recent_present_deltas_ms()
                    ));
                    crate::vulkan_compositor::log_warn(&format!(
                        "sched cycle={} {} tSeq=[{}] intervalMs={:.2} targetOutMs={:.2} refreshMs={:.2}",
                        entry.sched_log_seq,
                        mode_label,
                        seq_values.join(","),
                        smoothed as f64 / 1e6,
                        entry.target_out_ns as f64 / 1e6,
                        refresh as f64 / 1e6
                    ));
                }
                entry.capture_prev_ns = arrival_ns;
                entry.capture_valid = true;
            }
            Err(()) => {
                unsafe { release_buffer(buffer) };
                shared.complete_token(token);
            }
        }
        let now_rel = shared.epoch.elapsed().as_nanos() as i64;
        decay(&shared, &mut entry, now_rel);
        drop(entry);
    }
}

fn record_present(entry: &mut Entry, epoch: &Instant) {
    let at_ns = epoch.elapsed().as_nanos() as i64;
    entry.presented_total = entry.presented_total.wrapping_add(1);
    entry.presented.push_back(PresentSample { at_ns });
    while let Some(front) = entry.presented.front() {
        if at_ns - front.at_ns > 750_000_000 {
            entry.presented.pop_front();
        } else {
            break;
        }
    }
    if let (Some(front), Some(back)) = (entry.presented.front(), entry.presented.back()) {
        let span = (back.at_ns - front.at_ns) as f32;
        if span > 1.0 {
            let fps = (entry.presented.len() - 1) as f32 * 1_000_000_000.0 / span;
            entry.submit_fps = fps;
            entry.output_fps = fps;
        }
    }
}

fn decay(shared: &Shared, entry: &mut Entry, now_ns: i64) {
    if shared.base_fps() > 0.0
        && now_ns - shared.last_capture_at_ns.load(Ordering::Relaxed) > 500_000_000
    {
        shared.set_base_fps(0.0);
    }
    if let Some(back) = entry.presented.back() {
        if now_ns - back.at_ns > 400_000_000 {
            entry.submit_fps = 0.0;
            entry.output_fps = 0.0;
        }
    }
}

fn retain_pending_real_ticks(ticks: &mut VecDeque<PendingTick>, prev_slot: usize, keep_limit: i64) {
    ticks.retain(|tick| tick.real_pass && tick.history_slot == prev_slot && tick.desired_ns >= keep_limit);
    while ticks.len() > 1 {
        ticks.pop_front();
    }
}

fn resolve_stable_refresh_ns(backend_ns: u64, samples_us: &[u32]) -> u64 {
    let fallback = if backend_ns > 0 { backend_ns } else { 8_333_333 };
    let valid: Vec<u64> = samples_us
        .iter()
        .copied()
        .filter(|value| (4_000..=25_000).contains(value))
        .map(|value| value as u64 * 1000)
        .collect();
    if valid.len() < 12 {
        return fallback;
    }
    let targets = [6_944_444u64, 8_333_333, 11_111_111, 16_666_667];
    let mut best_ns = fallback;
    let mut best_count = 0usize;
    for target in targets {
        let tolerance = target / 8;
        let count = valid
            .iter()
            .filter(|sample| sample.abs_diff(target) <= tolerance)
            .count();
        if count > best_count {
            best_count = count;
            best_ns = target;
        }
    }
    if best_count * 4 >= valid.len() * 3 {
        if backend_ns == 0 {
            return best_ns;
        }
        if best_ns > backend_ns.saturating_add(backend_ns / 3)
            || best_ns.saturating_add(best_ns / 3) < backend_ns
        {
            return best_ns;
        }
    }
    fallback
}

fn effective_refresh_ns(shared: &Shared, backend_refresh_ns: u64) -> u64 {
    let mut samples = [0u32; 16];
    for (index, slot) in shared.vsync_ring.iter().enumerate() {
        samples[index] = slot.load(Ordering::Relaxed);
    }
    resolve_stable_refresh_ns(backend_refresh_ns, &samples)
}

#[allow(dead_code)]
fn schedule_base(now_ns: i64, latest_actual_ns: u64, refresh_ns: u64, lead_extra_ns: i64) -> i64 {    let r = if refresh_ns > 0 { refresh_ns as i64 } else { 8_333_333 };
    let lead = now_ns.saturating_add(lead_extra_ns.max(1));
    let mut base = if latest_actual_ns > 0 {
        latest_actual_ns as i64
    } else {
        now_ns
    };
    if base < lead {
        let steps = (lead - base + r - 1) / r;
        base += steps * r;
    }
    base - r + (r / 8)
}

unsafe extern "C" fn on_frame(frame_time_ns: i64, data: *mut c_void) {
    let handle = data as i64;
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return,
    };
    let started = Instant::now();
    shared.work_ticks.fetch_add(1, Ordering::Relaxed);
    let previous_vs = shared.last_vsync_ns.swap(frame_time_ns, Ordering::Relaxed);
    let vsync_delta_us = if previous_vs > 0 && frame_time_ns > previous_vs {
        ((frame_time_ns - previous_vs) / 1000).max(0) as u64
    } else {
        0
    };
    if previous_vs > 0 && vsync_delta_us >= 4_000 && vsync_delta_us <= 25_000 {
        let sample = (vsync_delta_us * 1000) as i64;
        let previous = shared.measured_refresh_ns.load(Ordering::Relaxed);
        let next = if previous <= 0 {
            sample
        } else {
            (previous * 7 + sample) / 8
        };
        shared.measured_refresh_ns.store(next, Ordering::Relaxed);
        shared.measured_refresh_samples.fetch_add(1, Ordering::Relaxed);
        let idx = (shared.vsync_ring_idx.fetch_add(1, Ordering::Relaxed) as usize) % shared.vsync_ring.len();
        shared.vsync_ring[idx].store(vsync_delta_us as u32, Ordering::Relaxed);
    }
    shared.scheduled.store(false, Ordering::Release);
    let was_paused = shared.paused.load(Ordering::Acquire);
    if !was_paused {
        let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        if !shared.paused.load(Ordering::Acquire) {
            entry.backend.sample_presentations();
            let refresh_ns = effective_refresh_ns(&shared, entry.backend.refresh_duration_ns());
            let refresh = refresh_ns as i64;
            if entry.config.multiplier > 1.001 {
                let next_vsync = frame_time_ns.saturating_add(refresh * 2);
                let target_out = if entry.target_out_ns > 0 {
                    entry.target_out_ns
                } else {
                    refresh
                };
                if entry.next_due_ns <= 0 || entry.next_due_ns < frame_time_ns - refresh * 2 {
                    entry.next_due_ns = frame_time_ns;
                }
                if frame_time_ns.saturating_add(refresh / 2) >= entry.next_due_ns {
                    entry.next_due_ns = entry.next_due_ns.saturating_add(target_out);
                    if entry.next_due_ns <= frame_time_ns {
                        entry.next_due_ns = frame_time_ns.saturating_add(target_out);
                    }
                    while let Some(front) = entry.ticks.front() {
                        if !front.real_pass
                            && front.desired_ns.saturating_add(refresh * 4) < frame_time_ns
                        {
                            entry.ticks.pop_front();
                        } else {
                            break;
                        }
                    }
                    let tick = entry.ticks.pop_front();
                    let mut config = entry.config;
                    config.multiplier = clamp_multiplier(config.multiplier);
                    if entry.bypass_post {
                        config.sharpness = 0.0;
                        config.hdr_intensity = 0.0;
                    } else {
                        config.sharpness = load_live_sharpness(handle, config.sharpness);
                        config.hdr_intensity = load_live_hdr(handle, config.hdr_intensity);
                    }
                    let desired = next_vsync.max(0) as u64;
                    let arrival = entry.capture_curr_ns;
                    let presented = match tick {
                        Some(front) => {
                            if front.real_pass {
                                let ok = entry.backend.present_real(
                                    &config,
                                    desired,
                                    arrival,
                                    front.history_slot,
                                );
                                if ok {
                                    entry.real_presents = entry.real_presents.saturating_add(1);
                                }
                                ok
                            } else {
                                let ok = entry.backend.present_generated(front.t, &config, desired, arrival);
                                if ok {
                                    entry.gen_presents = entry.gen_presents.saturating_add(1);
                                }
                                ok
                            }
                        }
                        None => false,
                    };
                    if presented {
                        shared.presents.fetch_add(1, Ordering::Relaxed);
                        record_present(&mut entry, &shared.epoch);
                    }
                }
            }
            let now_ns = shared.epoch.elapsed().as_nanos() as i64;
            decay(&shared, &mut entry, now_ns);
        }
        drop(entry);
    }
    let cost_us = started.elapsed().as_micros() as u64;
    let frames = shared.frames.fetch_add(1, Ordering::Relaxed) + 1;
    let total = shared.cost_ns.fetch_add(cost_us * 1000, Ordering::Relaxed) + cost_us * 1000;
    let vsync_total = shared.vsync_ns.fetch_add(vsync_delta_us * 1000, Ordering::Relaxed)
        + vsync_delta_us * 1000;
    if frames % 120 == 0 {
        let submits = shared.submits.load(Ordering::Relaxed);
        let dropped = shared.dropped.load(Ordering::Relaxed);
        let work = shared.work_ticks.load(Ordering::Relaxed);
        let presents = shared.presents.load(Ordering::Relaxed);
        let window_frames = frames - shared.window_frames.swap(frames, Ordering::Relaxed);
        let window_ns = total - shared.window_ns.swap(total, Ordering::Relaxed);
        let window_vsync = vsync_total - shared.window_vsync_ns.swap(vsync_total, Ordering::Relaxed);
        let average_us = window_ns / 1000 / window_frames.max(1);
        let average_vsync_us = window_vsync / 1000 / window_frames.max(1);
        crate::vulkan_compositor::log_frame_cost(
            average_us,
            cost_us,
            window_frames,
            average_vsync_us,
            submits,
            dropped,
            work,
            presents,
        );
    }
    if !shared.paused.load(Ordering::Acquire) {
        shared.arm(handle);
    }
}

pub fn pause_surface(handle: i64) {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return,
    };
    shared.paused.store(true, Ordering::Release);
    shared.wake_all();
    let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    if let Some(pending) = shared.take_pending() {
        unsafe { release_buffer(pending.buffer) };
        shared.complete_token(pending.token);
    }
    reset_scheduler(&mut entry);
    entry.backend.pause_surface();
    let done = unsafe { entry.backend.poll_upload_completion() };
    shared.complete_token(done);
    entry.backend.reset_warmup();
    shared.smoothed_interval_ns.store(0, Ordering::Relaxed);
    shared.last_submit_at_ns.store(0, Ordering::Relaxed);
    shared.last_capture_at_ns.store(0, Ordering::Relaxed);
    shared.measured_refresh_samples.store(0, Ordering::Relaxed);
    for slot in &shared.vsync_ring {
        slot.store(0, Ordering::Relaxed);
    }
    shared.vsync_ring_idx.store(0, Ordering::Relaxed);
    shared.set_base_fps(0.0);
}

pub fn resume_surface(handle: i64, window: *mut c_void, width: u32, height: u32) -> bool {
    if window.is_null() {
        return false;
    }
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => {
            unsafe { release_window(window) };
            return false;
        }
    };
    let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    if let Some(pending) = shared.take_pending() {
        unsafe { release_buffer(pending.buffer) };
        shared.complete_token(pending.token);
    }
    reset_scheduler(&mut entry);
    if entry
        .backend
        .resume_surface(window, width.max(1), height.max(1))
        .is_err()
    {
        return false;
    }
    entry.backend.reset_warmup();
    shared.smoothed_interval_ns.store(0, Ordering::Relaxed);
    shared.last_submit_at_ns.store(0, Ordering::Relaxed);
    shared.last_capture_at_ns.store(0, Ordering::Relaxed);
    shared.measured_refresh_samples.store(0, Ordering::Relaxed);
    for slot in &shared.vsync_ring {
        slot.store(0, Ordering::Relaxed);
    }
    shared.vsync_ring_idx.store(0, Ordering::Relaxed);
    shared.set_base_fps(0.0);
    shared.paused.store(false, Ordering::Release);
    drop(entry);
    shared.wake_all();
    shared.arm(handle);
    true
}

pub fn update(handle: i64, config: LiveConfig) {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return,
    };
    store_live_sharpness(handle, config.sharpness);
    store_live_hdr(handle, config.hdr_intensity);
    let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let multiplier = clamp_multiplier(config.multiplier);
    let changed = (entry.config.multiplier - multiplier).abs() > 0.001
        || (entry.config.flow_scale - config.flow_scale).abs() > 0.001;
    entry.config = LiveConfig {
        multiplier,
        sharpness: config.sharpness.clamp(0.0, 1.0),
        flow_scale: config.flow_scale.clamp(0.25, 1.0),
        hdr_intensity: config.hdr_intensity.clamp(0.0, 1.0),
    };
    if multiplier <= 1.001 || changed {
        entry.ticks.clear();
        entry.target_out_ns = 0;
        entry.next_due_ns = 0;
        entry.burst_mode = false;
        entry.frac_residual = 0.0;
        entry.last_mult = 0.0;
        entry.overload_max_k = 3;
        entry.overload_streak = 0;
        entry.recover_streak = 0;
        entry.bypass_post = false;
        entry.flow_clamp_level = 0;
        entry.flow_overload_streak = 0;
        entry.flow_recover_streak = 0;
        entry.skip_flow_active = false;
        entry.skip_enter_streak = 0;
        entry.skip_exit_streak = 0;
        entry.last_skip_for_refresh = false;
    }
}

pub fn telemetry(handle: i64) -> [f32; 32] {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return [0.0; 32],
    };
    let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    entry.backend.sample_presentations();
    unsafe { entry.backend.poll_readback() };
    let now_ns = shared.epoch.elapsed().as_nanos() as i64;
    decay(&shared, &mut entry, now_ns);
    let capture_fresh = shared.last_capture_at_ns.load(Ordering::Relaxed) > 0
        && now_ns - shared.last_capture_at_ns.load(Ordering::Relaxed) <= 500_000_000;
    let measured = entry.backend.measured_out_fps();
    if measured > 0.0 {
        entry.output_fps = measured;
    } else if entry.submit_fps > 0.5 && capture_fresh {
        entry.output_fps = entry.submit_fps;
    }
    let base_fps = if capture_fresh && entry.capture_times.len() >= 3 {
        let latest = *entry.capture_times.back().unwrap_or(&0);
        let floor = latest - 500_000_000;
        let mut deltas: Vec<i64> = Vec::with_capacity(24);
        let mut previous: Option<i64> = None;
        for stamp in entry.capture_times.iter().rev() {
            if *stamp < floor {
                break;
            }
            if let Some(prev) = previous {
                if prev > *stamp {
                    deltas.push(prev - *stamp);
                }
            }
            previous = Some(*stamp);
        }
        if deltas.len() >= 2 {
            deltas.sort_unstable();
            let median = deltas[deltas.len() / 2];
            if median > 0 {
                (1_000_000_000.0 / median as f32).clamp(0.0, 1000.0)
            } else {
                shared.base_fps()
            }
        } else {
            shared.base_fps()
        }
    } else if capture_fresh {
        shared.base_fps()
    } else {
        0.0
    };
    let requested = clamp_multiplier(entry.config.multiplier);
    let factor = if requested <= 1.001 || !entry.backend.lsfg_ready() {
        1.0
    } else {
        requested
    };
    let (input_width, input_height, output_width, output_height) = entry.backend.dimensions();
    let flow_ms = entry.backend.flow_ms();
    let gd_ms = entry.backend.gd_ms();
    let gen_ms = entry.backend.gen_ms();
    let sharpen_ms = entry.backend.sharpen_ms();
    let total_gpu_ms = entry.backend.gpu_budget_ms();
    let (current_fps, avg_fps, low1_fps) = entry.backend.frame_stats();
    let backend_refresh_ns = entry.backend.refresh_duration_ns();
    let effective_refresh_ms = if shared.measured_refresh_samples.load(Ordering::Relaxed) >= 4 {
        (shared.measured_refresh_ns.load(Ordering::Relaxed).max(0) as f32) / 1_000_000.0
    } else {
        (backend_refresh_ns as f32) / 1_000_000.0
    };
    let backend_refresh_ms = (backend_refresh_ns as f32) / 1_000_000.0;
    [
        base_fps.round(),
        entry.output_fps.round(),
        total_gpu_ms,
        input_width as f32,
        input_height as f32,
        output_width as f32,
        output_height as f32,
        if entry.backend.luma_valid() { 1.0 } else { 0.0 },
        scheduler_state_code(
            entry.capture_valid,
            entry.overload_max_k,
            entry.last_skip_for_refresh,
            requested,
        ),
        entry.backend.frame_signature(),
        flow_ms,
        gen_ms,
        entry.presented_total as f32,
        entry.backend.cache_hits() as f32,
        entry.backend.cache_misses() as f32,
        factor,
        entry.backend.sharpness_push_count() as f32,
        SHARPNESS_WRITES.load(Ordering::Relaxed) as f32,
        current_fps,
        avg_fps,
        low1_fps,
        effective_refresh_ms,
        backend_refresh_ms,
        gd_ms,
        sharpen_ms,
        total_gpu_ms,
        entry.backend.lat_mid_ms(),
        entry.backend.lat_real_ms(),
        if entry.backend.lsfg_ready() { 1.0 } else { 0.0 },
        entry.backend.lsfg_precision_code(),
        entry.backend.lsfg_init_ms(),
        if entry.backend.lsfg_cache_loaded() { 1.0 } else { 0.0 },
    ]
}

pub fn destroy(handle: i64) {
    let shared = {
        let mut guard = registry().lock().unwrap_or_else(|poisoned| poisoned.into_inner());
        guard.entries.remove(&handle)
    };
    if let Some(shared) = shared {
        shared.shutdown.store(true, Ordering::Release);
        let index = handle as usize;
        if index > 0 && index < SHARPNESS_SLOTS {
            LIVE_SHARPNESS[index].store(u32::MAX, Ordering::Relaxed);
            LIVE_HDR[index].store(u32::MAX, Ordering::Relaxed);
        }
        shared.wake_all();
        let thread = shared
            .render_thread
            .lock()
            .unwrap_or_else(|poisoned| poisoned.into_inner())
            .take();
        if let Some(thread) = thread {
            let _ = thread.join();
        }
    }
}

pub fn resize(handle: i64, window: *mut c_void, width: u32, height: u32) -> bool {
    if window.is_null() {
        return false;
    }
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => {
            unsafe { release_window(window) };
            return false;
        }
    };
    let mut entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    entry
        .backend
        .resize(window, width.max(1), height.max(1))
        .is_ok()
}

static LAST_PRESENT_MS: AtomicU64 = AtomicU64::new(0);

pub fn mark_present() {
    let mut now = Timespec {
        tv_sec: 0,
        tv_nsec: 0,
    };
    let stored = unsafe { clock_gettime(7, &mut now) } == 0;
    let millis = if stored {
        now.tv_sec as u64 * 1000 + now.tv_nsec as u64 / 1_000_000
    } else {
        0
    };
    LAST_PRESENT_MS.store(millis, Ordering::Relaxed);
}

pub fn last_present_ms() -> u64 {
    LAST_PRESENT_MS.load(Ordering::Relaxed)
}

pub fn surface_state(handle: i64) -> (u32, u32, u32) {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return (0, 0, 0),
    };
    let entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    entry.backend.surface_state()
}

pub fn pacing_info(handle: i64) -> (u64, bool) {
    let shared = match lookup(handle) {
        Some(shared) => shared,
        None => return (0, false),
    };
    let entry = shared.entry.lock().unwrap_or_else(|poisoned| poisoned.into_inner());
    let refresh = effective_refresh_ns(&shared, entry.backend.refresh_duration_ns());
    (
        refresh,
        entry.backend.google_display_timing(),
    )
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn overload_cap_protects_saturated_gpus() {
        assert_eq!(overload_cap_k(3, 1.4, 2.2, 2.2, 1.0, 11.1, 30.0, 33.3), 3);
        assert_eq!(overload_cap_k(3, 0.0, 0.0, 3.81, 2.75, 8.35, 0.0, 33.3), 3);
        assert_eq!(overload_cap_k(3, 2.49, 3.72, 1.93, 1.08, 8.35, 36.0, 27.8), 3);
        assert_eq!(overload_cap_k(2, 1.49, 2.18, 0.73, 0.58, 8.33, 60.0, 16.7), 2);
        assert_eq!(overload_cap_k(2, 17.55, 20.0, 3.87, 2.16, 16.1, 31.0, 32.3), 1);
        assert_eq!(overload_cap_k(2, 0.0, 0.0, 0.0, 12.47, 15.6, 32.0, 31.2), 1);
        assert_eq!(overload_cap_k(3, 13.4, 10.0, 8.9, 2.2, 23.8, 14.0, 71.4), 1);
        assert_eq!(overload_cap_k(3, 6.0, 6.0, 7.5, 3.0, 11.1, 28.0, 35.7), 2);
        assert_eq!(overload_cap_k(2, 4.0, 4.0, 10.0, 5.0, 11.1, 25.0, 40.0), 1);
        assert_eq!(overload_cap_k(1, 20.0, 20.0, 20.0, 10.0, 16.6, 12.0, 83.3), 1);
    }

    #[test]
    fn skip_flow_triggers_near_display_refresh() {
        assert!(should_skip_flow_analysis(2.0, 8_400_000, 8_333_333, 5));
        assert!(!should_skip_flow_analysis(3.0, 33_333_333, 8_333_333, 5));
        assert!(!should_skip_flow_analysis(2.0, 8_400_000, 8_333_333, 2));
    }

    #[test]
    fn effective_refresh_snaps_stable_rates_and_rejects_mixed_vsync() {
        assert_eq!(resolve_stable_refresh_ns(0, &[]), 8_333_333);
        let steady_60 = [16_667u32; 16];
        assert_eq!(resolve_stable_refresh_ns(8_333_333, &steady_60), 16_666_667);
        let steady_120 = [8_333u32; 16];
        assert_eq!(resolve_stable_refresh_ns(16_666_667, &steady_120), 8_333_333);
        let mixed_60_120 = [
            8_333u32, 16_667, 8_333, 16_667, 8_333, 16_667, 8_333, 16_667,
            8_333, 16_667, 8_333, 16_667, 8_333, 16_667, 8_333, 16_667,
        ];
        assert_eq!(resolve_stable_refresh_ns(8_333_333, &mixed_60_120), 8_333_333);
        let short_60 = [16_667u32; 6];
        assert_eq!(resolve_stable_refresh_ns(8_333_333, &short_60), 8_333_333);
    }

    #[test]
    fn retain_pending_real_ticks_drops_overwritten_history_slot() {
        let mut ticks = VecDeque::new();
        ticks.push_back(PendingTick {
            t: 0.5,
            desired_ns: 100,
            real_pass: false,
            history_slot: 0,
        });
        ticks.push_back(PendingTick {
            t: 1.0,
            desired_ns: 110,
            real_pass: true,
            history_slot: 0,
        });
        ticks.push_back(PendingTick {
            t: 1.0,
            desired_ns: 120,
            real_pass: true,
            history_slot: 1,
        });
        ticks.push_back(PendingTick {
            t: 1.0,
            desired_ns: 130,
            real_pass: true,
            history_slot: 0,
        });
        retain_pending_real_ticks(&mut ticks, 0, 90);
        assert_eq!(ticks.len(), 1);
        assert_eq!(ticks[0].history_slot, 0);
        assert_eq!(ticks[0].desired_ns, 130);
    }

    #[test]
    fn post_process_bypass_and_flow_scale_clamp_protect_mid_gpus() {
        assert!(!should_bypass_post(3, 1.76, 3.70, 8.35, false));
        assert!(should_bypass_post(2, 6.27, 11.02, 8.30, false));
        assert!(should_bypass_post(1, 5.50, 5.50, 16.67, false));
        assert!(should_bypass_post(3, 9.37, 9.37, 8.30, false));
        assert!(should_bypass_post(2, 2.0, 2.0, 8.30, true));
        assert!(!should_bypass_post(3, 2.0, 2.0, 8.30, true));
        assert_eq!(effective_flow_scale(1.0, 0), 1.0);
        assert_eq!(effective_flow_scale(1.0, 1), 0.35);
        assert_eq!(effective_flow_scale(0.35, 1), 0.35);
        assert_eq!(effective_flow_scale(1.0, 2), 0.25);
        assert_eq!(effective_flow_scale(0.35, 2), 0.25);
        assert_eq!(effective_flow_scale(0.50, 0), 0.50);
    }

    #[test]
    fn skip_flow_hysteresis_and_budget_thresholds_prevent_flapping() {
        let mut enter = 0u8;
        let mut exit = 0u8;
        let mut skipping = false;
        for _ in 0..3 {
            skipping = update_skip_flow_hysteresis(skipping, &mut enter, &mut exit, 2.0, 12_000_000, 8_333_333, 5);
            assert!(!skipping);
        }
        skipping = update_skip_flow_hysteresis(skipping, &mut enter, &mut exit, 2.0, 12_000_000, 8_333_333, 5);
        assert!(skipping);
        for _ in 0..6 {
            skipping = update_skip_flow_hysteresis(skipping, &mut enter, &mut exit, 2.0, 14_000_000, 8_333_333, 5);
            assert!(skipping);
        }
        for _ in 0..3 {
            skipping = update_skip_flow_hysteresis(skipping, &mut enter, &mut exit, 2.0, 16_000_000, 8_333_333, 5);
            assert!(skipping);
        }
        skipping = update_skip_flow_hysteresis(skipping, &mut enter, &mut exit, 2.0, 16_000_000, 8_333_333, 5);
        assert!(!skipping);
        assert!(!update_skip_flow_hysteresis(true, &mut enter, &mut exit, 2.0, 12_000_000, 8_333_333, 2));
        let (c1_60, c2_60) = flow_clamp_thresholds_ms(16_666_667);
        assert!((c1_60 - 9.5).abs() < 0.01);
        assert!((c2_60 - 11.0).abs() < 0.01);
        let (c1_30, c2_30) = flow_clamp_thresholds_ms(33_333_333);
        assert!((c1_30 - 14.0).abs() < 0.01);
        assert!((c2_30 - 16.0).abs() < 0.01);
    }

    #[test]
    fn burst_interval_filter_and_scheduler_state_code() {
        assert!(!is_valid_capture_interval(5_000_000, 8_333_333));
        assert!(is_valid_capture_interval(8_333_333, 8_333_333));
        assert!(is_valid_capture_interval(16_666_667, 8_333_333));
        assert!(!is_valid_capture_interval(10_000_000, 16_666_667));
        assert!(is_valid_capture_interval(16_666_667, 16_666_667));
        assert!(!is_valid_capture_interval(120_000_000, 16_666_667));
        assert_eq!(scheduler_state_code(false, 1, true, 2.0), 0.0);
        assert_eq!(scheduler_state_code(true, 1, true, 1.0), 0.0);
        assert_eq!(scheduler_state_code(true, 1, false, 2.0), 2.0);
        assert_eq!(scheduler_state_code(true, 1, true, 2.0), 2.0);
        assert_eq!(scheduler_state_code(true, 2, true, 2.0), 1.0);
        assert_eq!(scheduler_state_code(true, 3, false, 2.0), 0.0);
    }
}
