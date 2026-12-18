<p align="center">
  <img src="./logo.png" alt="GameZ" width="132" />
</p>

<h1 align="center">GameZ</h1>

<p align="center">
  <strong>Real Native Frame Generation &amp; Gaming Performance Suite for Android — Zero Root</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-13%2B-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Android 13+" />
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="arm64-v8a" />
  <img src="https://img.shields.io/badge/Core-Rust%20%2B%20Vulkan-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Rust + Vulkan" />
  <img src="https://img.shields.io/badge/Root-Not%20Required-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Zero Root" />
  <img src="https://img.shields.io/badge/License-Closed%20Source%20%C2%B7%20Free-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Closed Source · Free" />
  <img src="https://img.shields.io/badge/Channel-Beta%20Release-9E1B3B?style=for-the-badge&labelColor=0b0b0b" alt="Beta Release" />
</p>

<p align="center">
  <a href="https://github.com/HM-dev3/Gamz/releases">
    <img src="https://img.shields.io/badge/Download%20Latest%20Beta%20APK-v1.0.0--beta.1-9E1B3B?style=for-the-badge&labelColor=0b0b0b" alt="Download Latest Beta APK" />
  </a>
  <a href="https://github.com/HM-dev3/Gamz/issues/new/choose">
    <img src="https://img.shields.io/badge/Report%20a%20Bug-GitHub%20Issues-161616?style=for-the-badge&labelColor=0b0b0b" alt="Report a Bug" />
  </a>
</p>

<p align="center">
  <a href="https://buymeacoffee.com/Lite.Wallpaper">
    <img src=".github/support-banner.svg" alt="Buy me a coffee - support this project" width="900" />
  </a>
</p>

---

## What is GameZ?

**GameZ** is an independent, closed-source Android gaming suite that generates real intermediate frames on the GPU, sharpens the picture, and gives you full live control over performance — with **zero root** and **zero game-file modification**. Everything runs as a clean external overlay powered by a native Rust + Vulkan engine and a UID 2000 companion daemon activated through Android's own Wireless Debugging.

- **Completely free open beta** — no activation keys, no license locks, no subscriptions.
- **Zero game patches** — GameZ never edits game files or triggers anti-cheat modification checks.
- **Private by design** — no accounts, no analytics, no telemetry upload.

---

## Real On-Device Screenshots

Captured on a POCO F5 (Snapdragon 7+ Gen 2 / Adreno 725, 2400 × 1080, 120 Hz) running the signed v1.0.0-beta.1 build.

<table>
  <tr>
    <td align="center" width="33%">
      <img src="assets/media/01-engine.png" alt="GameZ Engine screen" width="250" /><br />
      <sub><b>Engine</b> — UID 2000 Active, Z Frame Generator ready, 3× selected</sub>
    </td>
    <td align="center" width="33%">
      <img src="assets/media/02-booster.png" alt="GameZ Deep Booster" width="250" /><br />
      <sub><b>Deep Booster</b> — stopped 9 apps, +1.23 GB RAM reclaimed</sub>
    </td>
    <td align="center" width="33%">
      <img src="assets/media/03-metrics-games.png" alt="GameZ Metrics HUD studio" width="250" /><br />
      <sub><b>Metrics Studio</b> — live HUD preview with frame-time sparkline</sub>
    </td>
  </tr>
</table>

<p align="center">
  <img src="assets/media/04-ingame-overlay.png" alt="In-game Floating Command Dock over PUBG MOBILE" width="920" /><br />
  <sub><b>Floating Command Dock</b> over live PUBG MOBILE — 31 → 97 FPS at 3×, Z-FG / Metrics / Boost / Aim tabs</sub>
</p>

<p align="center">
  <img src="assets/media/05-hud-crosshair.png" alt="Live Metrics HUD, sparkline and Tactical Crosshair over PUBG MOBILE" width="920" /><br />
  <sub><b>Live Metrics HUD + Frame-Time Sparkline + Tactical Crosshair + Edge Beacon</b> running at 90+ FPS over PUBG MOBILE</sub>
</p>

<p align="center">
  <img src="assets/media/06-settings-community.png" alt="GameZ Settings, links and update card" width="330" /><br />
  <sub><b>Settings</b> — GitHub, bug reports with Copy Device Report, author links, Buy Me a Coffee and Check for Updates</sub>
</p>

---

## Real Gameplay & UI Clips

<table>
  <tr>
    <td align="center" width="50%">
      <img src="assets/media/demo-overlay.gif" alt="Live in-game Command Dock demo" width="520" /><br />
      <sub><b>Live overlay demo</b> — opening the dock, scrubbing Sharpness, toggling HDR Vibrance live over PUBG MOBILE</sub>
    </td>
    <td align="center" width="50%">
      <img src="assets/media/demo-booster.gif" alt="Deep Booster demo" width="300" /><br />
      <sub><b>Deep Booster demo</b> — real background app force-stop and RAM reclamation</sub>
    </td>
  </tr>
</table>

---

## How to Use — Video Walkthrough

<p align="center">
  <a href="assets/media/gamez-how-to-use.mp4">
    <img src="assets/media/gamez-how-to-use-poster.png" alt="Watch the GameZ How-To video walkthrough" width="300" />
  </a>
  <br />
  <sub><b>Watch the 59-second video walkthrough</b> — 1080 × 1920 · 60 fps · MP4<br />Open GameZ &amp; finish setup → activate the engine → tune 3.0× → arm and play → auto-pause / auto-resume.</sub>
</p>

---

## Core Capabilities

### Z Frame Generator — Native Rust + Vulkan
- **2×, 3×, and Custom 1.0×–3.0× multipliers** with real GPU optical-flow interpolation: 30 → 90 and 60 → 120 FPS paths.
- **Adjustable 35%–100% Flow Scale**, FP16 pipelines with automatic per-GPU FP32 fallback and hardware-keyed pipeline cache.
- **Zero game-file modification** — the generator reads the live captured picture and presents generated frames through its own Vulkan surface.
- **~3.7–5.3 ms GPU frame budget** for the full flow + generate + sharpen pipeline on Adreno 725.
- **Automatic zero-window pause / resume** — 0% GPU on Home, app switches, and the Notification Shade; instant resume on return to the game.

### Live Visual Processing
- **Spatial Sharpness and HDR Color Vibrance** fused into a single Vulkan pass at up to 120 Hz, tunable live from the in-game dock.

### In-Game Command Dock & Edge Beacon
- **Movable edge trigger** with a matte Obsidian + Burgundy Floating Command Dock and **4 live tabs**: Z-FG, Metrics, Boost, Aim.
- **Draggable Metrics HUD** with FPS, AVG, 1% LOW, live Frame-Time Sparkline, CPU, RAM, GPU, TEMP, and POWER readouts.
- **Tactical Crosshair** with selectable shape, color, size, gap, thickness, opacity, outline, and offset — excluded from screen capture and frame generation.

### Deep Booster, Profiles & Focus Shield
- **UID 2000 Deep Booster** — real background app force-stop, RAM reclamation, and cache trimming with verified results.
- **Per-game auto profiles** — per-title multiplier, flow scale, sharpness, HDR, refresh lock, crosshair, and booster behavior.
- **Focus Shield** — Gaming DND, auto-brightness lock, and mistouch guard.
- **Refresh-Rate Lock (Auto / 60 / 90 / 120 Hz)** with crash-safe restoration.
- **Private Game Vault** — GameZ-only launcher hiding with 1-tap Restore All.
- **Post-match session reports** — average FPS, 1% low, peak temperature, average power, and duration.

---

## Device & Processor Compatibility

| Tier | Hardware | Notes |
| :--- | :--- | :--- |
| **Recommended** | Snapdragon Adreno 7xx / 8xx (e.g. Adreno 725) · MediaTek Dimensity 8000 / 9000 (Valhall / Immortalis) · Exynos Xclipse | Full FP16 pipeline, 2× / 3× / Custom, ~4–5.5 ms GPU budget |
| **Experimental** | Older flagship GPUs without FP16 acceleration | Use **35% Flow Scale**; FP32 fallback path |
| **Not supported yet** | Android 12 or lower · 32-bit ABIs · legacy Mali / Helio | Requires Android 13+ and arm64-v8a |

GameZ requires **Android 13+ (API 33)**, **arm64-v8a**, and a Vulkan-capable GPU.

---

## Zero-Root Setup & Permissions

1. **Install** the latest Beta APK from [GitHub Releases](https://github.com/HM-dev3/Gamz/releases).
2. **Enable Wireless Debugging** on your phone: `Settings → Developer options → Wireless debugging`. Keep the phone on the same Wi-Fi as your PC (or use the built-in **Start Pairing Notification** flow with the 6-digit code from *Pair device with pairing code*).
3. **Activate the engine** inside GameZ — the app pairs over TLS and starts its UID 2000 companion daemon through Android's own ADB pairing. No root, no PC required after activation.
4. **Grant the four setup permissions** in GameZ's wizard: Notifications, Unrestricted Battery, GameZ Overlay Accessibility, and Display over other apps.
5. **Pick a game, arm the engine, and play.** The Edge Beacon appears on the screen edge; tap it to open the Floating Command Dock.

### OEM Tips
- **Xiaomi / HyperOS**: enable *USB debugging (Security settings)* and *Install via USB* if pairing is blocked; allow GameZ autostart and disable battery saver for the app.
- **OnePlus / ColorOS**: keep *Disable permission monitoring* off; allow background activity for GameZ.
- **Samsung One UI**: disable *Auto optimization → Remove unused apps permissions* for GameZ if the accessibility service is turned off.

### Privacy & Safety
- **Zero malware**, zero ads, zero analytics, and zero personal data collection.
- **External overlay only** — GameZ never touches or patches game files.
- Screen frames are processed in real time on the GPU and are never recorded or uploaded.
- Read the full [Privacy Policy](PRIVACY.md).

---

## How to Report Beta Issues

1. Open **GameZ → Settings** and tap **Copy Device Report** (copies GPU, driver, Vulkan, engine, and telemetry details).
2. Tap **Report Issue** to open the GitHub bug form.
3. Paste the device report into the **GameZ Device Report** field, describe the game and steps, and submit.

You can also start from [GitHub Issues](https://github.com/HM-dev3/Gamz/issues/new/choose).

---

## Support the Project

GameZ is built independently and completely free. If you enjoy it, support future updates with a coffee.

<p align="center">
  <a href="https://buymeacoffee.com/Lite.Wallpaper">
    <img src=".github/support-banner.svg" alt="Buy me a coffee - support this project" width="900" />
  </a>
</p>

---

## Author & Links

Created by **Hasib (`@HM-dev3`)**.

<p align="center">
  <a href="https://hasibm.com">Website (hasibm.com)</a> ·
  <a href="https://github.com/HM-dev3">GitHub (@HM-dev3)</a> ·
  <a href="https://www.instagram.com/hasib_on_/">Instagram (@hasib_on_)</a> ·
  <a href="https://www.tiktok.com/@hasib_on">TikTok (@hasib_on)</a> ·
  <a href="https://x.com/hasib_on">X (@hasib_on)</a> ·
  <a href="https://www.facebook.com/share/19vHjuY2Ys/">Facebook</a>
</p>

---

## License

GameZ is **proprietary freeware** — closed source, all rights reserved. You may download the official unmodified Beta APK and use it free of charge for personal, non-commercial purposes. Redistribution, modification, or re-uploading modified APKs without permission is prohibited. See [LICENSE](LICENSE) for the full terms.

<sub>© 2026 Hasib (HM-dev3). GameZ and the GameZ logo are proprietary assets.</sub>
