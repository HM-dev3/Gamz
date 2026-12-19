use std::collections::BTreeMap;
use std::collections::HashMap;
use std::fs;
use std::path::{Path, PathBuf};
use std::time::Instant;

pub const SHADER_NAMES: [&str; 26] = [
    "mipmaps",
    "generate",
    "alpha0",
    "alpha1",
    "alpha2",
    "alpha3",
    "beta0",
    "beta1",
    "beta2",
    "beta3",
    "beta4",
    "gamma0",
    "gamma1",
    "gamma2",
    "gamma3",
    "gamma4",
    "delta0",
    "delta1",
    "delta2",
    "delta3",
    "delta4",
    "delta5",
    "delta6",
    "delta7",
    "delta8",
    "delta9",
];

pub const PERFORMANCE_BASE_IDS: [u32; 26] = [
    255, 256, 290, 291, 292, 293, 298, 299, 300, 301, 302, 280, 282, 283, 284, 285, 280, 286, 287,
    288, 289, 281, 294, 295, 296, 297,
];

const SHARED_IDS: [u32; 2] = [255, 256];
const SPIRV_MAGIC: u32 = 0x0723_0203;
const DXBC_MAGIC: &[u8; 4] = b"DXBC";
const RT_RCDATA: u32 = 10;

extern "C" {
    fn gamez_dxbc_to_spirv(
        data: *const u8,
        size: usize,
        enable_fp16: std::os::raw::c_int,
        out_data: *mut *mut u8,
        out_size: *mut usize,
    ) -> std::os::raw::c_int;
    fn gamez_dxbc_free(data: *mut u8);
}

struct Section {
    virtual_address: u32,
    virtual_size: u32,
    raw_size: u32,
    raw_pointer: u32,
}

struct PeResources<'a> {
    data: &'a [u8],
    sections: Vec<Section>,
    resource_rva: u32,
}

fn read_u16(data: &[u8], offset: usize) -> Option<u16> {
    let bytes = data.get(offset..offset.checked_add(2)?)?;
    Some(u16::from_le_bytes([bytes[0], bytes[1]]))
}

fn read_u32(data: &[u8], offset: usize) -> Option<u32> {
    let bytes = data.get(offset..offset.checked_add(4)?)?;
    Some(u32::from_le_bytes([bytes[0], bytes[1], bytes[2], bytes[3]]))
}

impl<'a> PeResources<'a> {
    fn parse(data: &'a [u8]) -> Result<Self, String> {
        if data.len() < 0x40 || read_u16(data, 0) != Some(0x5a4d) {
            return Err("not a PE file: missing MZ header".to_string());
        }
        let pe_offset = read_u32(data, 0x3c).ok_or("truncated DOS header")? as usize;
        if data.get(pe_offset..pe_offset + 4) != Some(b"PE\0\0") {
            return Err("not a PE file: missing PE signature".to_string());
        }
        let section_count = read_u16(data, pe_offset + 6).ok_or("truncated PE header")? as usize;
        let optional_size =
            read_u16(data, pe_offset + 20).ok_or("truncated optional header")? as usize;
        let optional_offset = pe_offset + 24;
        let magic = read_u16(data, optional_offset).ok_or("missing optional header")?;
        let (data_dir_offset, section_table_relative) = match magic {
            0x10b => (96usize, 96usize),
            0x20b => (112usize, 112usize),
            _ => return Err(format!("unsupported PE optional header magic {magic:#x}")),
        };
        let dir_count_offset = optional_offset
            + if magic == 0x20b { 108 } else { 92 };
        let directory_count =
            read_u32(data, dir_count_offset).ok_or("truncated optional header")? as usize;
        if directory_count < 3 {
            return Err("PE has no resource data directory".to_string());
        }
        let resource_entry = optional_offset + data_dir_offset + 2 * 8;
        let resource_rva =
            read_u32(data, resource_entry).ok_or("truncated resource directory entry")?;
        let resource_size =
            read_u32(data, resource_entry + 4).ok_or("truncated resource directory entry")?;
        if resource_rva == 0 || resource_size == 0 {
            return Err("PE resource directory is empty".to_string());
        }
        let section_table = optional_offset + optional_size;
        if section_table < optional_offset + section_table_relative {
            return Err("invalid PE optional header size".to_string());
        }
        if section_table
            .checked_add(section_count.saturating_mul(40))
            .map_or(true, |end| end > data.len())
        {
            return Err("truncated PE section table".to_string());
        }
        let mut sections = Vec::with_capacity(section_count);
        for index in 0..section_count {
            let base = section_table + index * 40;
            sections.push(Section {
                virtual_size: read_u32(data, base + 8).unwrap_or(0),
                virtual_address: read_u32(data, base + 12).unwrap_or(0),
                raw_size: read_u32(data, base + 16).unwrap_or(0),
                raw_pointer: read_u32(data, base + 20).unwrap_or(0),
            });
        }
        let pe = Self {
            data,
            sections,
            resource_rva,
        };
        pe.rva_to_offset(resource_rva)
            .ok_or_else(|| "PE resource directory is not mapped by any section".to_string())?;
        Ok(pe)
    }

    fn rva_to_offset(&self, rva: u32) -> Option<usize> {
        for section in &self.sections {
            let span = section.virtual_size.max(section.raw_size);
            if rva >= section.virtual_address
                && rva < section.virtual_address.checked_add(span)?
            {
                let delta = rva - section.virtual_address;
                if delta >= section.raw_size {
                    return None;
                }
                let offset = (section.raw_pointer as usize).checked_add(delta as usize)?;
                if offset < self.data.len() {
                    return Some(offset);
                }
            }
        }
        None
    }

    fn resource_offset(&self, relative: u32) -> Option<usize> {
        self.rva_to_offset(self.resource_rva.checked_add(relative)?)
    }

    fn read_resources(&self) -> Result<BTreeMap<u32, &'a [u8]>, String> {
        let mut output = BTreeMap::new();
        let root = self
            .resource_offset(0)
            .ok_or_else(|| "resource root is outside the file".to_string())?;
        let type_entries = self.directory_entries(root)?;
        for (type_name, type_child_raw) in type_entries {
            let Some(type_id) = type_name else {
                continue;
            };
            if type_id != RT_RCDATA || type_child_raw & 0x8000_0000 == 0 {
                continue;
            }
            let type_dir = (type_child_raw & 0x7fff_ffff) as usize;
            let name_entries = self.directory_entries(root + type_dir)?;
            for (name, name_child_raw) in name_entries {
                let Some(resource_id) = name else {
                    continue;
                };
                if name_child_raw & 0x8000_0000 == 0 {
                    continue;
                }
                let name_dir = (name_child_raw & 0x7fff_ffff) as usize;
                let language_entries = self.directory_entries(root + name_dir)?;
                for (_, language_child) in language_entries {
                    if language_child & 0x8000_0000 != 0 {
                        continue;
                    }
                    let entry = self.resource_offset(language_child).ok_or_else(|| {
                        format!("resource entry {resource_id} is outside the file")
                    })?;
                    let data_rva = read_u32(self.data, entry)
                        .ok_or_else(|| "truncated resource data entry".to_string())?;
                    let size = read_u32(self.data, entry + 4)
                        .ok_or_else(|| "truncated resource data entry".to_string())?
                        as usize;
                    let data_offset = self
                        .rva_to_offset(data_rva)
                        .ok_or_else(|| format!("resource {resource_id} data is unmapped"))?;
                    let end = data_offset
                        .checked_add(size)
                        .ok_or_else(|| format!("resource {resource_id} size overflow"))?;
                    let bytes = self.data.get(data_offset..end).ok_or_else(|| {
                        format!("resource {resource_id} data extends past the file")
                    })?;
                    output.entry(resource_id).or_insert(bytes);
                }
            }
        }
        Ok(output)
    }

    fn directory_entries(
        &self,
        directory_offset: usize,
    ) -> Result<Vec<(Option<u32>, u32)>, String> {
        let named = read_u16(self.data, directory_offset + 12)
            .ok_or_else(|| "truncated resource directory".to_string())? as usize;
        let numeric = read_u16(self.data, directory_offset + 14)
            .ok_or_else(|| "truncated resource directory".to_string())? as usize;
        let count = named
            .checked_add(numeric)
            .ok_or_else(|| "resource entry count overflow".to_string())?;
        let entries_offset = directory_offset + 16;
        self.data
            .get(entries_offset..entries_offset + count.saturating_mul(8))
            .ok_or_else(|| "truncated resource directory entries".to_string())?;
        let mut entries = Vec::with_capacity(count);
        for index in 0..count {
            let base = entries_offset + index * 8;
            let name_raw = read_u32(self.data, base).unwrap_or(0);
            let child_raw = read_u32(self.data, base + 4).unwrap_or(0);
            let name = if name_raw & 0x8000_0000 == 0 {
                Some(name_raw)
            } else {
                None
            };
            entries.push((name, child_raw));
        }
        Ok(entries)
    }
}

fn is_spirv(bytes: &[u8]) -> bool {
    bytes.len() >= 20
        && bytes.len() % 4 == 0
        && read_u32(bytes, 0) == Some(SPIRV_MAGIC)
}

fn patch_beta4_tile(bytes: &mut [u8]) -> bool {
    if bytes.len() < 20 || bytes.len() % 4 != 0 || !is_spirv(bytes) {
        return false;
    }
    let mut words: Vec<u32> = bytes
        .chunks_exact(4)
        .map(|chunk| u32::from_le_bytes([chunk[0], chunk[1], chunk[2], chunk[3]]))
        .collect();
    let mut barriers = 0usize;
    let mut local_size_index: Option<usize> = None;
    let mut pc = 5usize;
    while pc + 1 < words.len() {
        let word_count = (words[pc] >> 16) as usize;
        let opcode = words[pc] & 0xffff;
        if word_count == 0 || pc + word_count > words.len() {
            return false;
        }
        if opcode == 224 {
            barriers += 1;
        }
        if opcode == 16 && word_count == 6 && words[pc + 2] == 17 {
            local_size_index = Some(pc);
        }
        pc += word_count;
    }
    if barriers != 5 {
        return false;
    }
    let Some(index) = local_size_index else {
        return false;
    };
    if words[index + 3] == 16 && words[index + 4] == 16 && words[index + 5] == 1 {
        return true;
    }
    if words[index + 3] != 32 || words[index + 4] != 32 || words[index + 5] != 1 {
        return false;
    }
    words[index + 3] = 16;
    words[index + 4] = 16;
    for (chunk, word) in bytes.chunks_exact_mut(4).zip(words.iter()) {
        chunk.copy_from_slice(&word.to_le_bytes());
    }
    true
}

fn patch_local_size(bytes: &mut [u8], from: (u32, u32), to: (u32, u32)) -> bool {
    if bytes.len() < 20 || bytes.len() % 4 != 0 || !is_spirv(bytes) {
        return false;
    }
    let mut words: Vec<u32> = bytes
        .chunks_exact(4)
        .map(|chunk| u32::from_le_bytes([chunk[0], chunk[1], chunk[2], chunk[3]]))
        .collect();
    let mut changed = false;
    let mut pc = 5usize;
    while pc + 1 < words.len() {
        let word_count = (words[pc] >> 16) as usize;
        let opcode = words[pc] & 0xffff;
        if word_count == 0 || pc + word_count > words.len() {
            return false;
        }
        if opcode == 16 && word_count == 6 && words[pc + 2] == 17 {
            if words[pc + 3] == from.0 && words[pc + 4] == from.1 && words[pc + 5] == 1 {
                words[pc + 3] = to.0;
                words[pc + 4] = to.1;
                changed = true;
            }
        }
        pc += word_count;
    }
    if changed {
        for (chunk, word) in bytes.chunks_exact_mut(4).zip(words.iter()) {
            chunk.copy_from_slice(&word.to_le_bytes());
        }
    }
    changed
}

fn is_dxbc(bytes: &[u8]) -> bool {
    bytes.get(0..4) == Some(DXBC_MAGIC)
}

fn translate_dxbc(dxbc: &[u8], fp16: bool) -> Result<Vec<u8>, String> {
    let mut out_ptr: *mut u8 = std::ptr::null_mut();
    let mut out_size: usize = 0;
    let rc = unsafe {
        gamez_dxbc_to_spirv(
            dxbc.as_ptr(),
            dxbc.len(),
            if fp16 { 1 } else { 0 },
            &mut out_ptr,
            &mut out_size,
        )
    };
    if rc != 0 || out_ptr.is_null() || out_size < 20 {
        if !out_ptr.is_null() {
            unsafe { gamez_dxbc_free(out_ptr) };
        }
        return Err(format!("dxbc-spirv translation failed with code {rc}"));
    }
    let bytes = unsafe { std::slice::from_raw_parts(out_ptr, out_size).to_vec() };
    unsafe { gamez_dxbc_free(out_ptr) };
    if !is_spirv(&bytes) {
        return Err("dxbc-spirv produced a module without SPIR-V magic".to_string());
    }
    Ok(bytes)
}

#[derive(Clone, Copy, PartialEq, Eq)]
pub enum LsfgPrecision {
    Fp16,
    Fp32,
}

impl LsfgPrecision {
    pub fn dir(self) -> &'static str {
        match self {
            LsfgPrecision::Fp16 => "fp16_spv",
            LsfgPrecision::Fp32 => "fp32_spv",
        }
    }

    pub fn set_name(self) -> &'static str {
        self.dir()
    }
}

pub const PRECISIONS: [LsfgPrecision; 2] = [LsfgPrecision::Fp16, LsfgPrecision::Fp32];

fn variant_id(precision: LsfgPrecision, index: usize) -> u32 {
    if index < 2 {
        return SHARED_IDS[index];
    }
    let base = PERFORMANCE_BASE_IDS[index];
    let offset = match precision {
        LsfgPrecision::Fp16 => 72,
        LsfgPrecision::Fp32 => 121,
    };
    base + offset
}

struct SetExtraction {
    precision: LsfgPrecision,
    shaders: Vec<(usize, Vec<u8>, u32, &'static str)>,
    native_count: usize,
    translated_count: usize,
    beta4_tile: u32,
}

fn extract_set(
    resources: &BTreeMap<u32, &[u8]>,
    precision: LsfgPrecision,
    cache: &mut HashMap<(u32, bool), Vec<u8>>,
) -> Result<SetExtraction, String> {
    let mut shaders = Vec::with_capacity(SHADER_NAMES.len());
    let mut native_count = 0usize;
    let mut translated_count = 0usize;
    let mut beta4_tile = 32u32;
    for (index, name) in SHADER_NAMES.iter().enumerate() {
        let base_id = PERFORMANCE_BASE_IDS[index];
        let native_id = variant_id(precision, index);
        let native = resources
            .get(&native_id)
            .copied()
            .filter(|bytes| is_spirv(bytes));
        let (bytes, resource_id, source) = if let Some(bytes) = native {
            native_count += 1;
            (bytes.to_vec(), native_id, "native_spirv")
        } else {
            let dxbc = resources
                .get(&base_id)
                .copied()
                .filter(|bytes| is_dxbc(bytes))
                .ok_or_else(|| {
                    format!(
                        "missing LSFG 3.1P PERF shader resource {name} (base id {base_id}, native id {native_id})"
                    )
                })?;
            let fp16 = precision == LsfgPrecision::Fp16;
            let key = (base_id, fp16);
            if !cache.contains_key(&key) {
                let spv = translate_dxbc(dxbc, fp16)?;
                cache.insert(key, spv);
            }
            let bytes = cache.get(&key).ok_or("translation cache miss")?.clone();
            translated_count += 1;
            (
                bytes,
                base_id,
                if fp16 {
                    "dxbc_spirv_fp16"
                } else {
                    "dxbc_spirv_fp32"
                },
            )
        };
        let mut bytes = bytes;
        if *name == "beta4" && patch_beta4_tile(&mut bytes) {
            beta4_tile = 16;
        } else if (2..=9).contains(&index) {
            patch_local_size(&mut bytes, (8, 8), (16, 16));
        }
        shaders.push((index, bytes, resource_id, source));
    }
    Ok(SetExtraction {
        precision,
        shaders,
        native_count,
        translated_count,
        beta4_tile,
    })
}

fn json_escape(value: &str) -> String {
    let mut out = String::with_capacity(value.len() + 8);
    for ch in value.chars() {
        match ch {
            '"' => out.push_str("\\\""),
            '\\' => out.push_str("\\\\"),
            '\n' => out.push_str("\\n"),
            '\r' => out.push_str("\\r"),
            '\t' => out.push_str("\\t"),
            c if c < ' ' => out.push_str(&format!("\\u{:04x}", c as u32)),
            c => out.push(c),
        }
    }
    out
}

fn failure_json(code: &str, message: &str) -> String {
    format!(
        "{{\"ok\":false,\"code\":\"{}\",\"error\":\"{}\"}}",
        json_escape(code),
        json_escape(message)
    )
}

pub fn import_lossless_dll(dll_path: &str, out_dir: &str) -> String {
    match import_lossless_dll_inner(dll_path, out_dir) {
        Ok(json) => json,
        Err((code, message)) => failure_json(code, &message),
    }
}

fn import_lossless_dll_inner(
    dll_path: &str,
    out_dir: &str,
) -> Result<String, (&'static str, String)> {
    let started = Instant::now();
    let data = fs::read(dll_path)
        .map_err(|error| ("DLL_READ_FAILED", format!("unable to read DLL: {error}")))?;
    if data.len() < 0x100 {
        return Err(("INVALID_PE", "file is too small to be a PE DLL".to_string()));
    }
    let pe = PeResources::parse(&data).map_err(|error| ("INVALID_PE", error))?;
    let resources = pe
        .read_resources()
        .map_err(|error| ("INVALID_PE", error))?;
    let dxbc_count = resources.values().filter(|bytes| is_dxbc(bytes)).count();
    let native_spirv_count = resources.values().filter(|bytes| is_spirv(bytes)).count();
    if dxbc_count == 0 && native_spirv_count == 0 {
        return Err((
            "NOT_LOSSLESS_DLL",
            "no DXBC or SPIR-V shader resources were found".to_string(),
        ));
    }
    let mut cache: HashMap<(u32, bool), Vec<u8>> = HashMap::new();
    let mut extracted: Vec<SetExtraction> = Vec::new();
    let mut errors: Vec<String> = Vec::new();
    for precision in PRECISIONS {
        match extract_set(&resources, precision, &mut cache) {
            Ok(set) => extracted.push(set),
            Err(error) => errors.push(format!("{}: {error}", precision.dir())),
        }
    }
    let available_precisions: Vec<LsfgPrecision> = PRECISIONS
        .into_iter()
        .filter(|precision| extracted.iter().any(|set| set.precision == *precision))
        .collect();
    let default_precision = available_precisions.first().copied();
    let fallback_precision = available_precisions
        .iter()
        .copied()
        .find(|precision| Some(*precision) != default_precision);
    if default_precision.is_none() {
        let detail = if errors.is_empty() {
            "LSFG 3.1P PERF shader set is incomplete".to_string()
        } else {
            errors.join("; ")
        };
        let code = if resources.contains_key(&255) || resources.contains_key(&256) {
            "LSFG_3_1P_SHADERS_MISSING"
        } else {
            "NOT_LOSSLESS_DLL"
        };
        return Err((code, detail));
    }
    let out_path = Path::new(out_dir);
    let parent = out_path
        .parent()
        .ok_or(("OUTPUT_PATH", "invalid output directory".to_string()))?;
    let name = out_path
        .file_name()
        .and_then(|value| value.to_str())
        .ok_or(("OUTPUT_PATH", "invalid output directory name".to_string()))?;
    let staging: PathBuf = parent.join(format!(".{name}.stage"));
    if staging.exists() {
        let _ = fs::remove_dir_all(&staging);
    }
    fs::create_dir_all(&staging)
        .map_err(|error| ("OUTPUT_PATH", format!("unable to create staging directory: {error}")))?;
    let result = (|| -> Result<(usize, Vec<String>, Vec<String>), (&'static str, String)> {
        let mut manifest = String::new();
        let mut written_files = 0usize;
        let default_precision =
            default_precision.ok_or(("LSFG_3_1P_SHADERS_MISSING", "no shader set".to_string()))?;
        manifest.push_str("version=2\n");
        manifest.push_str("asset_set=lsfg_perf_3_1p\n");
        manifest.push_str(&format!("default_precision={}\n", default_precision.set_name()));
        manifest.push_str(&format!(
            "fallback_precision={}\n",
            fallback_precision
                .map(|precision| precision.set_name())
                .unwrap_or("none")
        ));
        manifest.push_str(&format!(
            "precision_sets={}\n",
            available_precisions
                .iter()
                .map(|precision| precision.set_name())
                .collect::<Vec<_>>()
                .join(",")
        ));
        manifest.push_str(&format!("shader_count={}\n", SHADER_NAMES.len()));
        manifest.push_str(&format!("dxbc_resources={dxbc_count}\n"));
        manifest.push_str(&format!("native_spirv_resources={native_spirv_count}\n"));
        manifest.push_str(&format!("summary={}\n", summary_label(default_precision)));
        for precision in &available_precisions {
            manifest.push_str(&format!(
                "summary_{}={}\n",
                precision.set_name(),
                summary_label(*precision)
            ));
        }
        let mut map_lines = Vec::new();
        let mut sources = Vec::new();
        for set in &extracted {
            if !available_precisions.contains(&set.precision) {
                continue;
            }
            let mode_dir = staging.join(set.precision.dir());
            fs::create_dir_all(&mode_dir).map_err(|error| {
                ("OUTPUT_PATH", format!("unable to create shader directory: {error}"))
            })?;
            let source = if set.translated_count == 0 {
                "native_spirv"
            } else if set.native_count == 0 {
                if set.precision == LsfgPrecision::Fp16 {
                    "dxbc_spirv_fp16"
                } else {
                    "dxbc_spirv_fp32"
                }
            } else {
                "mixed_spirv"
            };
            sources.push(format!("{}:{}", set.precision.set_name(), source));
            for (index, bytes, resource_id, shader_source) in &set.shaders {
                if !is_spirv(bytes) {
                    return Err((
                        "INVALID_SPIRV",
                        format!("extracted module {} has no SPIR-V magic", SHADER_NAMES[*index]),
                    ));
                }
                let file_name = format!("{}.spv", SHADER_NAMES[*index]);
                fs::write(mode_dir.join(&file_name), bytes).map_err(|error| {
                    ("OUTPUT_PATH", format!("unable to write shader module: {error}"))
                })?;
                written_files += 1;
                map_lines.push(format!(
                    "map {} {}.spv={} {}",
                    set.precision.set_name(),
                    SHADER_NAMES[*index],
                    resource_id,
                    shader_source
                ));
            }
            fs::write(mode_dir.join("beta4.tile"), format!("{}\n", set.beta4_tile))
                .map_err(|error| ("OUTPUT_PATH", format!("unable to write beta4 tile: {error}")))?;
        }
        manifest.push_str(&format!("sources={}\n", sources.join(",")));
        for line in &map_lines {
            manifest.push_str(line);
            manifest.push('\n');
        }
        fs::write(staging.join("manifest.txt"), manifest)
            .map_err(|error| ("OUTPUT_PATH", format!("unable to write manifest: {error}")))?;
        Ok((written_files, sources, errors))
    })();
    let (written_files, sources, errors) = match result {
        Ok(value) => value,
        Err(error) => {
            let _ = fs::remove_dir_all(&staging);
            return Err(error);
        }
    };
    if out_path.exists() {
        fs::remove_dir_all(out_path).map_err(|error| {
            let _ = fs::remove_dir_all(&staging);
            ("OUTPUT_PATH", format!("unable to replace old shader directory: {error}"))
        })?;
    }
    fs::rename(&staging, out_path).map_err(|error| {
        let _ = fs::remove_dir_all(&staging);
        ("OUTPUT_PATH", format!("unable to install shader directory: {error}"))
    })?;
    let default_precision = default_precision.unwrap_or(LsfgPrecision::Fp16);
    let available_sets = available_precisions
        .iter()
        .map(|precision| format!("\"{}\"", precision.set_name()))
        .collect::<Vec<_>>()
        .join(",");
    let elapsed_ms = started.elapsed().as_millis() as u64;
    Ok(format!(
        "{{\"ok\":true,\"defaultSet\":\"{}\",\"fallbackSet\":\"{}\",\"availableSets\":[{}],\"shaderCount\":{},\"writtenModules\":{},\"summary\":\"{}\",\"dxbcResources\":{},\"nativeSpirvResources\":{},\"sources\":\"{}\",\"warnings\":\"{}\",\"elapsedMs\":{}}}",
        default_precision.set_name(),
        fallback_precision.map(|precision| precision.set_name()).unwrap_or("none"),
        available_sets,
        SHADER_NAMES.len(),
        written_files,
        json_escape(summary_label(default_precision)),
        dxbc_count,
        native_spirv_count,
        json_escape(&sources.join(",")),
        json_escape(&errors.join("; ")),
        elapsed_ms
    ))
}

pub fn summary_label(precision: LsfgPrecision) -> &'static str {
    match precision {
        LsfgPrecision::Fp16 => "LSFG 3.1P · FP16 READY",
        LsfgPrecision::Fp32 => "LSFG 3.1P · FP32 READY",
    }
}
