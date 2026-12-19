use std::env;

fn main() {
    let args: Vec<String> = env::args().collect();
    if args.len() < 3 {
        eprintln!("usage: extract_lsfg_perf <Lossless.dll> <output_dir>");
        std::process::exit(2);
    }
    let result = native_probe::lsfg_pe::import_lossless_dll(&args[1], &args[2]);
    println!("{result}");
    if !result.starts_with("{\"ok\":true") {
        std::process::exit(1);
    }
}
