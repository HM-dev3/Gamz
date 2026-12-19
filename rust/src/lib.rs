mod adb_pairing;
#[cfg(target_os = "android")]
mod compositor;
pub mod lsfg_pe;
#[cfg(target_os = "android")]
mod lsfg_runner;
#[cfg(target_os = "android")]
mod vk11_flow_runner;
#[cfg(target_os = "android")]
mod vulkan_compositor;

use jni::objects::{JByteArray, JObject, JString};
use jni::sys::{jbyteArray, jfloatArray, jint, jlong, jstring};
use jni::JNIEnv;

#[cfg(target_os = "android")]
fn log_info(env: &mut JNIEnv<'_>, message: &str) {
    let tag = match env.new_string("GameZNative") {
        Ok(value) => value,
        Err(_) => return,
    };
    let text = match env.new_string(message) {
        Ok(value) => value,
        Err(_) => return,
    };
    if let Ok(class) = env.find_class("android/util/Log") {
        let _ = env.call_static_method(
            class,
            "i",
            "(Ljava/lang/String;Ljava/lang/String;)I",
            &[
                jni::objects::JValue::Object(&tag),
                jni::objects::JValue::Object(&text),
            ],
        );
    }
}

fn to_jbyte_array(env: &mut JNIEnv<'_>, payload: Option<Vec<u8>>) -> jbyteArray {
    let bytes = payload.unwrap_or_default();
    match env.byte_array_from_slice(&bytes) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_createSpake2ClientMessage<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    pairing_code: JString<'local>,
    exported_keying_material: JByteArray<'local>,
) -> jbyteArray {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let code: String = env.get_string(&pairing_code).ok()?.into();
        let exporter = env.convert_byte_array(&exported_keying_material).ok()?;
        adb_pairing::create_client_message(code.as_bytes(), &exporter)
    }))
    .ok()
    .flatten();
    to_jbyte_array(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_finalizeSpake2AndEncryptPeerInfo<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    server_spake2_message: JByteArray<'local>,
    rsa_public_key_payload: JByteArray<'local>,
) -> jbyteArray {
    let mut failure: Option<&'static str> = None;
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let server_message = match env.convert_byte_array(&server_spake2_message) {
            Ok(value) => value,
            Err(_) => {
                failure = Some("server_array");
                return None;
            }
        };
        let public_key = match env.convert_byte_array(&rsa_public_key_payload) {
            Ok(value) => value,
            Err(_) => {
                failure = Some("key_array");
                return None;
            }
        };
        match adb_pairing::finalize_and_encrypt_detailed(&server_message, &public_key) {
            Ok(value) => Some(value),
            Err(reason) => {
                failure = Some(reason);
                None
            }
        }
    }))
    .ok()
    .flatten();
    #[cfg(target_os = "android")]
    if result.is_none() {
        let _ = env.exception_clear();
        log_info(
            &mut env,
            &format!("pairing finalize failed reason={}", failure.unwrap_or("panic")),
        );
    }
    to_jbyte_array(&mut env, result)
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_decryptPeerInfo<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    encrypted_peer_info: JByteArray<'local>,
) -> jbyteArray {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let encrypted = env.convert_byte_array(&encrypted_peer_info).ok()?;
        adb_pairing::decrypt_peer_info(&encrypted)
    }))
    .ok()
    .flatten();
    to_jbyte_array(&mut env, result)
}

#[cfg(target_os = "android")]
fn create_compositor_impl<'local>(
    env: &mut JNIEnv<'local>,
    surface: JObject<'local>,
    width: jint,
    height: jint,
    shader_dir: JString<'local>,
    cache_path: JString<'local>,
) -> jlong {
    let window = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| unsafe {
        compositor::window_from_surface(env.get_raw(), surface.as_raw())
    }))
    .unwrap_or(std::ptr::null_mut());
    if window.is_null() {
        return 0;
    }
    let shader_dir: String = env
        .get_string(&shader_dir)
        .map(|value| value.into())
        .unwrap_or_default();
    let cache_path: String = env
        .get_string(&cache_path)
        .map(|value| value.into())
        .unwrap_or_default();
    let handle = compositor::init(window, width, height, &shader_dir, &cache_path);
    if handle == 0 {
        log_info(env, "compositor init failed");
    } else {
        let (transform, surface_width, surface_height) = compositor::surface_state(handle);
        let (refresh_ns, display_timing) = compositor::pacing_info(handle);
        log_info(
            env,
            &format!(
                "compositor ready backend=vulkan transform={transform} surface={surface_width}x{surface_height} displayTiming={display_timing} refreshNs={refresh_ns}"
            ),
        );
    }
    handle
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeInitCompositor<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    surface: JObject<'local>,
    width: jint,
    height: jint,
    shader_dir: JString<'local>,
    cache_path: JString<'local>,
) -> jlong {
    #[cfg(target_os = "android")]
    {
        create_compositor_impl(&mut env, surface, width, height, shader_dir, cache_path)
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (&mut env, &_this, &surface, width, height, &shader_dir, &cache_path);
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeCreateCompositor<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    surface: JObject<'local>,
    width: jint,
    height: jint,
    shader_dir: JString<'local>,
    cache_path: JString<'local>,
) -> jlong {
    #[cfg(target_os = "android")]
    {
        create_compositor_impl(&mut env, surface, width, height, shader_dir, cache_path)
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (&mut env, &_this, &surface, width, height, &shader_dir, &cache_path);
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeSubmitHardwareBuffer<'local>(
    env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    buffer: JObject<'local>,
    timestamp_ns: jlong,
    token: jlong,
) {
    #[cfg(target_os = "android")]
    {
        let native = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| unsafe {
            compositor::hardware_buffer_from_java(env.get_raw(), buffer.as_raw())
        }))
        .unwrap_or(std::ptr::null_mut());
        if !native.is_null() {
            compositor::submit(handle, native, timestamp_ns, token);
        }
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (&env, &_this, handle, &buffer, timestamp_ns, token);
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeCompletedCopyToken<'local>(
    _env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
) -> jlong {
    #[cfg(target_os = "android")]
    {
        compositor::completed_copy_token(handle)
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = handle;
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeUpdateLiveConfig<'local>(
    _env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    multiplier: jni::sys::jfloat,
    sharpness: jni::sys::jfloat,
    flow_scale: jni::sys::jfloat,
    hdr_intensity: jni::sys::jfloat,
) {
    #[cfg(target_os = "android")]
    {
        compositor::update(
            handle,
            compositor::LiveConfig {
                multiplier: compositor::clamp_multiplier(multiplier),
                sharpness: sharpness.clamp(0.0, 1.0),
                flow_scale: flow_scale.clamp(0.25, 1.0),
                hdr_intensity: hdr_intensity.clamp(0.0, 1.0),
            },
        );
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (
            &_env,
            &_this,
            handle,
            multiplier,
            sharpness,
            flow_scale,
            hdr_intensity,
        );
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeSetHdrVibrance<'local>(
    _env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    enabled: jni::sys::jboolean,
    intensity: jni::sys::jfloat,
) {
    #[cfg(target_os = "android")]
    {
        compositor::set_hdr_vibrance(handle, enabled != 0, intensity);
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (handle, enabled, intensity);
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeSetSharpness<'local>(
    _env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    sharpness: jni::sys::jfloat,
) {
    #[cfg(target_os = "android")]
    {
        compositor::set_sharpness(handle, sharpness);
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (handle, sharpness);
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeSetPaused<'local>(
    _env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    paused: jni::sys::jboolean,
) {
    #[cfg(target_os = "android")]
    {
        compositor::set_paused(handle, paused != 0);
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (handle, paused);
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativePauseSurface<'local>(
    _env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
) {
    #[cfg(target_os = "android")]
    {
        compositor::pause_surface(handle);
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = handle;
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeResumeSurface<'local>(
    env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    surface: JObject<'local>,
    width: jint,
    height: jint,
) -> jni::sys::jboolean {
    #[cfg(target_os = "android")]
    {
        let window = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| unsafe {
            compositor::window_from_surface(env.get_raw(), surface.as_raw())
        }))
        .unwrap_or(std::ptr::null_mut());
        if window.is_null() {
            return 0;
        }
        if compositor::resume_surface(
            handle,
            window,
            width.max(1) as u32,
            height.max(1) as u32,
        ) {
            1
        } else {
            0
        }
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (&env, handle, &surface, width, height);
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeResizeCompositor<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    surface: JObject<'local>,
    width: jint,
    height: jint,
) -> jni::sys::jboolean {
    #[cfg(target_os = "android")]
    {
        let window = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| unsafe {
            compositor::window_from_surface(env.get_raw(), surface.as_raw())
        }))
        .unwrap_or(std::ptr::null_mut());
        if window.is_null() {
            return 0;
        }
        let resized = compositor::resize(
            handle,
            window,
            width.max(1) as u32,
            height.max(1) as u32,
        );
        log_info(
            &mut env,
            &format!(
                "compositor resize {}x{} ok={resized}",
                width.max(1),
                height.max(1)
            ),
        );
        if resized { 1 } else { 0 }
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = (&mut env, handle, &surface, width, height);
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeGetLastPresentMs(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
    handle: jlong,
) -> jlong {
    #[cfg(target_os = "android")]
    {
        let _ = handle;
        compositor::last_present_ms() as jlong
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = handle;
        0
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeGetTelemetry<'local>(
    env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
) -> jfloatArray {
    #[cfg(target_os = "android")]
    let values = compositor::telemetry(handle);
    #[cfg(not(target_os = "android"))]
    let values = {
        let _ = handle;
        [0.0f32; 32]
    };
    match env.new_float_array(values.len() as i32) {
        Ok(array) => {
            let _ = env.set_float_array_region(&array, 0, &values);
            array.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeGetFrameIntervals<'local>(
    env: JNIEnv<'local>,
    _this: JObject<'local>,
    handle: jlong,
    max_samples: jint,
) -> jfloatArray {
    #[cfg(target_os = "android")]
    let values = compositor::frame_intervals(handle, max_samples.max(1) as u32);
    #[cfg(not(target_os = "android"))]
    let values = {
        let _ = (handle, max_samples);
        Vec::new()
    };
    match env.new_float_array(values.len() as i32) {
        Ok(array) => {
            if !values.is_empty() {
                let _ = env.set_float_array_region(&array, 0, &values);
            }
            array.into_raw()
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeGetGpuInfo<'local>(
    env: JNIEnv<'local>,
    _this: JObject<'local>,
    width: jint,
    height: jint,
) -> jstring {
    #[cfg(target_os = "android")]
    let report = vulkan_compositor::gpu_info(width.max(1) as u32, height.max(1) as u32);
    #[cfg(not(target_os = "android"))]
    let report = {
        let _ = (width, height);
        "0|unknown|0.35|mid".to_string()
    };
    match env.new_string(report) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeGetDeviceReport<'local>(
    env: JNIEnv<'local>,
    _this: JObject<'local>,
) -> jstring {
    #[cfg(target_os = "android")]
    let report = vulkan_compositor::runtime_report();
    #[cfg(not(target_os = "android"))]
    let report = String::new();
    match env.new_string(report) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeImportLosslessDll<'local>(
    mut env: JNIEnv<'local>,
    _this: JObject<'local>,
    dll_path: JString<'local>,
    out_dir: JString<'local>,
) -> jstring {
    let result = std::panic::catch_unwind(std::panic::AssertUnwindSafe(|| {
        let dll: String = env.get_string(&dll_path).ok()?.into();
        let out: String = env.get_string(&out_dir).ok()?.into();
        Some(lsfg_pe::import_lossless_dll(&dll, &out))
    }))
    .ok()
    .flatten()
    .unwrap_or_else(|| {
        "{\"ok\":false,\"code\":\"JNI\",\"error\":\"invalid import arguments\"}".to_string()
    });
    match env.new_string(result) {
        Ok(value) => value.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_dev_obsidian_frameforge_nativebridge_NativeProbe_nativeDestroyCompositor(
    _env: JNIEnv<'_>,
    _this: JObject<'_>,
    handle: jlong,
) {
    #[cfg(target_os = "android")]
    {
        compositor::destroy(handle);
    }
    #[cfg(not(target_os = "android"))]
    {
        let _ = handle;
    }
}
