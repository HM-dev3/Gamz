# Changelog

All notable changes to GameZ are documented in this file.

## v1.0.0-beta.36 (Open Beta) — 2026-12-21

Fixes for 120/144 Hz frame pacing and jitter, Arm Mali capture sync ordering, upper-mid GPU fallback lock-in and ghosting, overlay drawer opening, HyperOS refresh overrides, and false 60 Hz warnings.

> Earlier beta builds have 24 hours to update to **v1.0.0-beta.36** before they lock until updated.

- **120 Hz / 144 Hz pacing & Mali sync (`#197`, `#198`, `#199`):** Routed non-integer panel ratios (`43->120`, `45->120`, `60->144`, `66->120`) through fractional pacing instead of over-scheduling integer `k`, allowed two in-flight generated frames on Vulkan 1.3 at 120 Hz and above, and tightened Vulkan AHB acquire-semaphore sync ordering for Arm Mali GPUs (plus spec-compliant acquire barrier stages on Adreno 7xx/8xx).
- **Upper-mid GPU fallback & ghosting (`#198`):** Stopped runtime overload from pinning `upper-mid` GPUs (including Adreno 735) to lightweight fallback mode, cleared stale fallback markers automatically on launch, and replaced double-exposure blending on moving pixels with crisp nearest-frame fallback output.
- **Overlay drawer & Recents game switching (`#198`):** Allowed switching directly between games from Recents, guarded `addView` failures so the drawer never jams open, excluded the Edge Beacon strip from system back gestures, and kept inward swipes working immediately with Mistouch Guard on.
- **HyperOS refresh overrides & false 60 Hz notices (`#196`, `#197`):** Sent PowerKeeper `OVERRIDE_GAME_FRESHRATE` for both the game and GameZ overlay package, requested peak same-resolution refresh on `MainActivity`, and stopped showing `Display at 60 Hz` during LTPO idle or low-FPS loading screens.

### Release File
- `GameZ-v1.0.0-beta.36.apk` (SHA-256: `0ff7a6ffaa1f4b212e66b8b96c2fe7c97f9f0e72b19f5992ec5aafb0b9f2fe73`)

---

## Previous Beta Highlights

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
