use std::env;
use std::fs;
use std::path::{Path, PathBuf};
use std::process::Command;

const SHADERS: [&str; 11] = [
    "fullscreen.vert",
    "present.vert",
    "copy.frag",
    "rcas_present.frag",
    "lsfg_mip_tail.comp",
    "lsfg_mip0.comp",
    "vk11_pyr_init.comp",
    "vk11_pyr_down.comp",
    "vk11_flow_est.comp",
    "vk11_flow_smooth.comp",
    "vk11_synthesize.comp",
];

const DXBC_SPV_SOURCES: [&str; 45] = [
    "dxbc/dxbc_container.cpp",
    "dxbc/dxbc_converter.cpp",
    "dxbc/dxbc_disasm.cpp",
    "dxbc/dxbc_interface.cpp",
    "dxbc/dxbc_io_map.cpp",
    "dxbc/dxbc_parser.cpp",
    "dxbc/dxbc_registers.cpp",
    "dxbc/dxbc_resources.cpp",
    "dxbc/dxbc_signature.cpp",
    "dxbc/dxbc_types.cpp",
    "ir/ir.cpp",
    "ir/ir_builder.cpp",
    "ir/ir_disasm.cpp",
    "ir/ir_divergence.cpp",
    "ir/ir_dominance.cpp",
    "ir/ir_legalize.cpp",
    "ir/ir_serialize.cpp",
    "ir/ir_utils.cpp",
    "ir/passes/ir_pass_arithmetic.cpp",
    "ir/passes/ir_pass_buffer_indexing.cpp",
    "ir/passes/ir_pass_buffer_kind.cpp",
    "ir/passes/ir_pass_cfg_cleanup.cpp",
    "ir/passes/ir_pass_cfg_convert.cpp",
    "ir/passes/ir_pass_conditions.cpp",
    "ir/passes/ir_pass_cse.cpp",
    "ir/passes/ir_pass_derivative.cpp",
    "ir/passes/ir_pass_descriptor_indexing.cpp",
    "ir/passes/ir_pass_eval.cpp",
    "ir/passes/ir_pass_function.cpp",
    "ir/passes/ir_pass_lower_consume.cpp",
    "ir/passes/ir_pass_lower_io.cpp",
    "ir/passes/ir_pass_lower_min16.cpp",
    "ir/passes/ir_pass_propagate_resource_types.cpp",
    "ir/passes/ir_pass_propagate_types.cpp",
    "ir/passes/ir_pass_remove_unused.cpp",
    "ir/passes/ir_pass_scalarize.cpp",
    "ir/passes/ir_pass_scratch.cpp",
    "ir/passes/ir_pass_ssa.cpp",
    "ir/passes/ir_pass_sync.cpp",
    "spirv/spirv_builder.cpp",
    "spirv/spirv_mapping.cpp",
    "util/util_float16.cpp",
    "util/util_log.cpp",
    "util/util_md5.cpp",
    "util/util_swizzle.cpp",
];

fn build_dxbc_translator(manifest: &Path) {
    let root = manifest.join("third_party").join("dxbc_spirv");
    let mut build = cc::Build::new();
    build
        .cpp(true)
        .std("c++17")
        .warnings(false)
        .define("DXBC_SPV_ENABLE_SM5", None)
        .define("DXBC_SPV_ENABLE_SPIRV", None)
        .include(&root)
        .include(root.join("submodules").join("spirv_headers").join("include"))
        .flag_if_supported("-fno-exceptions")
        .flag_if_supported("-fno-rtti")
        .flag_if_supported("-Wno-c++20-extensions");
    if env::var("CARGO_CFG_TARGET_OS").as_deref() == Ok("android") {
        build.cpp_link_stdlib("c++_static");
        build.cpp_link_stdlib_static(true);
        println!("cargo:rustc-link-lib=static:-bundle=c++abi");
    }
    for source in DXBC_SPV_SOURCES {
        build.file(root.join(source));
    }
    build.file(root.join("shim.cpp"));
    println!("cargo:rerun-if-changed={}", root.display());
    build.compile("dxbc_spv_shim");
}

fn main() {
    let manifest = PathBuf::from(env::var("CARGO_MANIFEST_DIR").unwrap());
    let out_dir = PathBuf::from(env::var("OUT_DIR").unwrap());
    let shader_dir = manifest.join("shaders");
    let fallback_dir = manifest.join("src").join("shaders");
    let glslc = find_glslc();
    for shader in SHADERS {
        let source = shader_dir.join(shader);
        let target = out_dir.join(format!("{shader}.spv"));
        println!("cargo:rerun-if-changed={}", source.display());
        let mut compiled = false;
        if let Some(tool) = glslc.as_ref() {
            let target_env = if shader.starts_with("vk11_") {
                "--target-env=vulkan1.0"
            } else {
                "--target-env=vulkan1.1"
            };
            compiled = Command::new(tool)
                .arg(target_env)
                .arg("-O")
                .arg(&source)
                .arg("-o")
                .arg(&target)
                .status()
                .map(|status| status.success())
                .unwrap_or(false);
        }
        if !compiled {
            let fallback = fallback_dir.join(format!("{shader}.spv"));
            println!("cargo:rerun-if-changed={}", fallback.display());
            fs::copy(&fallback, &target).unwrap_or_else(|error| {
                panic!(
                    "missing glslc and no precompiled shader for {}: {}",
                    shader, error
                )
            });
        }
        if !target.exists() {
            panic!("shader compilation produced no output for {shader}");
        }
    }
    build_dxbc_translator(&manifest);
    println!("cargo:rerun-if-changed=build.rs");
}

fn find_glslc() -> Option<PathBuf> {
    let executable = if cfg!(target_os = "windows") {
        "glslc.exe"
    } else {
        "glslc"
    };
    let host = if cfg!(target_os = "windows") {
        "windows-x86_64"
    } else if cfg!(target_os = "macos") {
        "darwin-x86_64"
    } else {
        "linux-x86_64"
    };
    for key in ["ANDROID_NDK_HOME", "ANDROID_NDK_ROOT", "ANDROID_NDK"] {
        if let Ok(root) = env::var(key) {
            let candidate = Path::new(&root)
                .join("shader-tools")
                .join(host)
                .join(executable);
            if candidate.exists() {
                return Some(candidate);
            }
        }
    }
    if let Ok(sdk) = env::var("ANDROID_HOME").or_else(|_| env::var("ANDROID_SDK_ROOT")) {
        let ndk_root = Path::new(&sdk).join("ndk");
        if let Ok(entries) = fs::read_dir(&ndk_root) {
            let mut versions: Vec<PathBuf> = entries.filter_map(|entry| entry.ok()).map(|entry| entry.path()).collect();
            versions.sort();
            versions.reverse();
            for version in versions {
                let candidate = version.join("shader-tools").join(host).join(executable);
                if candidate.exists() {
                    return Some(candidate);
                }
            }
        }
    }
    if let Ok(path) = env::var("PATH") {
        for entry in env::split_paths(&path) {
            let candidate = entry.join(executable);
            if candidate.exists() {
                return Some(candidate);
            }
        }
    }
    None
}
