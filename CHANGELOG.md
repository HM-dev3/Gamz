# Changelog

All notable changes to GameZ are documented in this file.

## v1.0.0-beta.21 (Open Beta) — 2026-12-20

Major universal Android 10+ (`minSdk 29`) engine upgrade: native NDK `AImageReader` capture with `VK_KHR_external_semaphore_fd` sync-fence import + `poll()` fallback, Android 10 activation path, fence-ready imminent-frame yield eliminating dropped intermediate frames, scene-cut & debounced static-frame guards, 20%–100% + AUTO Flow Scale (20%–35% Economy Mode), first-run 4-tier native GPU probe, Zero-FG Performance Mode, and One UI/API 29–34 compatibility fixes (#125–#129, plus deeper root-cause fixes for #4, #5, #36, #37, #41, #43, #88, #96, #97, #120).

### Fixed & Improved
- **True Android 10+ (`minSdk 29`) universal support:** Lowered `minSdk` to `29` (`arm64-v8a`, Vulkan 1.1 baseline) and guarded all API 30–34+ APIs (`POST_NOTIFICATIONS`, `PendingIntent.FLAG_MUTABLE`, `NsdManager`, `Build.SOC_*`, `maximumWindowMetrics`, `createWindowContext`, `setFrameRate`, `startForeground`, and API 29/30/31+ `IContentProvider` daemon IPC).
- **Native NDK `AImageReader` capture & sync-fence pipeline:** Replaced Java `Image.getFence()` (API 33+) with NDK `AImageReader_newWithUsage` + `acquireLatestImageAsync` + `AImage_getHardwareBuffer` + `AImage_deleteAsync` with staged usage-flag fallback (`0 → 1 → 2`) and `VK_KHR_external_semaphore_fd` (`SYNC_FD`) import with safe kernel `poll()` fallback — unlocking Android 10–12 while cutting CPU/JNI wait time on every Android version.
- **Zero-dropped-frame sync timing (root-cause fix from live Training Grounds telemetry):** Added off-mutex `poll_sync_fd` wait before `prepare_analysis` (eliminating single-queue FIFO stalls), single-shot imminent-frame yield when a generated frame is due within the current VSync window, and instant `wake_all()` after present.
- **Scene-cut & debounced static-frame guard:** Added a lightweight GPU scene-cut & static-frame detector with `18`-frame debounce (`~0.6 s` at 30 FPS / `~0.3 s` at 60 FPS) so thumb-lift swipe resets and brief aim holds never stutter, while sustained idle/loading screens save GPU power. Isolated intentional guard skips from `GpuBudgetGovernor` so static menus never ratchet Flow Scale down to `20%`.
- **Low-end GPU solution & 4-tier native probe:** Added first-run `VkQueryPool` GPU benchmark (`Flagship / Upper-Mid / Mid-Low / Ultra-Low`, warm-cached, inconclusive-safe), **20% Economy Flow Scale** (`AUTO` + 7 tiers `20%–100%` in a crisp 2×4 grid), thermal-spike throttling in the GPU Budget Governor, `Mali-G710` classification, and **Zero-FG Performance Mode** for ultra-low-end GPUs.
- **Android 10 Activation Path & OEM fixes (#125–#129):** Added dedicated Android 10 activation (Shizuku / 1-line PC USB ADB / `adb tcpip 5555` / optional Root), preferred One UI fixed-high `refresh_rate_mode=2` with adaptive `"1"` fallback, reflective `setFlags(0x40, 0x40)` daemon hardening, RCAS NaN/Inf clamping, and tightened `sharpen_ms` GPU timestamp measurement (`VERTEX_SHADER → BOTTOM_OF_PIPE`).

### Verified on POCO F5 (`1364c97e`, Snapdragon 7+ Gen 2 / Adreno 725, 2400×1080, Android 17)
- **Automated tests:** `cargo test` **23/23 passed**; Android Gradle `testDebugUnitTest` **45/45 passed**.
- **Forced compatibility self-test (`5/5` passed):** `queue_family_external=PASS`, `sync_fd_poll_fallback=PASS`, `governor_overload_test=PASS (autoScale=0.20, manualCapK=1)`, `vk11_no_robustness2_no_display_timing=PASS`, `vk11_fallback_dummy_descriptors=PASS (0.55 ms)`.
- **First-run hardware probe & NDK capture:** `Adreno (TM) 725 | upper-mid | vk13 | 5.38 ms | zeroFg=0`; `native AImageReader active 2400x1080 usageMode=0` (`initMs=8.55 ms`, `cacheLoaded=true`).
- **`30 × 3×` (90 FPS, 80 s smooth Training Grounds 3D pan, 0% Sharpness, HDR OFF, 52.3–53.9°C):** `base` `30` med / `29.96` avg, `out` **`90` med / `89.75` avg** (`fps500=90.19` med / `89.99` avg), **`1% low` `88.83` med** (`88.32–89.52`, 99th pct `11.3 ms`), `presentDt p95 − p50` **`0.02 ms` med / `0.04 ms` p95 / `0.20 ms` max**, **`skippedGen=0`**, `staticSkips delta=0`, `gdPerCapture=1.00`, `genPerCapture=1.9995` (`4163/4164`), `inFlightGen max=1`, `90.4 Hz` aligned, `luma=1.0`, `VkQueryPool GPU` `3.84/3.91 ms` (`flow=2.50`, `gd=3.76`, `gen=1.94`, `sharpen=0.43`), `powerW avg=4.49 W` (USB charging), `0` errors.
- **`60 × 2×` (120 FPS, 80 s smooth Training Grounds 3D pan, 0% Sharpness, HDR OFF, 55.9–57.8°C):** `base` `60` med / `59.65` avg, `out` **`120` med / `119.43` avg** (`fps500=119.71` med), **`1% low` `117.23` med** (`116.70–117.83`, 99th pct `8.5 ms`), `presentDt p95 − p50` **`0.03 ms` med / `0.06 ms` p95 / `0.10 ms` max**, **`skippedGen=0`**, `staticSkips delta=0`, `gdPerCapture=1.00`, `genPerCapture=0.99`, `inFlightGen max=1`, `119.7 Hz` aligned, `luma=1.0`, `VkQueryPool GPU` `3.80/4.05 ms` (`flow=1.95`, `gd=3.38`, `gen=1.51`, `sharpen=0.37`), `powerW avg=5.39 W` (USB charging), `0` errors.
- **Note on visual filters:** With `Sharpness=97%` + `HDR Vibrance=50%`, `sharpenMs=2.58 ms` (`totalGpuMs=5.15 ms`); at `0%` Sharpness + `HDR OFF`, `sharpenMs=0.37–0.43 ms`.
- **Live Flow Scale sweep (`20% → 25% → 35% → 50% → 65% → 75% → 100% → AUTO`):** All 7 16-px aligned dimensions verified (`480×208`, `592×256`, `832×368`, `1200×528`, `1552×688`, `1792×800`, `2400×1072`) + `AUTO` (`1200×528`, `auto=true`), `luma=1.0` across all 39 active samples, `inFlightGen max=1`, `0` flicker/black frames, `0` Vulkan errors.
- **Zero-window auto-pause/resume (`dev.obsidian.frameforge`):** `IN_GAME=3 → SHADE=0 → RESUMED=3 → HOME=0 → RESUMED2=3` with instant resume (`5.13–15.69 ms`, zero pipeline rebuild).
- **APK (`GameZ-v1.0.0-beta.21.apk`):** `6,085,021` bytes, `minSdk 29`, `targetSdk 35`, `versionCode 22`, `arm64-v8a` only, `baseline.prof` present, SHA-256 `801f41ce49c8260d6011fd7d7360911b025a9b2e43cbe66b44df5a503c9969a2`.

## v1.0.0-beta.20 (Open Beta) — 2026-12-20

Root-cause fix for "Display over other apps: Not allowed" on OnePlus 15 (OxygenOS 17 / Android 17) and Android 14–17 sideloaded installs via `IEnhancedConfirmationManager`, plus above-the-fold Setup polish and clean post-unlock redirect.

### Fixed & Improved
- **Root-cause Enhanced Confirmation Mode (ECM) unlock on Android 14–17 & OnePlus 15 / OxygenOS 17:** Upgraded `FrameForgeUserService.clearEnhancedConfirmationRestriction` to inspect `IEnhancedConfirmationManager.isRestricted("android:system_alert_window")` and `isClearRestrictionAllowed`, call `setClearRestrictionAllowed(packageName, 0)` on fresh sideloaded installs where direct clearing would throw, then call `clearRestriction(packageName, 0)` and re-verify. Because OxygenOS does not revoke `MANAGE_ENHANCED_CONFIRMATION_STATES`, `ACCESS_RESTRICTED_SETTINGS` flips from restricted to `allow` even with `persist.sys.permission.enable=true` (Developer Options "Disable permission monitoring" left OFF).
- **Above-the-fold Setup card & instant post-unlock flow:** Shortened Battery & Overlay card descriptions and OEM guidance so both **Auto-Unlock via Engine** and **Open App Info** sit cleanly above the fold without scrolling, hid redundant reassurance text while ungranted, switched to a green **`"Not allowed" lock cleared!`** card when the ECM lock lifts, and automatically opened `ACTION_MANAGE_OVERLAY_PERMISSION` after **Auto-Unlock via Engine** completes.
- **Dashboard & shell hardening:** Updated the Dashboard overlay fallback prompt to guide directly to the unlocked toggle (or optional `Disable permission monitoring` toggle for zero-tap auto-grant), and hardened `PID` parsing (`head -n 1 ... | tr -d '\r\n '`) in `DAEMON_COMMAND` and `PC_ADB_COMMAND` to remove shell `[` warnings.

### Verified on OnePlus 15 (CPH2747, Android 17 / OxygenOS V17.0.0)
- **Android Gradle unit tests:** 40/40 passed (including `ecmActionHandlesFreshAcknowledgedAndUnrestrictedStates`).
- **Live ECM unlock with `persist.sys.permission.enable=true`:** `ecm clearRestriction package=dev.obsidian.frameforge ok=true`, `ACCESS_RESTRICTED_SETTINGS: allow`, zero `/system/bin/sh` warnings, daemon registered UID 2000 cleanly.
- **Unlocked toggle & Setup UI:** Both **Auto-Unlock via Engine** and **Open App Info** rendered cleanly above the fold; green **`"Not allowed" lock cleared!`** state confirmed; tapping **Grant** opened the bright, unlocked `Display over other apps` switch for `GameZ Beta 1.0.0-beta.20` (re-enabled cleanly, `3 / 3 GRANTED`).
- **Engine Arm on Android 17:** Clean fallback to user consent when firmware blocks silent `PROJECT_MEDIA`, `capture 1272x2772 vd=true` started cleanly with zero crash, and clean disarm left zero lingering services.

## v1.0.0-beta.19 (Open Beta) — 2026-12-20

OnePlus 15 / Android 14–16 restricted overlay auto-unlock, unstoppable 4-tier update alerts, Mali / Dimensity / Adreno 6xx Vulkan 1.1 flow defaults + runtime fallback (protecting POCO X7 Pro), 120 Hz auto-align & ColorOS/One UI refresh-lock fixes, stale-daemon auto-upgrade, screen-recorder auto-pause/resume, and launch debounce (#117–#124).

### Fixed & Improved
- **OnePlus 15 / OxygenOS 15–16 "Display over other apps: Not allowed":** Upgraded the companion daemon to grant `ACCESS_RESTRICTED_SETTINGS` and `SYSTEM_ALERT_WINDOW` across `--uid`, package, and `--user 0`; added **Auto-Unlock via Engine** directly inside the Setup overlay card (plus automatic retry when starting the overlay while connected) and OEM-specific manual unlock steps.
- **Update notifications delivered to every user:** Replaced the single-endpoint silent checker with a 4-tier chain (`raw.githubusercontent.com` → `cdn.jsdelivr.net` → `releases/latest` redirect → `api.github.com`) with 10 s timeouts, UTF-8 BOM stripping, and cache-busting; added high-priority Android update notifications, a one-time-per-release Update dialog, a 4-hour background watcher inside the overlay service, and an in-game Control Dock update pill.
- **Refresh-rate auto-align & OEM refresh lock (#117, #121, #122, #123):** Fixed `alignedRefreshHzFor` selecting `60 Hz` instead of `120 Hz` on 120 Hz panels during 30 FPS screens, updated ColorOS / OxygenOS `oplus_customize_screen_refresh_rate` to write High Refresh (`"1"`) instead of Auto (`"3"`), and formatted `min_refresh_rate` / `peak_refresh_rate` as floats (`120.0`) on One UI and ColorOS.
- **Mali / Dimensity / Adreno 6xx smoothness & POCO X7 Pro protection (#92, #118, #119, #120, #121, #122, #123):** Defaulted PowerVR, Mali-G52/G57/G68/G76/G77/G78/G610(≤MC4)/G615(≤MC4), and Adreno ≤ 619 to the lean 5-pass Vulkan 1.1 flow engine; added automatic runtime fallback from the 28-pass path to the 5-pass Vulkan 1.1 flow engine when low-scale GPU times stay elevated; added sustained `<22 FPS` overload auto-bypass; and added `com.xiaomi.migameservice` to transient booster exclusions.
- **Governor budget clamp, VSync guard & manual overload safety (#117, #120):** Clamped GPU governor target output FPS to active panel refresh rate, ignored mutex-stalled `on_frame` callbacks when sampling display refresh, tightened refresh demotion to require ≥87.5% agreement, and fixed manual-mode catastrophic overload stepping down directly from requested multiplier (e.g., `2× → 1×`) with clean recovery.
- **Stale daemon auto-upgrade, screen-recorder auto-resume & launch debounce (#117, #120, #123, #124):** Moved outdated-daemon auto-upgrade ahead of the disarmed guard so upgrading users never stay stuck on `daemonVersion=0`, paused gracefully and auto-resumed after external screen recordings finish (when using silent capture), and added a 3.5-second game launch debounce guard.

### Verified on POCO F5 (Snapdragon 7+ Gen 2, 2400×1080)
- **Host Rust tests:** 21/21 passed. **Android Gradle unit tests:** 38/38 passed. **On-device Rust GPU & cross-vendor fallback self-tests:** 30/30 passed (`vk11` `analysis_flow_ms=1.631`, `synth_ms=0.585`).
- **UID 2000 restricted overlay grants:** 6/6 `cmd appops` grants (`ACCESS_RESTRICTED_SETTINGS` & `SYSTEM_ALERT_WINDOW`) exited with code `0`.
- **30 × 3× (90 Hz):** `mActiveModeId=3` (`90.2 Hz`), `base=30 out=90` (`fps500=90.19`), `presentDtMs=11.09/11.10/11.12` (spread `0.01 ms`), `skippedGen=0`, `missedVsyncPct=0.0%`, `tgtSlipMs=-0.01 ms`, `luma=1.00`, `0` errors.
- **30 × 2× (120 Hz preserved):** `mActiveModeId=2` (`119.7 Hz`, never down-locked to `60 Hz`), `base=30 out=60` (`fps500=59.86`), `presentDtMs=16.71/16.73/16.74` (spread `0.02 ms`, median `0.04 ms`), `skippedGen=0`, `missedVsyncPct=0.0%`, `scale=0.50` (`1200×528`), `luma=1.00`, `0` errors.
- **Zero-window pause/resume (`ty=APPLICATION_OVERLAY`):** `in_game=3 → shade=0 → resumed=3 → home=0 → resumed2=3`.
- **Update checker live probe:** Resolved `v1.0.0-beta.18` via `raw` tier cleanly (`newer=false` on `beta.19`).

## v1.0.0-beta.18 (Open Beta) — 2026-12-20

Major real-time frame-pacing stability, Auto Flow Scale GPU Budget Governor, dynamic per-device Hz alignment, and zero-flicker 16-px Flow Scale overhaul.

### Fixed & Improved
- **Zero-hole VSync scheduling & phase-locked cadence:** Replaced single-frame dt pacing with a median-filtered PLL base-cadence estimator, added `compute_next_cycle_anchors` to eliminate self-sustaining `22.2/11.1 ms` VSync holes and frame collisions, tracked per-tick arrival timestamps for accurate latency reporting, and reset SurfaceFlinger presentation lead on refresh-rate switches.
- **Auto-Align vs Refresh Watchdog conflict:** Ordered auto-align ahead of watchdog checks, added a holdoff guard during pending alignment transitions, and added a `refreshOnly` override fast path so switching `2× ↔ 3×` smoothly aligns refresh without a `90 → 120 → 90` bounce.
- **Dynamic per-device Refresh Rate Lock (60–240 Hz):** Automatically detects panel modes (`60 / 90 / 120 / 144 / 165 / 180 / 240 Hz`), displays only rates your screen supports, and auto-aligns panel Hz to `targetOutputFps` (`90 Hz` for `30×3×`, `120 Hz` for `60×2×`).
- **Auto Flow Scale & GPU Budget Governor (`AUTO / 25%–100%`):** Fixed two bugs that disabled Frame Gen in `AUTO` mode (`earliest_present_time` VSync miss misattribution and transient high-Hz menu FPS ratcheting), added ultra-fast `25%` tier with strict 16-pixel aligned pyramid dimensions across all 6 tiers (`592×256` to `2400×1072` at 2400×1080), monotonic hysteresis step-down / 4 s clean recovery, hard `capK` safety floor, and strict 1-in-flight non-blocking intermediate drops (`GPU CAP`).
- **Closed-loop presentation timing:** Added `VK_EXT_present_timing` + `VK_KHR_present_id2` support with `VK_GOOGLE_display_timing` and `AChoreographer` fallbacks, plus live `VkQueryPool` GPU timestamp feedback and `mediump` RCAS tuning.

### Verified on POCO F5 (Snapdragon 7+ Gen 2, 2400×1080)
- **30 × 3× (90 FPS, 60 s active pan):** `base` 29.90 / 30.0 med, `out` 89.66 / 90.0 med (`fps500` 90.19), `1% low` 88.78 med / 89.59 max, `presentDt p95−p50` 0.01 ms med / 0.13 ms max, `0` skipped frames, `0.0%` missed VSyncs, `gdPerCapture == 1.00`, `90 Hz` locked.
- **60 × 2× (120 FPS, 60 s active pan):** `base` 60.02 / 60.0 med, `out` 119.61 / 120.0 med (`fps500` 119.71), `1% low` 117.89 med / 118.81 max, `gpuTimeMs` 3.70 ms med, `presentDt p95−p50` 0.03 ms med / 0.09 ms max, `0` skipped frames, `120 Hz` locked.
- **Flow Scale sweep (`25%→35%→50%→65%→75%→100%→50%`):** 6 atomic rebuilds, all 16-px aligned, `luma == 1.0`, `inFlight <= 1`, `0` Vulkan errors.
- **Overload Governor & Zero-Window pause/resume:** Smooth step-down (`0.35→0.25`, `capK 3→2→1`) and clean recovery; manual `100%` overload dropped 137 intermediate frames with `inFlight <= 1` while holding `30 FPS` base; `0` overlay windows on Notification Shade & Home with instant resume (`3` windows); `26/26` on-device Rust GPU & cross-vendor fallback self-tests passed.

## v1.0.0-beta.17 (Open Beta) — 2026-12-20

Always-visible right-edge overlay beacon, cleaner Control Dock layout, and vertical beacon drag fix.

### Fixed
- **Right-edge overlay button (Edge Beacon) hidden behind compositor:** Enforced WindowManager Z-order via `bringToFront()` across surface attach, resume, and retry so the Edge Beacon, Metrics HUD, Crosshair, and Control Dock always stay strictly above the fullscreen frame-generation surface (verified in SurfaceFlinger on POCO F5: compositor `z=5`, beacon `z=6`, HUD `z=7`).
- **Edge Beacon contrast & dragging:** Widened touch target to `34×92 dp`, removed software `saveLayerAlpha()`, drew a high-contrast Matte Obsidian pill with outer border, unclipped Deep Burgundy (`#9E1B3B`) accent strip, and inward-pointing Pearl White chevron, cleaned up lifecycle redraws, and fixed the vertical drag `lastRawY` overwrite bug.
- **Control Dock & Engine tab clutter:** Removed the middle high-FPS hint box between `FRAME GENERATION` and `FLOW SCALE` so all controls sit cleanly in view without clipping.

### Includes
- All `v1.0.0-beta.16` improvements: zero-flicker Vulkan synchronization (pre-rotation resize fix, AHB queue-ownership barriers, WAR/WAW compute barriers, NaN/Inf shader guards, runtime FP16→FP32 fallback), 1-VSYNC lower-latency pacing, overload cooldown backoff, narrow non-dimming Control Dock, oriented HUD bounds with 450 ms drag lock + `RESET POS`, and cross-OEM refresh/pairing hardening.

## v1.0.0-beta.16 (Open Beta) — 2026-12-20

Major cross-device stability, zero-flicker Vulkan synchronization, low-latency pacing, overlay ergonomics, and OEM compatibility release (#13, #16, #17, #30, #32–#34, #36, #44, #45, #48, #50, #51, #53–#55, #60–#62, #65–#67, #70–#95, #98–#106, #108–#116).

### Fixed
- **Flicker, black frames & swapchain resize thrash (#16, #44, #53, #76, #83, #86, #90, #93, #108, #113):**
  - Fixed `resize()` comparing physical rotated swapchain extents against logical dimensions (eliminating continuous swapchain teardown and blank frames under `ROTATE_90`/`ROTATE_270`), with automatic `IDENTITY` swapchain fallback.
  - Preserved AHB producer contents across external/foreign queue ownership using `GENERAL` acquire and matching release barriers, and expanded compute barriers to full `SHADER_WRITE | SHADER_READ` synchronization.
  - Added automatic runtime **FP16 → FP32 fallback** when generated frames probe black/corrupt, plus `precision highp float`, `writeonly`, and explicit NaN/Inf clamping across all shaders.
  - Kept HDR Vibrance active with its toe-protected curve even when Spatial Sharpness is temporarily bypassed for GPU headroom.
- **Latency, overload oscillation, GPU coverage & CPU efficiency (#17, #32–#34, #45, #51, #54, #60–#62, #65, #67, #70, #72–#75, #79, #81, #85, #88, #89, #91, #95, #98, #109, #111, #112, #114, #116):**
  - Cut presentation lead to **1 VSYNC** when draw + post time fits within 75% of the refresh period, raised in-flight capture slots to 4, and eliminated premature `Image.close()` token races.
  - Removed permanent overload detachment in favor of non-destructive cooldown backoff (120→240→480 frames) and sticky `25%` flow-scale recovery.
  - Defaulted PowerVR, Mali-G52/G57/G68 MC2, and Adreno ≤ 619 to `25%` Flow Scale; eliminated per-frame heap allocations in timing/scheduler/HUD graph hot paths; relaxed foreground polling during active gameplay and gated frame-interval polling on `showGraph`.
  - Fixed `isGamePackage()` auto-detection for Free Fire and major titles while keeping user removals respected and adding a 2-tick debounce for transient OEM game-booster popups.
- **Overlay dimming, HUD position & Restricted Settings (#50, #55, #80, #92, #99, #103, #105, #115):**
  - Replaced the fullscreen `MATCH_PARENT` Control Dock window with a narrow edge-docked `WRAP_CONTENT` window using `FLAG_WATCH_OUTSIDE_TOUCH`, eliminating full-screen dimming on OriginOS and Android 15–17.
  - Fixed HUD jumping to the middle of landscape screens using oriented display bounds, hardened multi-touch drag lock (450 ms stationary hold + active-pointer tracking + haptic arm), added a 1-tap **RESET POS** button on the Metrics tab, fixed crosshair redraw on visibility return, and added a **Restricted Settings** unlock card on Display Over Other Apps.
- **OEM refresh lock & capture reliability (#13, #36, #48, #71, #87, #94, #102, #104):**
  - Added Honor MagicOS `0/1/2` `hw_screen_refresh_rate` enum handling, `144 → 120 Hz` fallback, reflective `SurfaceControl.Transaction.setFrameRate()` hints, and plain-usage `ImageReader`/`VirtualDisplay` retry on 0-frame capture.
- **Wireless Debugging & pairing (#30, #66, #77, #78, #82, #84, #100, #101, #106, #110):**
  - Required `A_OKAY` before treating EOF/timeout as daemon launch success, broadened Conscrypt SSL certificate revocation matching, added NSD loopback fallback, upgraded pairing notification to `NotificationCompat` reply + **Open in app** action, added mobile-data & split-screen guidance, and added `shutdownForUpgrade()` fallback for stale daemons.
- **Brand & closed-source hygiene:**
  - Removed all legacy manifest status strings so the UI consistently shows **Z FRAME GENERATOR** and transitioned `HM-dev3/Gamz` to binary/docs releases only (free open beta, zero activation lock).

### Verified
- Host Rust tests: 9/9 passed. Android Gradle unit tests: passed.
- On-device POCO F5 (Adreno 725, 2400×1080 120 Hz) GPU self-tests: Vulkan 1.1 + forced FP32 passed (`analysis_flow_ms=2.633`, `synth_ms=1.359`, zero flicker/NaN/errors).
- Live PUBG MOBILE verification: `3×` at `gdPerCapture=1.00`, 90+ presents/s, `totalGpuMs=5.33–6.62 ms`, `0` crashes, narrow `803×950` Control Dock with outside-tap dismissal, instant Home zero-window pause, and `11.65 ms` resume.
## v1.0.0-beta.15 (Open Beta) — 2026-12-19

Fixes the `beta.14` slow UID 2000 daemon startup timeout regression (`ERR_DAEMON_START_BLOCKED`), raises daemon registration timeout headroom, and fixes the stray blue Edge Beacon accent (#74, #75, #76, #77, #78, #79, #80, #81, #82, #83, #84).

### Fixed
- **Slow `~24s` UID 2000 daemon startup regression (#77, #78):**
  - Replaced the per-PID `/proc/[0-9]*` + `tr` loop in `DAEMON_COMMAND` and `PC_ADB_COMMAND` with `pidof app_process app_process64` + `grep -a -q PrivilegedDaemonMain "/proc/$p/cmdline"` (~160× faster cleanup, ~2.4–2.5 s end-to-end including the 2 s settle delay, zero self-kill).
  - Raised `DAEMON_REGISTRATION_TIMEOUT_MILLIS` from `8000L` to `12000L` to prevent premature `ERR_DAEMON_START_BLOCKED` timeouts on slower devices.
- **Edge Beacon accent color (#80):**
  - Replaced the stray blue accent (`#7BB8FF`) on `EdgeBeaconView` with GameZ Deep Burgundy (`#9E1B3B`).
- **Tests:**
  - Updated `GameOverlayGuardTest` to assert fast `pidof app_process app_process64` + `grep -a -q PrivilegedDaemonMain` daemon startup and absence of slow `/proc` loops or self-killing `pkill -f`.

## v1.0.0-beta.14 (Open Beta) — 2026-12-19

Stale UID 2000 daemon hot-swap & version tracking, revoked ADB TLS certificate recovery, optional Battery setup with OEM guidance, scheduler warmup hysteresis, `mid`-tier Sharpness migration, zero-frame capture retry, and refresh watchdog endurance (#13, #36, #48, #60, #62, #63, #64, #65, #66, #67, #68, #69, #70, #71, #72, #73).

### Fixed
- **Stale UID 2000 daemon surviving APK upgrades (#71, #64, #36, #13, #48):**
  - Replaced `DAEMON_COMMAND` launch-only startup with a self-safe PID file + `/proc` `app_process*PrivilegedDaemonMain*` cleanup so upgrading in place always replaces older daemons cleanly (verified on-device with zero self-kill).
  - Added daemon/host `versionCode` handshake (`KEY_DAEMON_VERSION` / `KEY_HOST_VERSION`) with automatic in-daemon handoff on future upgrades and `daemonVersion=` reporting in **Copy Device Report**.
- **Revoked / unknown ADB TLS certificate recovery (#66):**
  - Detected `CERTIFICATE_UNKNOWN`, `BAD_CERTIFICATE`, `CERT_REVOKED`, `CERTIFICATE_EXPIRED`, and related TLS alerts across exception causes, automatically cleared stale paired state (`ERR_PAIRING_REVOKED`), and guided users straight back to fresh pairing.
- **Battery Optimization setup blocker (#69):**
  - Made **Unrestricted Battery** optional so setup can finish once **Notifications** and **Display Over Other Apps** are granted, added manufacturer-specific battery guidance + **Open App Info** shortcut, and added direct MIUI PowerKeeper fallback on Xiaomi/Redmi/POCO.
- **52–60 FPS warmup flapping & overload recovery (#72, #65, #73, #62, #67):**
  - Added skip-flow hysteresis (`1.55` enter / `1.78` exit, 4-frame streak) so borderline 60 FPS games stop flapping into `mode=warmup status=1`.
  - Made Flow Scale clamping thresholds budget-aware (`9.5–14.0 ms` / `11.0–16.0 ms`) and kept a sticky `25%` clamp when recovering from `overloadK=1`.
  - Added a one-time `mid`-tier migration resetting default `50%` Sharpness to `0%` (leaving `upper-mid` and `flagship` untouched).
- **Zero-frame capture retry & refresh watchdog endurance (#36, #71):**
  - Added a one-time `VirtualDisplay` + `ImageReader` retry with `USAGE_GPU_SAMPLED_IMAGE | USAGE_GPU_COLOR_OUTPUT` after 3 seconds with `0` captured images, appended `consent=`, `vd=`, and `imgAvail=` to `overlay=`, and raised `MAX_REFRESH_REASSERTS` from `8` to `24`.

### Added
- Added a short **Flow Scale** helper caption below the preset selector on the Engine tab (`Motion-tracking resolution · lower (25%–35%) runs cooler and faster`) (#73).

## v1.0.0-beta.13 (Open Beta) — 2026-12-19

Built-in MIT open-source **Vulkan 1.1 optical-flow + frame-interpolation compute backend**, unlocking Vulkan 1.1 GPUs including **Adreno 710, Adreno 619, Adreno 610, and Mali-G77 MC9** (#17, #32, #33, #45, #47, #50, #51, #54).

### Added
- **Open-source Vulkan 1.1 optical-flow backend (`rust/shaders/vk11_*.comp` & `vk11_flow_runner.rs`):**
  - Implemented 5 pure SPIR-V 1.0 compute shaders (`vk11_pyr_init`, `vk11_pyr_down`, `vk11_flow_est`, `vk11_flow_smooth`, `vk11_synthesize`) using only the base `Shader` capability and explicit `rgba8` / `rgba16f` storage image formats.
  - Added automatic Priority-2 fallback (`FrameGenRunner::Vk11`) whenever a GPU runs Vulkan 1.1 or a source build omits optional shader packs, while preserving the primary Vulkan 1.3 `FP16` / `FP32` engine unchanged.
  - Tuned 4-level hierarchical motion estimation with distance-regularized patch matching, 2×2 Lucas-Kanade refinement, 5-tap cross bilateral smoothing, and static early-out synthesis — benchmarked at `2.472 ms` analysis/flow + `1.285 ms` synthesis at `2400×1080` on Adreno 725 with clean edge interpolation and static-HUD preservation.
  - Added hardware-keyed pipeline cache persistence (`vk11_<key>.bin`), ping-ponged flow buffers, and `engine=vk11` / `engine=vk13` reporting in **Copy Device Report**.

### Changed
- **Vulkan 1.1 GPU defaults & UI status:**
  - Set `Adreno <= 618` (including Adreno 610) recommended Flow Scale to `25%` and added a one-time migration on `vk11` GPUs resetting default `50%` Sharpness to `0%` and capping Flow Scale to the GPU recommendation for smooth headroom.
  - Updated Engine status labels to display `Z FRAME GENERATOR · VULKAN 1.1 FLOW READY` on fallback GPUs, and made `HM-dev3/Gamz` ship a complete self-contained frame generator for source builders.

## v1.0.0-beta.12 (Open Beta) — 2026-12-19

90 Hz refresh watchdog & zero-stall passthrough, OriginOS consent capture overhaul, strict `SRGB_NONLINEAR` swapchain color fix, Android 15–17 ARR hints, `25%` Flow Scale + fast-copy shader path, and **All foreground apps** toggle (#13, #16, #34, #36, #44, #48, #53, #55, #60, #61).

### Fixed
- **90 Hz drop detection & passthrough stalls (#61):**
  - Updated the refresh-rate watchdog threshold from a fixed 60 Hz window (`14.5–40 ms`) to `max(expectedMs * 1.22, expectedMs + 1.8 ms)` so 90 Hz drops on 120/144 Hz panels are caught and reasserted immediately.
  - Passed immediate presentation timing (`desired_present_ns = 0`) in direct passthrough mode to eliminate periodic 3-VSYNC stalls when a game runs natively near the display refresh rate.
  - Clamped Flow Scale down (`35%` → `25%`) before dropping the frame multiplier on heavy analysis frames, and added concise in-app / drawer guidance when native FPS is too high for the selected integer multiplier.
- **OriginOS / Vivo 0-frame silent capture consent fallback (#36):**
  - Removed the 8-second window limit on 0-frame silent capture stops and triggered `consent-capture-required` directly from the black-screen watchdog when 0 frames arrive from silent capture.
  - Requested `MediaProjectionConfig.createConfigForDefaultDisplay()` on Android 14–16 so consent capture targets the full display rather than a single app.
- **Swapchain color mismatch (#53):**
  - Updated Vulkan swapchain selection to strictly prefer `R8G8B8A8_UNORM` / `B8G8R8A8_UNORM` paired with `SRGB_NONLINEAR` over wide-gamut formats, added exact sRGB-to-linear conversion for `_SRGB` swapchains, and added `fmt=` and `cs=` to `swapchain=` in **Copy Device Report**.
- **Android 15–17 ARR & OEM refresh lock hardening (#13, #48):**
  - Added reflective `SurfaceControl.Transaction.setFrameRateCategory(HIGH)` and `setFrameRateSelectionStrategy(OVERRIDE_CHILDREN)` hints on the overlay layer when targeting `>= 85 Hz` (reasserted by the refresh watchdog) and added `system/user_refresh_rate` to Honor MagicOS, Vivo OriginOS, and ColorOS/OxygenOS profiles.

### Added
- **25% Flow Scale & fast-copy shader path (#16, #34, #44, #60):**
  - Exposed `25%` as a selectable Flow Scale preset (with adaptive `35% -> 25%` overload clamping) and added a minimal 1-tap `copy.frag` swapchain presentation pipeline used automatically whenever Sharpness and HDR Vibrance are off or bypassed.
- **All foreground apps toggle (#55):**
  - Added an **All foreground apps** switch on the Engine tab so unlisted or modded games activate the HUD and engine immediately while preserving zero-window auto-pause over Home, GameZ, Notification Shade, and Lockscreen.

## v1.0.0-beta.11 (Open Beta) — 2026-12-19

Open-source release under the MIT License, Android 16 overlay layout fix, `MATCH_CONTENT_FRAMERATE_NEVER` 120 Hz lock, Wireless Debugging error visibility & shell rejection fix, and mid-range post-process bypass + Flow Scale overload clamp (#25, #42, #56, #57, #58, #59).

### Changed
- **Open-sourced under the MIT License:** Full Kotlin + Jetpack Compose + Rust + Vulkan source code is now published on GitHub (`HM-dev3/Gamz`) with contributor-friendly Gradle defaults (private signing keys and third-party shader binaries remain excluded via `.gitignore`; official signed APKs continue shipping on GitHub Releases).

### Fixed
- **Android 16 corner-crop / small-screen black overlay (#25, #42):**
  - Removed fixed `SurfaceHolder.setFixedSize()` on the `MATCH_PARENT` overlay `SurfaceView` in favor of `setSizeFromLayout()` and used laid-out view dimensions on surface create/resize.
  - Detached the `VirtualDisplay` surface before calling `resize()` on orientation changes so Android 16 recalculates the landscape mirror transform cleanly.
  - Added `view=<W>x<H> cap=<W>x<H>` to `overlay=` in **Copy Device Report**.
- **Android 17 / One UI 9 / MagicOS / HyperOS mid-game 60 Hz clamping (#13, #48, #52):**
  - Applied `cmd display set-match-content-frame-rate-pref 0` (`MATCH_CONTENT_FRAMERATE_NEVER`) while locking high refresh rates, saving and restoring the original preference cleanly on session exit.
  - Tightened the in-game refresh watchdog cooldown (`12s -> 6s`, max attempts `4 -> 8`).
- **Wireless Debugging stuck `DISCOVERING` & silent `A_CLSE` rejections (#58):**
  - Preserved `ERROR` state during discovery restarts, cleared `pairingSuppressAuto` immediately after pairing succeeds, recorded `lastError=` in **Copy Device Report**, retried remaining candidate hosts after failed shell sessions, flagged rejected shells lacking `A_OKAY`, and hardened `pm path` with `head -n 1` for split APKs.
- **Mid-range Mali / Adreno 710 overload protection (#56, #57, #25):**
  - Extended automatic post-process bypass to also engage at `overloadK <= 2` when sharpness is heavy (`>5 ms` and `perGenMs > 85%` of frame budget) or anytime `sharpenMs > 7.5 ms`.
  - Added sustained optical-flow overload clamping that temporarily drops Flow Scale down to `35%` when analysis exceeds `14 ms` for 4 consecutive cycles, releasing cleanly once load recovers.

## v1.0.0-beta.10 (Open Beta) — 2026-12-19

Android 17 / flagship 60 Hz display-lock overhaul, screen-recording coexistence, Vivo/iQOO OriginOS consent fallback, honest Vulkan 1.1 capability reporting with zero idle overhead, and prominent Manual Connect Port UX (#13, #36, #45, #46, #48, #49, #50, #51, #52).

### Fixed
- **Mid-game 60 Hz clamping on Honor MagicOS, Samsung One UI 9, and Xiaomi HyperOS 4.0 (#13, #48, #52):**
  - Added dedicated Honor MagicOS and Vivo/iQOO OriginOS profiles and wrote all profile refresh-rate keys unconditionally on lock instead of skipping extended keys when `mActiveModeId` transiently reports 120 Hz.
  - Prioritized `renderFrameRate` over stale `mActiveModeId` in active refresh detection so LTPO/VRR drops to 60 Hz are caught accurately.
  - Applied temporary `cmd display set-user-preferred-display-mode <W> <H> <HZ> 0 false` locking (cleanly restored on session exit via `clear-user-preferred-display-mode 0` or the previous user mode) alongside `SurfaceControl.Transaction.setFrameRate`.
  - Added an in-game refresh watchdog that detects sustained 60 Hz clamping (`>= 14.5 ms` measured refresh while targeting `>= 90 Hz`) and reasserts the lock cleanly.
- **Screen recording & Discord screen share killed after ~2 seconds (#49):**
  - Added active `MediaProjection` owner detection (`dumpsys media_projection`), deferred silent reacquire while paused/in the Notification Shade, and yielded cleanly when another app owns capture instead of fighting over `MediaProjection`.
- **Vivo / iQOO OriginOS `projection-external-stop submitted=0` (#36):**
  - Automatically falls back to Android's standard one-time screen-capture consent dialog if the firmware kills a silent capture binder twice with 0 captured frames.
- **Misleading `READY` status & wasted GPU overhead on Vulkan 1.1 GPUs (#45, #50, #51):**
  - Probed real Vulkan 1.3 API + required feature + format support at runtime and exposed `vulkan=... fgSupported=...` in **Copy Device Report**.
  - Replaced the misleading `READY` label on Vulkan 1.1 drivers (such as Adreno 610/710 and Mali-G77 MC9) with `REQUIRES VULKAN 1.3`, added a clear notice card, prevented attaching the compositor for `multiplier > 1`, and applied a one-time migration resetting default `50%` sharpness to `0%` so HUD, Deep Booster, Crosshair, and Refresh Lock run with 0 ms compositor overhead.
- **Wireless Debugging Manual Connect Port discoverability (#46):**
  - Promoted **Auto-Connect (Already Paired)** and **Manual Connect Port (Skip mDNS)** into a top card right below Engine Status whenever already paired, auto-expanding on `ERR_CONNECT_PORT_NOT_FOUND`.

## v1.0.0-beta.9 (Open Beta) — 2026-12-19

GPU overload guard overhaul, post-process overload bypass, discrete refresh-rate snapping, `>2560 px` `upper-mid` 35% Flow Scale migration, `MATCH_PARENT` overlay layout, and expanded `sched=` diagnostics (#29, #39, #40, #42).

### Fixed
- **99% GPU spike & severe FPS drops on mid-range Mali and Adreno 6xx (#29, #39):**
  - Updated the adaptive overload guard to account for `gdMs` (the heaviest compute pass on Mali), total analysis time (`flowMs + gdMs`), game frame-interval budget, and heavy post-processing (`sharpenMs > 8 ms`).
  - Added automatic post-process overload bypass (temporarily zeroing Sharpness & HDR Vibrance when `overloadK = 1` and `sharpenMs > 6 ms`, recovering below `4 ms`) so low-headroom GPUs stop losing 12 ms/frame even during passthrough.
  - Extended one-time automatic Flow Scale migration from legacy `50%` down to recommended `35%` for `>2560 px` `upper-mid` GPUs (e.g., 2712×1220 Mali-G610 MC4).
- **Bogus `11.9 ms` (~84 Hz) refresh-window averaging (#39, #42):**
  - Replaced raw VSYNC EMA override with a 16-sample rolling window snapped to discrete refresh rates (60/90/120/144 Hz), only overriding `VK_GOOGLE_display_timing` when ≥75% of recent samples agree.
- **Landscape overlay window sizing (#42):**
  - Switched overlay `WindowManager.LayoutParams` width/height to `MATCH_PARENT` while keeping `SurfaceHolder.setFixedSize` aligned to physical orientation so rotated Android 16 displays never clip or shift the overlay window.
- **Expanded scheduler diagnostics (#40):**
  - Enriched `sched=` in **Copy Device Report** with `flowScale`, `bypassPost`, `outMeas`, `outSub`, `realOk`, `genOk`, `gdMs`, `flowMs`, `genMs`, `shMs`, and recent `deltas=[...]` to distinguish SurfaceFlinger 60 Hz scanout clamping from submit pacing.

## v1.0.0-beta.8 (Open Beta) — 2026-12-19

Vulkan WSI semaphore synchronization, 4-image swapchain buffering, frame-scheduler ordering & timing fixes, Samsung One UI LTPO 120 Hz preservation, Games tab launch reliability, and in-game diagnostic preservation (#29, #31, #35).

### Fixed
- **Out-of-order frames, flicker, and dropped frames on Mali & Adreno GPUs (#29, #31):**
  - Wired per-slot Vulkan acquire semaphores and per-swapchain-image render-finished semaphores across queue submit and present, eliminating unsynchronized WSI acquisition and presentation.
  - Standardized swapchain image allocation to 4 images (within surface limits) across initial create, resume, and resize.
  - Filtered retained real-frame ticks strictly to the non-overwritten previous history slot (at most 1 tick) to stop stale frames from presenting out of order.
  - Detected sustained Choreographer vs. `VK_GOOGLE_display_timing` refresh mismatches (after 12 samples, >33% divergence) so Adaptive/ARR throttling is respected cleanly, and cleared stale optical-flow timings on direct passthrough.
- **Samsung One UI LTPO 120 Hz lock (#31):**
  - Mapped high-refresh `secure/refresh_rate_mode` to `1` (Adaptive high refresh) by default on One UI, with fallback to legacy `2` only when resting mode was not `1`.
- **Games tab launch failures on ColorOS 15 and other OEMs (#35):**
  - Added multi-step intent resolution (launcher, `queryIntentActivities`, Leanback) with retry after unhiding, plus a UID 2000 privileged launch fallback (`am start` / `monkey`) if direct `startActivity` is blocked.
  - Fixed Deep Booster `boostNow()` dropping the `onComplete` callback when a boost is already running.
  - Added a clear inline notice card in the Games tab for launch/engine errors with a one-tap **Activate** button when the privileged engine is offline.
- **Landscape telemetry preservation & diagnostics (#29, #31):**
  - Synced `VirtualDisplay` orientation before reattaching the overlay surface on resume.
  - Recorded `lastActiveSnapshot` and in-game Vulkan diagnostics only while steady-state `ACTIVE_IN_GAME` and revealed so exiting to portrait no longer overwrites in-game reports.
  - Added `sched=mode=... refreshMs=... backendMs=... vsyncMs=... overloadK=... acqTimeouts=... genPerCap=...` to **Copy Device Report**.

## v1.0.0-beta.7 (Open Beta) — 2026-12-19

Direct 1:1 passthrough fix, Manual Connect Port fallback, multi-retry projection recovery, oriented capture init, QHD+ flow-scale tuning, and hard LTPO display-mode voting (#13, #24, #25, #26, #28, #29).

### Fixed
- **106 → 51 FPS halving & stutter on high-FPS games (#29):**
  - When optical flow is skipped near display refresh rate, real frames are now presented directly 1:1 on the render thread instead of waiting on delayed `on_frame` ticks, and integer `k = 1` cadence targets `refresh` instead of `smoothed`.
- **Wireless Debugging `ERR_CONNECT_PORT_NOT_FOUND` after pairing (#24, #28):**
  - Added a **Manual Connect Port (Skip mDNS)** input (auto-expanded on `ERR_CONNECT_PORT_NOT_FOUND`) accepting `PORT` or `IP:PORT` directly from the Wireless Debugging screen.
  - Enabled **Auto-Connect (Already Paired)** to restart mDNS discovery whenever paired, and increased automatic discovery restarts during post-pairing connect wait (at 3s and 7s).
  - Updated troubleshooting note for cellular-only users (brief Wi-Fi/hotspot or PC ADB once per reboot).
- **Silent projection drops & landscape capture init (#25, #26):**
  - Retries silent MediaProjection reacquisition up to 4 times with backoff (`350 / 800 / 1500 / 2500 ms`) before stopping on external stops.
  - Initializes `VirtualDisplay` directly in the active screen orientation instead of starting portrait and swapping 500 ms later.
- **QHD+ flow-scale budget & hard LTPO 120 Hz mode lock (#13):**
  - Defaulted `> 2560 px` QHD+ displays (e.g., 2800×1280 flagships) to **35%** flow scale (~51% fewer optical-flow pixels; `<= 2560 px` remains **50%**).
  - Added `preferredDisplayModeId` matching and `FRAME_RATE_COMPATIBILITY_FIXED_SOURCE` voting on the compositor surface.
  - Added `display=active=...Hz peak=...Hz size=...` to **Copy Device Report**.

## v1.0.0-beta.6 (Open Beta) — 2026-12-19

Play Protect & Accessibility removal, permanent release signing key, ColorOS 17 / OxygenOS 16 auto-pause & splash watchdog fixes, Adreno 810 / Mali-G615 MC2 flow-scale tuning, adaptive GPU overload guard, and LTPO 120 Hz voting (#13, #19, #20, #21).

> **Upgrade Notice:** Starting with `v1.0.0-beta.6`, GameZ is signed with a permanent private 4096-bit RSA release key instead of the debug keystore. Users upgrading from `v1.0.0-beta.1`–`beta.5` must **uninstall the old beta once** before installing `v1.0.0-beta.6` (future updates from `beta.6` onward install directly over the existing app).

### Fixed
- **Google Play Protect & Restricted Settings block (permanent fix):**
  - Completely removed `BIND_ACCESSIBILITY_SERVICE` and the legacy Accessibility overlay service — setup now requires only 3 standard permissions (`Notifications`, `Unrestricted Battery`, and `Display Over Other Apps`).
  - Migrated all in-game rendering and controls to display-bound `TYPE_APPLICATION_OVERLAY` with UID 2000 `setSkipScreenshot` + `setTrustedOverlay` and automatic cleanup of any leftover legacy GameZ accessibility entry.
  - Switched release builds to a permanent private 4096-bit RSA release signing key (`CN=GameZ, OU=Engineering, O=HM-dev3, C=US`).
- **FPS dropping to 0 / frame gen stopping after ~5s (#19):**
  - Fixed collapsed `NotificationShade` false positives on ColorOS 16/17, OxygenOS, and One UI by prioritizing `isOnScreen` / `isVisible` over retained `mHasSurface=true`.
  - Preserved launched session targets and library/profile packages across pauses so games without `CATEGORY_GAME` stay active when returning.
  - Extended the pre-reveal dark-splash watchdog from 6s to 15s when the compositor, exclusion, and frame stream are healthy, reset the latch on explicit user pipeline changes, and added SurfaceFlinger FPS fallback while settling or detached.
  - Enriched persisted `overlay=` diagnostics with `state`, `fg`, `target`, and `stop` reason.
- **Adreno 810 lag / touch delay & Mali-G615 MC2 tier (#20):**
  - Reclassified `Adreno 810` and `Mali-G615 MC2` (2-core Mali-G6xx) to `mid` (35% default flow scale) and `Adreno 750` / `830+` to `flagship` (50%), with a one-time automatic migration from old `50%` defaults to `35%` on affected `mid` GPUs.
  - Added an adaptive GPU overload guard with hysteresis that steps down generation multiplier and skips optical flow only during sustained GPU saturation, protecting game FPS and touch responsiveness.
- **LTPO 120 Hz display voting (#13, #21):**
  - Added explicit `preferredRefreshRate` and `Surface.setFrameRate` voting on the compositor surface so LTPO displays (Honor MagicOS, OxygenOS) stay locked at 120 Hz instead of settling at 60 Hz.

## v1.0.0-beta.5 (Open Beta) — 2026-12-19

Accessibility Restricted Settings, Mali-G720/Dimensity landscape rendering, One UI 120 Hz, and frame-pacing optimization release (#10, #11, #13, #14, #15).

### Fixed
- **Android 13–17 Restricted Settings accessibility block (#11):**
  - The UID 2000 companion daemon now grants `ACCESS_RESTRICTED_SETTINGS` / `SYSTEM_ALERT_WINDOW` (best-effort) and automatically enables `GameZOverlayAccessibilityService` immediately on connect.
  - Setup wizard now includes a one-tap **Open App Info** shortcut with 3-step unlock instructions and lets users continue once core permissions are granted so pairing can auto-enable Accessibility.
  - Added graceful `TYPE_APPLICATION_OVERLAY` fallback if an OEM still blocks Accessibility binding while Display Over Other Apps is allowed, upgrading back automatically when Accessibility connects.
- **Mali-G720 / Dimensity 8400 Ultra diagonal shift & CRT distortion (#10):**
  - Upgraded the presentation shader to `highp float` to eliminate FP16 coordinate quantization on >2048 px Mali displays.
  - Stopped recreating the Vulkan swapchain on `VK_SUBOPTIMAL_KHR` when the surface extent has not changed (preventing landscape thrash on Android WSI).
  - Switched the main render pass attachment to `LOAD_OP_CLEAR` with solid black so pixels outside letterboxed viewports never show uninitialized tile memory.
  - Added a spec-compliant immutable-sampler copy pipeline for drivers using true `VK_FORMAT_UNDEFINED` YCbCr external-format `HardwareBuffer` imports, and aligned `physicalScreenSize()` with hardware display rotation.
  - Classified `Mali-G720` / `G725` / `G620` / `G625` as `upper-mid` (50% default flow scale).
- **Samsung One UI 120 Hz lock & SD 8 Gen 3 stutter / heat (#13, #15):**
  - Mapped Samsung One UI `secure/refresh_rate_mode` properly (`0` for 60 Hz, `2` for 90/120 Hz instead of writing literal `"120"`).
  - Skipped optical-flow compute passes automatically when a game is already saturating the display refresh rate, cutting wasted GPU heat and throttling.
  - Widened integer cadence cap tolerance (`+0.06` to `+0.15`) so 60 FPS on 120 Hz displays locks stably to 2x without oscillating.
- **ColorOS / realme UI 16 black-screen protection (#14):**
  - Synced child `SurfaceControl` alpha explicitly alongside window alpha during hidden setup and reveal.
  - Added a 4.5-second post-reveal black-screen watchdog and persisted last-session Vulkan/overlay diagnostics across app restarts.
- Fixed `privilegedUid` reporting (`uid=-1`) when already connected during pairing flow, and corrected fallback transport reporting.

### Improved
- `Copy Device Report` now preserves the previous session's Vulkan/overlay report after restart and includes live `ahb_import`, `swapchain`, and overlay `host` diagnostics.

## v1.0.0-beta.4 (Open Beta) — 2026-12-19

Black-screen root-cause fix release (#8, #9).

### Fixed
- **Inverted `SyncFence.isValid` check (`GameOverlayService`):** API 33+ returns an invalid `SyncFence` when a VirtualDisplay buffer is already signaled. Dropping `!fence.isValid` frames silently starved the compositor; invalid fences are now treated as ready immediately.
- **Opaque overlay window blackout & watchdog:** Attached the compositor window with `PixelFormat.TRANSLUCENT` and `lp.alpha = 0f` (keeping the Vulkan `SurfaceView` opaque), revealing it only after both `setSkipScreenshot` exclusion and valid non-black frames succeed, with a 6-second auto-detach watchdog and immediate detach on compositor init failure so the game can never be stuck behind a black screen.
- **Vulkan AHB `external_format` check:** Only activates the YCbCr external-format path when `format == VK_FORMAT_UNDEFINED && external_format != 0` instead of whenever `external_format != 0` (fixing black/failed sampling on drivers that populate both), with detailed import error logging.
- **Vulkan 1.1/1.2 device feature chain:** Replaced `VkPhysicalDeviceVulkan11Features` with `VkPhysicalDeviceSamplerYcbcrConversionFeatures` and conditionally chained `VkPhysicalDevice16BitStorageFeatures` / `VkPhysicalDeviceVulkan12Features` to satisfy Vulkan 1.1–1.3 `pNext` validity rules.
- Stopped attaching the compositor window on resume when frame generation, sharpness, and HDR vibrance are all OFF.

### Improved
- `Copy Device Report` now includes `overlay=exclusion=... revealed=... reason=... submitted=... emptyFence=... droppedFence=...`.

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
