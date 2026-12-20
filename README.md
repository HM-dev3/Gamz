<p align="center">
  <img src="./logo.png" alt="GameZ" width="132" />
</p>

<h1 align="center">GameZ</h1>

<p align="center">
  <strong>Real Native Frame Generation &amp; Gaming Performance Suite for Android — Zero Root</strong>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Android-10%2B-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Android 10+" />
  <img src="https://img.shields.io/badge/ABI-arm64--v8a-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="arm64-v8a" />
  <img src="https://img.shields.io/badge/Core-Rust%20%2B%20Vulkan-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Rust + Vulkan" />
  <img src="https://img.shields.io/badge/Root-Not%20Required-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Zero Root" />
  <img src="https://img.shields.io/badge/Access-Free%20Open%20Beta-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Free Open Beta" />
  <img src="https://img.shields.io/badge/Channel-Beta%20Release-9E1B3B?style=for-the-badge&labelColor=0b0b0b" alt="Beta Release" />
  <img src="https://img.shields.io/badge/Processors-Snapdragon%20%C2%B7%20Dimensity%20%C2%B7%20Exynos-f5f5f7?style=for-the-badge&labelColor=0b0b0b" alt="Processors: Snapdragon · Dimensity · Exynos" />
</p>

<p align="center">
  <a href="https://github.com/HM-dev3/Gamz/releases">
    <img src="https://img.shields.io/badge/Download%20Latest%20Beta%20APK-v1.0.0--beta.21-9E1B3B?style=for-the-badge&labelColor=0b0b0b" alt="Download Latest Beta APK" />
  </a>
  <a href="https://github.com/HM-dev3/Gamz/issues/new/choose">
    <img src="https://img.shields.io/badge/Report%20a%20Bug-GitHub%20Issues-161616?style=for-the-badge&labelColor=0b0b0b" alt="Report a Bug" />
  </a>
</p>

<p align="center">
  <sub><b>v1.0.0-beta.21 update</b> — Android 10+ (<code>minSdk 29</code>) universal engine upgrade: native NDK <code>AImageReader</code> zero-copy capture with <code>VK_KHR_external_semaphore_fd</code> sync-fence import + <code>poll()</code> fallback, Android 10 activation path (Shizuku / 1-line PC ADB / optional Root), scene-cut &amp; debounced static-frame guard, fence-ready imminent-frame yield eliminating dropped intermediate frames, 20%–100% + AUTO Flow Scale (20%–35% Economy Mode for low-end 30 → 60), first-run 4-tier GPU probe, and Zero-FG Performance Mode (SHA-256: <code>801f41ce49c8260d6011fd7d7360911b025a9b2e43cbe66b44df5a503c9969a2</code>).</sub><br />
  <sub><b>FULLY SUPPORTED NOW</b> — Snapdragon Adreno 7xx / 8xx (7+ Gen 2, 7 / 7+ Gen 3, 8 Gen 1–3, 8s Gen 3 / 4, 8 Elite) · MediaTek Dimensity 8000 / 9000 (8100–9400) · Samsung Exynos Xclipse (1480, 1580, 2200, 2400+)<br />
  <b>VULKAN 1.1 FLOW BACKEND · 20%–35% ECONOMY MODE</b> — Adreno 710 / 619 / 610 · Mali-G57 / G68 / G77 / G78 / G610 / G615 · Snapdragon 680 / 695 / 720G / 778G / 865 / 870 / 888 · Dimensity 700 / 7050 / 7200 · Helio G85 / G99 · Google Tensor<br />
  <b>ULTRA-LOW-END FALLBACK</b> — Zero-FG Performance Mode unlocks Deep Booster, &lt;1 ms Sharpness + HDR Vibrance, Refresh Lock, Metrics HUD, Crosshair, Focus Shield &amp; Vault · <a href="COMPATIBILITY.md">Full compatibility sheet</a></sub>
</p>

<p align="center">
  <a href="https://buymeacoffee.com/Lite.Wallpaper">
    <img src=".github/support-banner.svg" alt="Buy me a coffee - support this project" width="900" />
  </a>
</p>

---

## What is GameZ?

**GameZ** is an independent, **closed-source, free open beta** Android gaming suite that generates real intermediate frames on the GPU, sharpens the picture, and gives you full live control over performance — with **zero root** and **zero game-file modification**. Everything runs as a clean external overlay powered by a native Rust + Vulkan engine and a UID 2000 companion daemon activated through Android's own Wireless Debugging.

- **Completely free open beta** — no activation keys, no license locks, no subscriptions.
- **Zero game patches** — GameZ never edits game files or triggers anti-cheat modification checks.
- **Private by design** — no accounts, no analytics, no telemetry upload.

---

## Real On-Device Screenshots

Captured on a POCO F5 (Snapdragon 7+ Gen 2 / Adreno 725, 2400 × 1080, 120 Hz) running the signed v1.0.0-beta.2 build.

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
- **Adjustable 20%–100% + AUTO Flow Scale**, first-run **4-tier native GPU probe** (Flagship / Upper-Mid / Mid-Low / Ultra-Low), FP16 pipelines with automatic per-GPU FP32 fallback (including runtime fallback on corrupt FP16 output), a built-in **Vulkan 1.1 optical-flow compute fallback** for Adreno 710 / 619 / 610 &amp; Mali GPUs, **Economy 20%–35% Mode** for smooth 30 → 60 on mid/low GPUs, **scene-cut &amp; debounced static-frame guards**, and hardware-keyed pipeline cache.
- **Zero game-file modification** — the generator reads the live captured picture and presents generated frames through its own Vulkan surface.
- **~3.6–3.9 ms GPU frame budget** (0% Sharpness, HDR off) or ~5.1 ms with Sharpness + HDR enabled on Adreno 725, running on a native NDK `AImageReader` + `VK_KHR_external_semaphore_fd` capture pipeline with **0 dropped intermediate frames** at both 30×3× (90 FPS) and 60×2× (120 FPS).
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

## Device & Processor Compatibility (v1)

**Minimum Requirements:** Android 10 or higher (API 29, 64-bit arm64-v8a) · Vulkan 1.1+ GPU (Vulkan 1.3 recommended for primary FP16 path; built-in Vulkan 1.1 flow fallback activates automatically) · Zero Root needed

| Tier | Devices | Notes |
| :--- | :--- | :--- |
| **Fully Supported & Recommended Now** | **Snapdragon (Adreno 7xx / 8xx):** e.g., Snapdragon 7+ Gen 2 / 7 Gen 3 / 7+ Gen 3, 8 Gen 1 / 2 / 3, 8s Gen 3 / 4, 8 Elite series<br>**MediaTek Dimensity (8000 & 9000 Series):** modern Mali / Immortalis GPUs (e.g., Dimensity 8100, 8200, 8300, 8400, 9000, 9200, 9300, 9400)<br>**Samsung Exynos (Xclipse GPU):** newer Exynos chips (e.g., Exynos 1480, 1580, 2200, 2400+) | Full FP16 pipeline, 2× / 3× / Custom, ~3.6–3.9 ms GPU budget |
| **Vulkan 1.1 Flow Backend · Economy 20%–35% Mode** | Adreno 710 / 619 / 610, Mali-G57 / G68 / G77 / G78 / G610 / G615, Snapdragon 680 / 695 / 720G / 778G / 865 / 870 / 888, Dimensity 700 / 7050 / 7200, Helio G85 / G99, and Google Tensor | Automatic built-in Vulkan 1.1 compute fallback; start at `2×` (`30 → 60`) with `AUTO` or `20%–35%` Flow Scale and `0%` Sharpness |
| **Zero-FG Performance Mode (Ultra-Low-End Fallback)** | GPUs unable to meet optical-flow budget or Vulkan capability check | Honest hardware notice + unlocks Deep Booster, &lt;1 ms Sharpness + HDR Vibrance, Refresh Lock, Metrics HUD, Crosshair, Focus Shield &amp; Private Vault |

If your phone is in the **Recommended** list, you're good to install right away. If you're on an older chip, sit tight — wider optimization is coming in upcoming updates!

See [COMPATIBILITY.md](COMPATIBILITY.md) for the full compatibility sheet.

---

## Zero-Root Setup & Permissions

1. **Install** the latest Beta APK from [GitHub Releases](https://github.com/HM-dev3/Gamz/releases).
   - **Upgrading from `beta.1`–`beta.5`?** Uninstall the old beta once before installing `v1.0.0-beta.6` because `beta.6` moves to a permanent private 4096-bit RSA release signing key. Future updates install directly over `beta.6`.
   - **Google Play Protect prompt?** Because GameZ is distributed directly outside the Play Store, Play Protect may still show a first-time scan dialog — tap **More details → Install anyway**.
2. **Activate the engine:**
   - **Android 11–17:** Enable *Wireless debugging* (`Settings → Developer options → Wireless debugging`). Use the built-in **Start Pairing Notification** flow with the 6-digit code from *Pair device with pairing code* (or Shizuku / PC ADB).
   - **Android 10 (API 29):** GameZ automatically detects Android 10 (which does not include Wireless Debugging) and displays the dedicated **Android 10 Activation Path**: one-tap **Shizuku** activation, a copyable 1-line **PC USB ADB / `adb tcpip 5555`** command, or optional **Root (`su`)** if detected.
3. **Activate the engine** inside GameZ — the app pairs over TLS and starts its UID 2000 companion daemon through Android's own ADB pairing. No root, no PC required after activation.
4. **Grant the three standard setup permissions** in GameZ's wizard: Notifications, Unrestricted Battery, and Display over other apps. **No Accessibility Service is required.**
5. **Pick a game, arm the engine, and play.** The Edge Beacon appears on the screen edge; tap it to open the Floating Command Dock.

### OEM Tips
- **Xiaomi / HyperOS**: enable *USB debugging (Security settings)* and *Install via USB* if pairing is blocked; allow GameZ autostart and disable battery saver for the app.
- **OnePlus / ColorOS (OxygenOS 15–16)**: if *Display over other apps* says **Not allowed**, tap **Grant** once first and then open **App Info → ⋮ → Allow restricted settings**, or tap **Auto-Unlock via Engine** directly inside Setup to grant automatically after pairing Wireless Debugging. Keep *Disable permission monitoring* off and allow background activity for GameZ.
- **Samsung One UI**: disable *Auto optimization → Remove unused apps permissions* for GameZ so permissions stay active.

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

## Community Q&A

Real questions from the GameZ community group — answered. Prefer a single page? Open [FAQ.md](FAQ.md).

### Part 1: Answers to Your Group Questions

<details>
<summary><b>1. How does GameZ increase FPS — does it force the phone to use more power?</b></summary>

GameZ is powered by **Z Frame Generator**, a native Rust + Vulkan engine running directly on your GPU. Instead of forcing the game itself to render harder, it analyzes real motion between frames and synthesizes smooth intermediate frames in real time — turning 30 FPS into 60–90 FPS, and 60 FPS straight into 120 FPS without touching your game files.

</details>

<details>
<summary><b>2. Is GameZ completely free, or do we have to pay?</b></summary>

It is **100% free for everyone**. The open beta APK is available right now on [GitHub Releases](https://github.com/HM-dev3/Gamz/releases), and the full stable version will stay completely free as well.

</details>

<details>
<summary><b>3. What are the device requirements — does it work on any phone?</b></summary>

GameZ is built for **Android 10+ (64-bit arm64-v8a)** phones with Vulkan 1.1+ support, and requires **zero root**. Older Android 10–12 phones use the dedicated NDK `AImageReader` capture path and Android 10 activation options, and ultra-low-end GPUs automatically unlock **Zero-FG Performance Mode** so you still get Deep Booster, &lt;1 ms Sharpness + HDR Vibrance, Refresh Lock, Crosshair, and Metrics HUD. See [COMPATIBILITY.md](COMPATIBILITY.md) for the full device list.

</details>

<details>
<summary><b>4. I have a Snapdragon phone with a 120Hz display — can I get at least 90 FPS on games locked at 60?</b></summary>

Even better — you can hit a full **120 FPS (60 → 120 at 2×)**, or set the **Custom Multiplier to 1.5×** for a super-efficient 90 FPS with extra GPU headroom.

</details>

<details>
<summary><b>5. Does it support Mali GPUs (MediaTek Dimensity / Exynos)?</b></summary>

Yes! GameZ is built with cross-vendor Vulkan fallbacks (automatic FP16/FP32 switching and driver-safe rendering) specifically to support modern Snapdragon (Adreno), MediaTek Dimensity (Mali / Immortalis), and newer Exynos (Xclipse) GPUs. Because Mali drivers vary across brands, this beta is helping us dial in Mali performance even tighter.

</details>

<details>
<summary><b>6. My phone has a 60Hz screen and a Dimensity 700 — will it help me get stable 60 FPS?</b></summary>

Yes! You can cap your game at a steady 30 FPS and use 2× frame generation (paired with a lighter 35% Flow Scale) to output a smooth 60 FPS on your 60Hz screen, while Deep Booster clears background load to prevent drops. Mid-range Dimensity optimization is one of our biggest focuses moving forward.

</details>

<details>
<summary><b>7. Does it improve FPS stability if I only want a stable 60 FPS?</b></summary>

Definitely. Deep Booster force-stops background apps and reclaims RAM so your phone stops stuttering mid-match, and multiplying a steady lower base FPS (like 30 → 60) keeps frame pacing flat instead of constantly jumping up and down.

</details>

<details>
<summary><b>8. How can it work in multiplayer games like PUBG / BGMI if it doesn't know whether an enemy moves left or right?</b></summary>

It never guesses the future. It looks at the last two real frames the game already rendered, calculates the exact path the enemy moved between them, and builds a crystal-clear intermediate frame right in the middle — giving you smoother camera panning and cleaner visual tracking of real movement.

</details>

<details>
<summary><b>9. What about input delay / latency?</b></summary>

Like PC frame generation, interpolating between two real frames introduces a small technical delay, which we minimize with a native Rust + Vulkan pipeline (only ~3.7–5 ms of GPU time per frame). At 60 → 120 FPS, it feels snappy and fluid — and if you ever want zero frame-gen delay in a hyper-competitive fight, you can toggle Z-FG off in one tap while keeping Deep Booster, Sharpness, and HDR Vibrance active.

</details>

<details>
<summary><b>10. Will it cause battery drain or overheating?</b></summary>

GameZ is lightweight and auto-pauses to **0% GPU usage** the instant you swipe home or pull down notifications. In many games, running 30/60 FPS + Z-FG actually keeps your phone cooler than brute-forcing unlocked max FPS, and lowering Flow Scale (35%–50%) keeps thermals and battery life tightly under control.

</details>

<details>
<summary><b>11. Can GameZ get you banned in BGMI, PUBG, or other competitive games?</b></summary>

GameZ is built to stay safe: it never modifies, patches, or injects code into game files or memory. It runs strictly externally as a system-level graphics overlay using standard Android APIs — just like built-in gaming modes from phone manufacturers.

</details>

<details>
<summary><b>12. What permissions does it need?</b></summary>

Only what is strictly required, and the app walks you through each one on first launch: **Wireless Debugging** (one-time setup for non-root engine activation, Deep Booster, and Refresh Rate Lock), **Display over other apps** (used solely for the external overlay and instant auto-pause — no Accessibility Service required), and **Notifications / Unrestricted Battery** so Android doesn't kill the engine mid-match.

</details>

<details>
<summary><b>13. What data does it collect — and is there any malware or hidden info-stealing code inside?</b></summary>

Zero malware, zero spyware, and zero personal data collection. GameZ runs 100% locally on your device — it does not read messages, passwords, or private files, and never sends your personal information to any server. GameZ has no accounts, no activation keys, and no license locks: every feature is unlocked for everyone in the beta. Read the full [Privacy Policy](PRIVACY.md).

</details>

<details>
<summary><b>14. How does GameZ benefit flagship phones?</b></summary>

Even top flagships get held back by game-side 60 FPS locks on 120Hz/144Hz screens. GameZ unlocks 60 → 120 FPS effortlessly, lets flagships push higher 65%–100% Flow Scale for razor-sharp motion, adds 120 Hz Spatial Sharpness + HDR Color Vibrance, locks refresh rates, and provides live 1% Low and frame-time graphs while running cooler.

</details>

<details>
<summary><b>15. Where is the download link?</b></summary>

The open beta is live now — download the latest signed APK directly from [GitHub Releases](https://github.com/HM-dev3/Gamz/releases). Install it, finish the in-app setup wizard, and you're ready to play.

</details>

### Part 2: 10 More Things You Should Know About GameZ

<details>
<summary><b>16. Do I need Root or a PC to use GameZ?</b></summary>

No root and no PC required! Everything activates directly on your phone using Android's built-in Wireless Debugging with a built-in step-by-step visual guide inside the app.

</details>

<details>
<summary><b>17. Do I have to set up Wireless Debugging every single time I play?</b></summary>

No. Once you pair and activate the engine, it stays active automatically in the background unless you manually turn off Wireless Debugging or reboot your phone — and reconnecting takes just one tap.

</details>

<details>
<summary><b>18. Does GameZ work on ALL games, or only PUBG / BGMI?</b></summary>

It works with virtually any Android game or app — you can even add any title manually using the **+ Add** library picker and save a dedicated Auto-Profile per game.

</details>

<details>
<summary><b>19. Will the overlay get stuck or block my screen when I reply to messages or go Home?</b></summary>

Never. The moment you pull down your notification shade, swipe to Recents, or go Home, GameZ instantly auto-pauses and clears the overlay, then seamlessly resumes the second you return to your game.

</details>

<details>
<summary><b>20. What other features are included besides Frame Generation?</b></summary>

GameZ is a complete gaming suite: **Deep Booster** (force-stops selected background apps + clears cache/RAM), **120 Hz Spatial Sharpness**, **HDR Color Vibrance**, a freely draggable **Metrics HUD** (FPS, AVG, 1% Low, Frame-Time Graph, CPU, RAM, GPU, Temp, Power), **Zero-Lag Tactical Crosshair**, **Focus Shield** (Gaming DND + Auto-Brightness Lock), **Refresh Rate Lock**, and a **Private Game Vault**.

</details>

<details>
<summary><b>21. Can I use Sharpness, HDR Color Vibrance, and Booster even with Frame Generation turned OFF?</b></summary>

Yes! Every feature works independently, so you can enjoy vibrant HDR-style colors, crisp sharpness, boosted RAM, and live metrics even on games where you prefer native FPS.

</details>

<details>
<summary><b>22. Can I change settings in the middle of a match without leaving the game?</b></summary>

Yes — just tap or swipe the sleek edge handle on the side of your screen to open the **In-Game Command Dock**. You can drag it vertically so it never blocks your fire or peek buttons, and tune Z-FG, Sharpness, HDR, Metrics, Crosshair, or Quick Boost live over your match.

</details>

<details>
<summary><b>23. What is "Flow Scale" and which setting should I pick?</b></summary>

Flow Scale controls the resolution of the motion-tracking engine: **20%–35% Economy Mode** targets smooth 30 → 60 on mid/low GPUs, **50%** balances speed and clarity, and **65%–100%** delivers maximum detail on upper-mid and flagship GPUs. **AUTO** (default) automatically adapts using live GPU timings with hysteresis protection.

</details>

<details>
<summary><b>24. If I hide a game in the Private GameZ Vault, will I lose my game data or login?</b></summary>

Not at all! Hiding a game only removes its icon from your home screen and app drawer — all your data, updates, and logins stay 100% untouched. It launches directly from GameZ and includes a one-tap **Restore All** button anytime.

</details>

<details>
<summary><b>25. Will GameZ keep getting updates and new features after launch?</b></summary>

100% yes. This launch is just v1 — we're actively listening to every comment and beta report to add more chipset optimizations, requested features, and performance upgrades continuously.

</details>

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

## Releases &amp; Distribution

GameZ is distributed as a **closed-source, free open beta**. Official signed APKs and SHA-256 checksums are published exclusively on [GitHub Releases](https://github.com/HM-dev3/Gamz/releases). No accounts, activation keys, or subscriptions are required.

<sub>© 2026 Hasib (HM-dev3). All rights reserved. See [PRIVACY.md](PRIVACY.md) and [THIRD_PARTY_NOTICES.md](THIRD_PARTY_NOTICES.md).</sub>
