# GameZ — Official Community Q&A

Real questions from the GameZ community group — answered.

---

## Part 1: Answers to Your Group Questions

### 1. How does GameZ increase FPS — does it force the phone to use more power?

GameZ is powered by **Z Frame Generator**, a native Rust + Vulkan engine running directly on your GPU. Instead of forcing the game itself to render harder, it analyzes real motion between frames and synthesizes smooth intermediate frames in real time — turning 30 FPS into 60–90 FPS, and 60 FPS straight into 120 FPS without touching your game files.

### 2. Is GameZ completely free, or do we have to pay?

It is **100% free for everyone**. The open beta APK is available right now on [GitHub Releases](https://github.com/HM-dev3/Gamz/releases), and the full stable version will stay completely free as well.

### 3. What are the device requirements — does it work on any phone?

GameZ is built for **Android 13+ (64-bit)** phones with Vulkan support, and requires **zero root**. Older Android versions and legacy chips aren't the main focus in v1, though we're continuously expanding compatibility in future updates based on beta testing. See [COMPATIBILITY.md](COMPATIBILITY.md) for the full device list.

### 4. I have a Snapdragon phone with a 120Hz display — can I get at least 90 FPS on games locked at 60?

Even better — you can hit a full **120 FPS (60 → 120 at 2×)**, or set the **Custom Multiplier to 1.5×** for a super-efficient 90 FPS with extra GPU headroom.

### 5. Does it support Mali GPUs (MediaTek Dimensity / Exynos)?

Yes! GameZ is built with cross-vendor Vulkan fallbacks (automatic FP16/FP32 switching and driver-safe rendering) specifically to support modern Snapdragon (Adreno), MediaTek Dimensity (Mali / Immortalis), and newer Exynos (Xclipse) GPUs. Because Mali drivers vary across brands, this beta is helping us dial in Mali performance even tighter.

### 6. My phone has a 60Hz screen and a Dimensity 700 — will it help me get stable 60 FPS?

Yes! You can cap your game at a steady 30 FPS and use 2× frame generation (paired with a lighter 35% Flow Scale) to output a smooth 60 FPS on your 60Hz screen, while Deep Booster clears background load to prevent drops. Mid-range Dimensity optimization is one of our biggest focuses moving forward.

### 7. Does it improve FPS stability if I only want a stable 60 FPS?

Definitely. Deep Booster force-stops background apps and reclaims RAM so your phone stops stuttering mid-match, and multiplying a steady lower base FPS (like 30 → 60) keeps frame pacing flat instead of constantly jumping up and down.

### 8. How can it work in multiplayer games like PUBG / BGMI if it doesn't know whether an enemy moves left or right?

It never guesses the future. It looks at the last two real frames the game already rendered, calculates the exact path the enemy moved between them, and builds a crystal-clear intermediate frame right in the middle — giving you smoother camera panning and cleaner visual tracking of real movement.

### 9. What about input delay / latency?

Like PC frame generation, interpolating between two real frames introduces a small technical delay, which we minimize with a native Rust + Vulkan pipeline (only ~3.7–5 ms of GPU time per frame). At 60 → 120 FPS, it feels snappy and fluid — and if you ever want zero frame-gen delay in a hyper-competitive fight, you can toggle Z-FG off in one tap while keeping Deep Booster, Sharpness, and HDR Vibrance active.

### 10. Will it cause battery drain or overheating?

GameZ is lightweight and auto-pauses to **0% GPU usage** the instant you swipe home or pull down notifications. In many games, running 30/60 FPS + Z-FG actually keeps your phone cooler than brute-forcing unlocked max FPS, and lowering Flow Scale (35%–50%) keeps thermals and battery life tightly under control.

### 11. Can GameZ get you banned in BGMI, PUBG, or other competitive games?

GameZ is built to stay safe: it never modifies, patches, or injects code into game files or memory. It runs strictly externally as a system-level graphics overlay using standard Android APIs — just like built-in gaming modes from phone manufacturers.

### 12. What permissions does it need?

Only what is strictly required, and the app walks you through each one on first launch: **Wireless Debugging** (one-time setup for non-root engine activation, Deep Booster, and Refresh Rate Lock), **Accessibility Service** (used solely for zero-lag overlays and instant auto-pause — reads zero personal content), and **Notifications / Unrestricted Battery** so Android doesn't kill the engine mid-match.

### 13. What data does it collect — and is there any malware or hidden info-stealing code inside?

Zero malware, zero spyware, and zero personal data collection. GameZ runs 100% locally on your device — it does not read messages, passwords, or private files, and never sends your personal information to any server. GameZ has no accounts, no activation keys, and no license locks: every feature is unlocked for everyone in the beta. Read the full [Privacy Policy](PRIVACY.md).

### 14. How does GameZ benefit flagship phones?

Even top flagships get held back by game-side 60 FPS locks on 120Hz/144Hz screens. GameZ unlocks 60 → 120 FPS effortlessly, lets flagships push higher 65%–100% Flow Scale for razor-sharp motion, adds 120 Hz Spatial Sharpness + HDR Color Vibrance, locks refresh rates, and provides live 1% Low and frame-time graphs while running cooler.

### 15. Where is the download link?

The open beta is live now — download the latest signed APK directly from [GitHub Releases](https://github.com/HM-dev3/Gamz/releases). Install it, finish the in-app setup wizard, and you're ready to play.

---

## Part 2: 10 More Things You Should Know About GameZ

### 16. Do I need Root or a PC to use GameZ?

No root and no PC required! Everything activates directly on your phone using Android's built-in Wireless Debugging with a built-in step-by-step visual guide inside the app.

### 17. Do I have to set up Wireless Debugging every single time I play?

No. Once you pair and activate the engine, it stays active automatically in the background unless you manually turn off Wireless Debugging or reboot your phone — and reconnecting takes just one tap.

### 18. Does GameZ work on ALL games, or only PUBG / BGMI?

It works with virtually any Android game or app — you can even add any title manually using the **+ Add** library picker and save a dedicated Auto-Profile per game.

### 19. Will the overlay get stuck or block my screen when I reply to messages or go Home?

Never. The moment you pull down your notification shade, swipe to Recents, or go Home, GameZ instantly auto-pauses and clears the overlay, then seamlessly resumes the second you return to your game.

### 20. What other features are included besides Frame Generation?

GameZ is a complete gaming suite: **Deep Booster** (force-stops selected background apps + clears cache/RAM), **120 Hz Spatial Sharpness**, **HDR Color Vibrance**, a freely draggable **Metrics HUD** (FPS, AVG, 1% Low, Frame-Time Graph, CPU, RAM, GPU, Temp, Power), **Zero-Lag Tactical Crosshair**, **Focus Shield** (Gaming DND + Auto-Brightness Lock), **Refresh Rate Lock**, and a **Private Game Vault**.

### 21. Can I use Sharpness, HDR Color Vibrance, and Booster even with Frame Generation turned OFF?

Yes! Every feature works independently, so you can enjoy vibrant HDR-style colors, crisp sharpness, boosted RAM, and live metrics even on games where you prefer native FPS.

### 22. Can I change settings in the middle of a match without leaving the game?

Yes — just tap or swipe the sleek edge handle on the side of your screen to open the **In-Game Command Dock**. You can drag it vertically so it never blocks your fire or peek buttons, and tune Z-FG, Sharpness, HDR, Metrics, Crosshair, or Quick Boost live over your match.

### 23. What is "Flow Scale" and which setting should I pick?

Flow Scale controls the resolution of the motion-tracking engine: **35%–50%** gives the fastest performance and coolest temperatures on mid-range chips, while **65%–100%** gives maximum visual clarity on upper-mid and flagship GPUs. GameZ automatically picks the best default for your processor.

### 24. If I hide a game in the Private GameZ Vault, will I lose my game data or login?

Not at all! Hiding a game only removes its icon from your home screen and app drawer — all your data, updates, and logins stay 100% untouched. It launches directly from GameZ and includes a one-tap **Restore All** button anytime.

### 25. Will GameZ keep getting updates and new features after launch?

100% yes. This launch is just v1 — we're actively listening to every comment and beta report to add more chipset optimizations, requested features, and performance upgrades continuously.
