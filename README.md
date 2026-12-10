<p align="center">
  <img src="./logo.svg" alt="Gamz Logo" width="160" />
</p>

<h1 align="center">Gamz — Android Gaming Optimizer &amp; Frame-Gen Hub</h1>

<p align="center">
  <strong>Hardware-tiered performance tuning, Vulkan/GLES frame generation, spatial upscaling, and thermal governance for Android gaming.</strong>
</p>

---

<p align="center">
  <a href="https://buymeacoffee.com/Lite.Wallpaper">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-Support%20this%20project-FFDD00?style=for-the-badge&logo=buymeacoffee&logoColor=black&labelColor=0b0b0b" alt="Buy Me a Coffee" height="48" />
  </a>
  <br />
  <sub>Free and open source. If this project helps you, a coffee keeps it growing. Thank you!</sub>
</p>

---

## What is Gamz?

**Gamz** (codenamed *FrameForge*) is a native Android gaming performance engine and launcher hub. Designed for players who want higher smoothness, sharper visuals, and better thermal stability without custom ROMs, Gamz combines device-tier profiling, privileged system tuning, an in-game floating HUD, and a custom Rust + GLSL GPU pipeline.

---

## Key Capabilities

- **Hardware Profiling & Tiered Presets**
  - Probes your SoC, RAM, display refresh rates, Vulkan extensions, and OpenGL ES capabilities, classifying devices into 4 tiers with tailored **Potato**, **Recommended**, **Balanced**, and **Max** presets.
- **Native Frame Generation & Spatial Upscaling (Rust + SPIR-V)**
  - **2× / 3× Frame Generation** using optical-flow compute shaders with HUD-protection masking, scene-cut detection, and occlusion weighting.
  - **Spatial Upscaling & Sharpening:** Qualcomm **Snapdragon Game Super Resolution (SGSR)** and AMD **FidelityFX CAS/RCAS**.
  - Dual native paths: an explicit **Vulkan Layer** (`libVkLayer_gamez_framegen.so`) and an `AHardwareBuffer` **Vulkan / GLES3 Compositor** with `AChoreographer` frame pacing.
- **Privileged System Tuning (ADB / Shizuku / Root)**
  - Supports **Wireless ADB** (mDNS discovery + native SPAKE2/X25519 pairing), **Local ADB**, **Shizuku**, and **Root**.
  - Controls Android `GameManager` downscaling & FPS caps, display refresh-rate locking, background app standby-bucket quarantine, and ART AOT compilation—with crash-safe rollback.
- **In-Game Overlay & Thermal Governor**
  - Live floating FPS/telemetry HUD, edge-swipe tuner drawer, and Quick Settings tile.
  - **Thermal Governor** monitors battery temperature, thermal status, and GPU frame times to automatically step down frame-gen load before throttling hits.
- **Game Launcher & Private Vault**
  - Monochrome OLED hub with a **Launcher**, passcode-protected **Vault**, custom game profiles, and optional Home launcher mode.

---

## Architecture

- **Android App:** Kotlin, Jetpack Compose (Material 3), Room, Shizuku API
- **Native GPU & Pairing Core:** Rust (`ash` Vulkan 1.3, `ndk`, `curve25519-dalek`, `aes-gcm`) + GLSL 450 SPIR-V Shaders

---

## Support the Project

This project is free and open source, built and maintained independently. If it saves you time or you simply enjoy it, you can support its development with a coffee. Every contribution, big or small, directly funds new features, testing and maintenance.

<p align="center">
  <a href="https://buymeacoffee.com/Lite.Wallpaper">
    <img src="https://img.shields.io/badge/Buy%20Me%20a%20Coffee-Support%20this%20project-FFDD00?style=for-the-badge&logo=buymeacoffee&logoColor=black&labelColor=0b0b0b" alt="Buy Me a Coffee" height="52" />
  </a>
</p>

**Thank you very much to everyone who supports this work, shares it, reports issues or leaves a star. You make it possible.**
