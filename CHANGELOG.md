# Changelog

All notable changes to GameZ are documented in this file.

## v1.0.0-beta.38 (Open Beta) — 2026-12-21

Major Vulkan 1.1 compatibility engine rewrite, Exynos One UI 8 & OxygenOS 11 & Motorola refresh-rate fixes, sustained overload native-FPS protection, and faster game launch.

> Earlier beta builds have 24 hours to update to **v1.0.0-beta.38** before they lock until updated.

- **Rewritten Vulkan 1.1 compatibility motion engine:** Replaced branch-heavy shaders with branchless Vulkan 1.0 SPIR-V, added explicit per-pass `ImageMemoryBarrier` synchronization, and capped in-flight generated draws to 1 on the compatibility engine — dramatically reducing GPU time and eliminating scope FPS spikes and stutter on Adreno 710 (Snapdragon 6 Gen 3), Adreno 610 (Snapdragon 685 / 665), Adreno 642L (Snapdragon 778G), and Mali-G68 (Exynos 1280).
- **Exynos One UI 8, OxygenOS 11 & Motorola refresh-rate fixes:** Preserved Samsung One UI Adaptive 120 Hz mode (`refresh_rate_mode = 1`), added legacy OxygenOS 11 `global/oneplus_screen_refresh_rate` support (unlocking 90 Hz on OnePlus 7T), fixed Motorola float refresh keys (`min_refresh_rate` / `peak_refresh_rate`), and exposed live Refresh Lock controls in-game.
- **Overload native-FPS protection:** Bypassed Spatial Sharpness automatically under `k=1` overload and detached the compositor quickly when stuck in passthrough or crushed at `<= 28 FPS`, restoring full native FPS instead of trapping low-end GPUs at 20 FPS.
- **Launch & telemetry polish:** Eliminated the 5–10 s UI freeze when launching games, switched SurfaceFlinger `timestats` averaging to frame-weighted harmonic mean for accurate combat FPS dips, added 60 Hz-only panel near-native passthrough, and updated in-game GPU-limit notices when Flow Scale is already on Auto.

### Release File
- `GameZ-v1.0.0-beta.38.apk` (SHA-256: `d9268c491e6d3b42a33e9bd71a0d50eadf3d058b5797b3793dd2b46472e6d9d6`)

---

## Previous Beta Highlights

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
