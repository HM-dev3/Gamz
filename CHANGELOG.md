# Changelog

All notable changes to GameZ are documented in this file.

## v1.0.0-beta.44 (Open Beta) — 2026-12-25

**True Android 9+ (`minSdk = 28`) compatibility, universal MediaTek Dimensity / Helio Mali / Unisoc engine tuning, Zero-FG Gaming Suite unlock, Pro Gaming Utility Suite + Built-In Screen Recorder + 7 Vulkan Filters, and subtle Seasonal Frost &amp; Snow Dust.**

> Earlier beta builds have **24 hours** to update to **v1.0.0-beta.44** before they lock until updated.

- **Android 9+ (`minSdk = 28`, API 28–37, `arm64-v8a`):** Guarded every API 29–37 boundary with `0` Android Lint `NewApi` errors — legacy `Movies/GameZ` &amp; `Pictures/GameZ` saves + `MediaScannerConnection` on Android 9, API 28 `Mic`/`Mute` recorder audio fallback, reflected `SurfaceControl` handling, `WEBP` icon cache fallback, `values-v29` `forceDarkAllowed`, and dedicated **Android 9 / 10 Activation Path** (Shizuku, `adb tcpip 5555`, 1-line PC USB ADB, optional Root).
- **Universal Dimensity, Helio Mali &amp; Unisoc Engine (`PROBE_SCHEMA_VERSION = 17`):** Explicit runtime `VK_ANDROID_external_memory_android_hardware_buffer` probing (`no_ahb_ext`), PowerVR Unisoc detection (`powervr_zero_fg`), tuned defaults for **Dimensity 700/1000/6000/7000/8000/9000**, **Helio G80–G100**, and **Unisoc T606/T616/T760/T820**, plus full **Zero-FG Gaming Suite** unlock (Deep Booster, DND, Footstep EQ, Mistouch Lock, Brightness Lock, Live Ping, Metrics HUD, Crosshair, Private Vault) instead of hard lockout.
- **Seasonal Frost &amp; Snow Dust:** Ultra-light matte Obsidian &amp; Pearl White translucent snow dust and micro-frost hero rim in the main app (lifecycle-paused at `0%` background CPU/GPU) and restrained inside the expanded Command Dock only (never over gameplay, disposed at `0%` when collapsed, plus static glint on Edge Beacon). Clean toggle inside **Settings → Appearance → Seasonal Snow**.
- **Pro Gaming Suite, Recorder &amp; Overlay Polish (since beta.41):** Built-in zero-copy hardware **Screen Recorder** with **Z-FG FPS** vs **Original FPS** mode, **1-tap HUD-free Screenshot**, **7 real-time fused Vulkan filters** (including circle-free **Thermal Scope**), filter ↔ HDR mutual exclusion, **HYPER** monochrome lockdown mode, **Footstep EQ**, **Mistouch Lock**, **Brightness Lock + Slider**, **Live Ping HUD**, frameless red overlay alerts with accurate battery-temp **5s / 60s** overheat cycle, widened right-edge beacon tap target, and removal of the `"Game at 120 Hz max"` warning.

### Release File
- `GameZ-v1.0.0-beta.44.apk` (SHA-256: `eb5e778980f7808ce3de263d206b46dfab030e28c4c5d469a65152ed00b576b6`)

---

## v1.0.0-beta.41 (Open Beta) — 2026-12-23

**One-time support gate.** After installing this update, GameZ asks you once to follow GameZ on YouTube, Instagram, and TikTok — the only support we ask for — and unlocks once all three are opened. The gate is shown only once and never again; everything else is unchanged from v1.0.0-beta.40.

> Earlier beta builds have **24 hours** to update to **v1.0.0-beta.41** before they lock until updated.

- **One-time Follow Gate on first launch:** A new first-launch screen asks you to **Subscribe on YouTube** (`@Hasib_on`), **Follow on Instagram** (`@hasib_on_`), and **Follow on TikTok** (`@hasib_on`). Each card opens the profile and marks itself done when you return; **Continue** unlocks only after all three are opened. The screen states: *"This is the only support we want."*
- **Asked once, never again:** The gate is stored locally after completion (`support_gate_done`) and never reappears on later launches or updates. A fresh install shows the same one-time gate before the permission setup.
- **Unchanged from v1.0.0-beta.40:** Pure monochrome Obsidian Black & White Liquid Glass UI, 3-tier Compatibility Verdict, cross-device ghosting fix, Mali / Vulkan 1.1 fixes, and the signed 24-hour daily online check-in.

### Release File
- `GameZ-v1.0.0-beta.41.apk` (SHA-256: `957600541c1c515b56c6dcb7810707bd5652d9c56e2b21df5a721f62e4202157`)

---

## v1.0.0-beta.40 (Open Beta) — 2026-12-23

Final pre-release polish, **pure monochrome Obsidian Black & White Liquid Glass UI overhaul**, cross-device 80%-opacity ghosting fix, Mali / Vulkan 1.1 probe & FPS-drop fixes (including **iQOO Neo 7**, **POCO X6 Pro**, **Realme 9 SE**, **Nothing Phone 1**), hardened daily check-in, and crystal-clear 3-tier Compatibility Verdict.

> Earlier beta builds have **24 hours** to update to **v1.0.0-beta.40** before they lock until updated.

- **Pure monochrome Obsidian Black & White Liquid Glass UI:** Redesigned the entire app and in-game Floating Command Dock with Aperture Boot Splash, multiplier-reactive 3D hero, monochrome Boost Reactors, streamlined Edge Beacon, updated 4-scene Field Guide, once-per-fresh-launch `2×` / `3×` / cooler advisory, and upfront **3-tier Compatibility Verdict** (`Guaranteed · Verified Working`, `May Not Work · Beta`, or `Not Working · Unsupported`).
- **Cross-device 80%-opacity ghosting / bleed-through fix:** Applied `maximum_obscuring_opacity_for_touch = 1.0` first in the privileged daemon with `cmd settings` fallback, forced two-step alpha relayout, re-applied when Sharpness/HDR toggles on mid-game, and added `350 ms / 900 ms / 2000 ms` retries for slow OEM observers. Scoped `TRANSFER_SRC` strictly to generated outputs to restore Adreno UBWC compression.
- **Mali / Vulkan 1.1 probe starvation & FPS-drop fixes:** Fixed `vk11Ms=-1.0` false-unsupported detection across **iQOO Neo 7** (`Mali-G610 MC6`), **Vivo Y28s**, **Redmi 13C**, **Tecno Spark 20 Pro+**, **Galaxy M33**, **Galaxy A03**, and **OPPO A5x** (`PROBE_SCHEMA_VERSION = 14`). Capped Vulkan 1.1 `AUTO` Flow Scale at `35%` (including `Mali-G610` and `Adreno 642`) to stop full-native saturation that lowered FPS below native on **iQOO Neo 7**, **Realme 9 SE**, **Nothing Phone 1**, and **iQOO Z5**. Lowered upper-mid `1.5K` fallback threshold to `3.1M` px (**POCO X6 Pro**, **Redmi Turbo 3**), included `passthrough_direct` in below-native bypass (`14` / `10` ticks), and shipped pure `highp` Vulkan 1.1 shaders.
- **Cross-OEM stability, diagnostics & security:** Fixed Android 17 refresh-change silent reacquisition (**Galaxy S24 Ultra**), ColorOS `1 -> 0` refresh unlock (**Realme 12 Pro+**), HyperOS Focus Shield & mistouch drag (**Redmi Turbo 3**), dock z-order (**Redmi 13C**), sub-20 FPS passthrough floor (**Infinix GT 30**), Adreno 610 clarity (**Redmi Note 12 4G**), tablet probe dimensions (**Xiaomi Pad 7**), and manual-mode thermal safety (**Galaxy S23+**). Upgraded **Copy Device Report** diagnostics and hardened Ed25519 daily online check-in + APK certificate pinning + anti-rollback.

### Release File
- `GameZ-v1.0.0-beta.40.apk` (SHA-256: `8b75892000936ab1a933b0e0d34ad6253de22cf95d166b6887c627dd7b95f71f`)

---

## v1.0.0-beta.39 (Open Beta) — 2026-12-22

Major stability, anti-flicker, and Vulkan 1.1+KHR regression fix release covering Xiaomi 14T Pro (144 Hz HyperOS 3), Redmi Note 14 series, OnePlus Nord 3 (Mali-G710), and cross-device efficiency.

> Earlier beta builds have 24 hours to update to **v1.0.0-beta.39** before they lock until updated.

- **Vulkan 1.1+KHR upper-mid Mali regression fix:** Preserved benchmarked compatibility markers at runtime, allowed upper-mid Vulkan 1.1+KHR runtime fallback, upgraded the compatibility benchmark to a 7-sample median, and bumped the automatic hardware probe schema (`v12`) — fixing the beta.37/38 drop from 120 FPS to 90–98 FPS on OnePlus Nord 3 (Dimensity 9000 / Mali-G710 MC10) and similar devices.
- **144 Hz / HyperOS anti-jitter & refresh harmonization:** Harmonized fallback refresh-rate keys when 144 Hz panels settle near 120 Hz (preventing conflicting `min=144` vs `peak/miui=120` settings), classified `Mali-G720-Immortalis` GPUs as flagship (Xiaomi 14T Pro / Dimensity 9300+), stabilized fractional cadence drift and immediate-present handling on 144 Hz / LTPO displays, and reset warmup cleanly after static-frame sleep and scene cuts.
- **Overlay stability, leak fixes & pure-`highp` shader accuracy:** Deduplicated overlay surface layout/resume transitions, fixed `SurfaceControl` and `Transaction` handle leaks in the privileged daemon, hardened `linkToDeath` and root-daemon startup timeouts, synchronized telemetry snapshot reads, and kept Spatial Sharpness and compatibility motion estimation in pure `highp` to eliminate Adreno precision artifacts and black/dimmed frames.
- **Lower CPU, binder & thermal overhead:** Merged privileged shell queries and HyperOS refresh broadcasts, added adaptive lightweight telemetry polling (`500 ms` when the HUD and drawer are hidden), and calmed refresh watchdog intervals to reduce heat and battery drain without losing responsiveness.

### Release File
- `GameZ-v1.0.0-beta.39.apk` (SHA-256: `1c50c606b2be76d5ca6fa347f2e6cdc7f3632be13cadf5cc430c40aab0a03332`)

---

## Previous Beta Highlights

### v1.0.0-beta.38 (Open Beta) — 2026-12-21
- Rewrote the Vulkan 1.1 compatibility motion engine (branchless shaders with explicit image barriers and single in-flight generated draw pacing) eliminating scope FPS spikes and stutter on Adreno 710, Adreno 610, Adreno 642L, and Exynos Mali-G68, fixed Samsung One UI 8 Adaptive 120 Hz, legacy OxygenOS 11 90 Hz (OnePlus 7T), and Motorola 90/120/144 Hz refresh keys, strengthened overload native-FPS protection, eliminated the 5–10 s game launch UI freeze, and improved combat FPS accuracy.

### v1.0.0-beta.37 (Open Beta) — 2026-12-21
- Enabled the full Z Frame Generator backend on Vulkan 1.1 + KHR drivers (including Android 17 HyperOS 4.0 ports on Adreno 7xx) via in-memory SPIR-V 1.4 compatibility patching, fixed Vulkan 1.1 motion synthesis, fixed Spatial Sharpness brightness/contrast shifting (`highp` float and corrected anti-ringing), and fixed Android 17 HyperOS 4.0 overlay dimming.

### v1.0.0-beta.36 (Open Beta) — 2026-12-21
- Fixed jitter and dropped generated frames on 120/144 Hz screens with fractional cadence and two in-flight generated frames on Vulkan 1.3, tightened Arm Mali capture acquire-semaphore sync ordering, cleared stale lightweight fallback markers and removed double-exposure ghost blending on upper-mid GPUs, fixed overlay drawer opening and Recents game switching, extended HyperOS PowerKeeper refresh overrides to the overlay package, and silenced false 60 Hz warnings during LTPO idle and loading screens.

### v1.0.0-beta.35 (Open Beta) — 2026-12-21
- Fixed HyperOS and ColorOS screen-recorder collisions with virtual-display detection and auto-resume, added HyperOS `secure/user_refresh_rate` and PowerKeeper overrides, fixed 60 Hz ColorOS 12.1 overlay blinking and collapsed status-bar false pauses, reset stuck consent-capture flags, and restored the previous minimalist white boot splash animation.

### v1.0.0-beta.34 (Open Beta) — 2026-12-21
- Fixed the ~10-second drop back to native FPS on Mali-G68, Adreno 618, and Snapdragon 8 Gen 2, kept cadence locked across 100–350 ms game hitches (Minecraft), kept healthy native capture active without startup downgrades, fixed Adreno 740 cold-clock probe misclassification, sped up Sharpness/HDR shaders, respected manual Screen Sharing stops, and simplified Engine and Control Dock notices.

### v1.0.0-beta.33 (Open Beta) — 2026-12-21
- Native Vivo / iQOO (OriginOS & FuntouchOS) RMS refresh-rate locking and anti-dimming protection, Dimensity 7200 / 7300+ stability and anti-glow fixes, older flagship tier upgrades (Snapdragon 855/865/870/888, Exynos 2100, Dimensity 1200), Adreno 618 acquire-timeout recovery, OxygenOS 17 touch-swipe fix, HyperOS 4.0 stale-daemon upgrade fix, and reworked boot splash and Field Guide animations.

### v1.0.0-beta.32 (Open Beta) — 2026-12-21
- Economy Mode motion-tracking & Adreno 618 / Android 12 overlay visibility fixes, Adreno 610 / Snapdragon 685 FPS-drop & sync-stall fixes, Infinix Hot 60 Pro (Helio G200 / XOS 15 144 Hz) & Dimensity 6080 / 6100+ / 6300 / Adreno 702 support, and live update countdown timer.

### v1.0.0-beta.31 (Open Beta) — 2026-12-21
- Flagship stability & pacing fixes (incl. POCO F7), OnePlus 9R & Adreno 6xx / OxygenOS black-screen fixes with 4-stage capture fallback, Motorola (Hello UI / Moto Gametime), Helio G99 Ultra & Redmi Note 13 / Note 12 (Adreno 610) Economy Mode support, faster/cooler engine, and redesigned checklist dialogs.

### v1.0.0-beta.30 (Open Beta) — 2026-12-21
- Lighter Vulkan 1.1 Economy Mode for budget and mid-range Adreno, Mali, Exynos, and Dimensity chips, Adreno 618/619/640 anti-blink & Mali-G610 fixes, improved Android 16/17 capture fallback, and Infinix / Tecno (XOS / HiOS) stability & XArena coexistence fixes.

### v1.0.0-beta.29 (Open Beta) — 2026-12-21
- Added automatic chip & phone OS compatibility detection with an animated Open Beta notice, daily (24 h) GitHub online verification with remote update grace deadlines, and hardened Ed25519 signed policy & official-APK integrity checks.

### v1.0.0-beta.28 — 2026-12-21
- Fixed mid-match permanent Frame Generation shutoff (`#157`) with escalating auto-recovery and high-Hz recovery probing after thermal 60 Hz dips, fixed swapchain acquire-timeout stutter on fallback-timing devices (`#152`), and expanded in-app phone gaming overlay guidance.

### v1.0.0-beta.27 — 2026-12-21
- Battery drain & thermal efficiency improvements (zero screen-off/background polling, faster static-frame GPU sleep, proactive warm-temperature `AUTO` Flow Scale capping), heavy AAA Vulkan pacing fixes, and interactive motion-graphic Cooler & Overlay Performance Guide.

### v1.0.0-beta.25 — 2026-12-21
- Improved high-refresh & Mali GPU frame-delivery efficiency, faster automatic fallback to lightweight mode, smarter overload bypass handling, and POCO/Xiaomi/Redmi Game Turbo OFF guidance.

### v1.0.0-beta.24 — 2026-12-20
- Fixed an overload loop on high-refresh 90–165 Hz devices (including POCO X7 Pro / Dimensity 8400) that could cut native FPS below baseline, added automatic native-FPS passthrough when a game already runs near max refresh rate, and improved high-resolution Mali stability.

### v1.0.0-beta.23 — 2026-12-20
- Faster automatic mode selection for mid-range Mali & Adreno GPUs, smoother mid-range defaults & overload handling, fixed recurring screen-capture prompts after crashes, and improved background engine upgrades.

### v1.0.0-beta.22 — 2026-12-20
- Major high-refresh **`3×` Frame Generation** reliability upgrade for 120 / 144 / 165 Hz displays, critical stability crash fixes on modern Android & flagship devices, flagship GPU auto-detection fix, **OnePlus / OxygenOS 17** 60 Hz lock & overlay opacity fixes, smoother **Metrics HUD dragging**, and improved slow-pan & thermal stability.

### v1.0.0-beta.21 — 2026-12-20
- Expanded support down to **Android 10+** with a dedicated Android 10 activation path (Shizuku, one-line PC USB ADB, or optional Root).
- Added **20% Economy Flow Scale**, automatic hardware tier detection, **Lightweight Performance Mode** for ultra-low-end devices, and smoother frame pacing across supported chipsets.

### v1.0.0-beta.20 — 2026-12-20
- Fixed restricted overlay permission prompts on **OnePlus 15 / OxygenOS 17** and newer Android installs, and streamlined the Setup flow so actions stay visible without scrolling.

### v1.0.0-beta.19 — 2026-12-20
- Added one-tap restricted-overlay unlock helper, multi-source in-app update alerts, improved refresh-rate alignment, screen-recorder coexistence, and broader Mali / Dimensity / Adreno compatibility.

### v1.0.0-beta.18 — 2026-12-20
- Major frame-pacing smoothness update, automatic Flow Scale tuning, dynamic per-device refresh-rate detection (60–240 Hz), and `25%` Flow Scale support.

### v1.0.0-beta.17 — 2026-12-20
- Fixed Edge Beacon visibility and vertical dragging, and simplified the Control Dock layout.

### v1.0.0-beta.16 — 2026-12-20
- Major cross-device stability update fixing flicker, black frames, resize glitches, overlay dimming, landscape HUD placement, Wireless Debugging reliability, and game auto-detection.

### v1.0.0-beta.15 — 2026-12-19
- Faster engine startup on slower devices and refreshed Edge Beacon accent styling.

### v1.0.0-beta.14 — 2026-12-19
- Improved in-place upgrade handling, stale pairing recovery, optional Battery setup guidance, and zero-frame capture recovery.

### v1.0.0-beta.13 — 2026-12-19
- Added built-in compatibility backend broadening support for older Adreno and Mali GPUs.

### v1.0.0-beta.12 — 2026-12-19
- Improved 90 Hz drop recovery, screen-capture consent fallback on OriginOS, color accuracy, and added the **All foreground apps** toggle.

### v1.0.0-beta.11 — 2026-12-19
- Fixed Android 16 overlay sizing, improved high-refresh lock reliability across major OEM ROMs, and strengthened Wireless Debugging error reporting.

### v1.0.0-beta.10 — 2026-12-19
- Improved refresh-rate lock stability across Honor, Samsung, and Xiaomi devices, added screen-recording coexistence, and promoted manual connect-port controls.

### v1.0.0-beta.9 — 2026-12-19
- Improved heavy-load protection on mid-range GPUs, smoother refresh detection, and expanded Copy Device Report diagnostics.

### v1.0.0-beta.8 — 2026-12-19
- Reduced flicker and out-of-order frames across Mali and Adreno devices, improved Samsung high-refresh lock behavior, and improved game launching reliability.

### v1.0.0-beta.7 — 2026-12-19
- Fixed high-FPS passthrough pacing, added manual connect-port fallback, and improved landscape capture initialization.

### v1.0.0-beta.6 — 2026-12-19
- Removed Accessibility Service requirement completely (now 3 standard permissions only), moved to permanent release signing, and improved auto-pause stability.

### v1.0.0-beta.5 — 2026-12-19
- Fixed landscape display distortion on Dimensity GPUs, improved Samsung 120 Hz handling, and strengthened black-screen protection.

### v1.0.0-beta.1 – beta.4 — 2026-12-19
- Initial free open beta releases introducing Z Frame Generator, Spatial Sharpness & HDR Vibrance, Floating Command Dock, Metrics HUD, Tactical Crosshair, Deep Booster, Focus Shield, Refresh-Rate Lock, Private Game Vault, zero-root Wireless Debugging setup, and early pairing/black-screen fixes.
