# Changelog

All notable changes to GameZ are documented in this file.

## v1.0.0-beta.3 (Open Beta) — 2026-12-19

Permanent pairing & updater reliability release.

### Fixed
- Replaced BouncyCastle X.509 certificate generation with a pure RFC 5280 ASN.1 DER builder and removed `bcprov-jdk18on` completely, permanently eliminating `ERR_UNKNOWN: null cannot be cast to non-null type java.security.interfaces.RSAPublicKey` in signed R8 builds (#2, #3).
- Stored ADB identity certificates are now verified (public key match, subject DN, and self-signature) and auto-healed in place if corrupted by an earlier `beta.1` install.
- Manual `PORT CODE` / Split Screen pairing now tries `127.0.0.1` first and falls back to the active Wi-Fi IPv4 address.
- `WirelessPairingService` now explicitly passes `FOREGROUND_SERVICE_TYPE_SPECIAL_USE` on Android 14–17.
- Removed the misleading `"Pairing dialog closed..."` warning stacked above real pairing error messages in the pairing sheet.
- In-app update checks now disable HTTP caching, retry on app resume, reset dismissal when a newer version appears, and surface the update banner across onboarding, the pairing sheet, and the dashboard.

### Improved
- `Copy Device Report` now includes `app=<versionName> (code=<versionCode>)` and `identity=<key/cert health>` for faster bug triage.
- Signed release APK reduced from 7.47 MB to 5.79 MB after removing BouncyCastle.

## v1.0.0-beta.2 (Open Beta) — 2026-12-19

Hotfix release for first-install activation.

### Fixed
- Wireless Debugging pairing in the signed release build: the ADB identity key material no longer depends on BouncyCastle certificate converters that R8 stripped, fixing `ERR_UNKNOWN: null cannot be cast to non-null type java.security.interfaces.RSAPublicKey` right after the pairing handshake.
- After a successful pairing, the UID 2000 companion daemon now starts automatically from the paired TLS shell and the app reports **GameZ Engine Active**.

## v1.0.0-beta.1 (Open Beta) — 2026-12-19

First public open beta. Completely free, no activation keys, no license locks.

### Z Frame Generator
- Native Rust + Vulkan frame generation with 2x, 3x, and Custom 1.0x–3.0x multipliers (including 30 to 90 and 60 to 120 fps paths).
- Adjustable 35%–100% optical-flow scale, optimized FP16 pipelines with automatic FP32 fallback per GPU.
- Zero game-file modification: the generator works purely as an external overlay on top of the live game picture.
- Automatic zero-window pause and resume: 0% GPU load on Home, app switches, and the Notification Shade; instant resume on return to the game.

### Visual Processing
- Spatial Sharpness and HDR Color Vibrance fused into a single Vulkan pass at up to 120 Hz, adjustable live from the dock.

### In-Game Overlay
- Movable Edge Beacon trigger with a matte Obsidian + Burgundy Floating Command Dock.
- Four live dock tabs: Z-FG, Metrics, Boost, and Aim.
- Draggable Metrics HUD with FPS, AVG, 1% LOW, live Frame-Time Sparkline, CPU, RAM, GPU, TEMP, and POWER readouts.
- Zero-lag Tactical Crosshair with selectable shape, color, size, gap, thickness, opacity, outline, and offset; excluded from screen capture and frame generation.
- Refresh Hz Lock (Auto / 60 / 90 / 120) with crash-safe restoration, plus focus controls.

### Performance & Sessions
- Deep Booster with real UID 2000 background app force-stop, RAM reclamation, and cache trimming.
- Per-game auto profiles, Gaming Focus Shield (DND, auto-brightness lock, mistouch guard).
- GameZ-only launcher hiding with 1-tap Restore All.
- Post-match session reports with average FPS, 1% low, peak temperature, average power, and duration.

### Engine Activation
- Zero-root Wireless Debugging pairing with 6-digit code, notification pairing flow, manual port + code fallback, and OEM hints (Xiaomi/HyperOS, OnePlus/ColorOS, Samsung One UI).

### App & Community
- First-launch Permissions Wizard and interactive How GameZ Works guide.
- One-tap Copy Device Report for GitHub bug reports.
- Persistent-across-launches GitHub Release update notification with in-session dismiss and manual Check for Updates.
- Direct links to GitHub, the author's social profiles, and Buy Me a Coffee support.
