# Changelog

All notable changes to GameZ are documented in this file.

## v1.0.0-beta.34 (Open Beta) — 2026-12-21

Stability fixes for the 10-second fallback bug, sharper shader performance, cleaner status UI, and proper screen-sharing stop handling.

> Earlier beta builds have 24 hours to update to **v1.0.0-beta.34** before they lock until updated.

- **Fixed ~10-second drop to native FPS (`#183`, `#186`, `#192`):** The governor no longer drops Flow Scale or caps frame generation on sparse skips or SurfaceFlinger slips when GPU load is low. VSync-lead probing (`2 -> 1`) now locks back to `2` on the first miss without poisoning the governor window, and `overload_auto_bypass` only detaches when output FPS actually drops below native.
- **Fixed hitch resets & capture downgrades (`#188`, `#191`):** Transient 100–350 ms frame hitches (like Minecraft chunk loads) no longer wipe the cadence lock back to warmup. Native `AImageReader` capture stays active once frames arrive instead of downgrading to the Java path mid-startup, and overlay exclusion retries during initial attach.
- **Fixed Adreno 740 probe misclassification (`#192`):** `hw_probe` now uses 6 warmup frames and a median of 7 timed samples (schema `v8`), and keeps flagship GPUs on Vulkan 1.3 instead of demoting them to Vulkan 1.1 / Upper-Mid on a cold clock.
- **Faster Sharpness & HDR shader (`#183`, `#185`, `#190`):** Replaced `texelFetch` + redundant `isnan`/`isinf` checks with normalized clamped texture taps and a 1-tap HDR-only branch.
- **Respects manual Screen Sharing stop (`#184`):** Stopping Screen Sharing from the notification bar after steady capture now stops and disarms cleanly instead of silently restarting capture.
- **Cleaner UI & honest in-game notices (`#187`, `#191`):** Removed the large default Engine tip wall in favor of a single-row hardware status strip (with collapsible troubleshooting notes inside Details), shrank the Control Dock live notice to one line, removed false Game Booster / Game Turbo warnings, added a max-refresh status line when a game already hits panel Hz, and tightened modal and prompt copy.

### Release File
- `GameZ-v1.0.0-beta.34.apk` (SHA-256: `58205c8e01daeba3b92466a03dcedf6610acf808c61a1c64a678ac65d8d8d8ae`)

---

## Previous Beta Highlights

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
