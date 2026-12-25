# GameZ — Official Community Q&A

Real questions from the GameZ community group — answered.

---

## Part 1: Answers to Your Group Questions

### 1. How does GameZ increase FPS — does it force the phone to use more power?

GameZ is powered by **Z Frame Generator**, a lightweight native engine running directly on your GPU. Instead of forcing the game itself to render harder, it analyzes real motion between frames and creates smooth intermediate frames in real time — turning 30 FPS into 60–90 FPS, and 60 FPS up to 120/144/165 FPS without touching your game files.

### 2. Is GameZ completely free, or do we have to pay?

It is **100% free for everyone**. The open beta APK is available right now on [GitHub Releases](https://github.com/HM-dev3/Gamz/releases), and the full stable version will stay completely free as well.

### 3. What are the device requirements — does it work on any phone?

GameZ is built for **Android 9+ (64-bit, API 28–37)** phones with **zero root**. Mid-range and older devices automatically use **Economy Mode**, and ultra-low-end devices unlock **Lightweight Performance Mode** so you still get Deep Booster, Sharpness + HDR Vibrance, Refresh-Rate Lock, Crosshair, and Metrics HUD without extra lag. See [COMPATIBILITY.md](COMPATIBILITY.md) for the full device list.

### 4. I have a Snapdragon phone with a 120Hz display — can I get at least 90 FPS on games locked at 60?

Even better — you can hit a full **120 FPS (60 → 120 at 2×)**, or set the **Custom Multiplier to 1.5×** for a super-efficient 90 FPS with extra headroom.

### 5. Does it support Mali GPUs (MediaTek Dimensity / Exynos)?

Yes! GameZ includes built-in cross-vendor compatibility modes specifically designed for Snapdragon (Adreno), MediaTek Dimensity (Mali / Immortalis), and newer Exynos (Xclipse) GPUs. Because drivers vary across brands, ongoing beta releases continue improving smoothness and efficiency across every chipset family.

### 6. My phone has a 60Hz screen and a Dimensity 700 — will it help me get stable 60 FPS?

Yes! You can cap your game at a steady 30 FPS and use 2× frame generation (paired with Economy Mode `20%–35%` Flow Scale) to output a smooth 60 FPS on your 60Hz screen, while Deep Booster clears background load to prevent drops.

### 7. Does it improve FPS stability if I only want a stable 60 FPS?

Definitely. Deep Booster force-stops background apps and reclaims RAM so your phone stops stuttering mid-match, and multiplying a steady lower base FPS (like 30 → 60) keeps frame pacing flat instead of constantly jumping up and down.

### 8. How can it work in multiplayer games like PUBG / BGMI if it doesn't know whether an enemy moves left or right?

It never guesses the future. It looks at the last two real frames the game already rendered, understands the motion between them, and creates a smooth intermediate frame right in the middle — giving you cleaner camera panning and smoother visual tracking of real movement.

### 9. What about input delay / latency?

Like PC frame generation, interpolating between two real frames introduces a small technical delay, which GameZ keeps low with a fast native GPU pipeline. At 60 → 120 FPS and high-refresh 144/165 Hz modes, it feels responsive and fluid — and if you ever want zero frame-gen delay in a hyper-competitive fight, you can toggle Z-FG off in one tap while keeping Deep Booster, Sharpness, and HDR Vibrance active.

### 10. Will it cause battery drain or overheating?

Generating higher FPS (`2×` / `3×`) makes your GPU and display do more work, so it naturally uses **more battery and produces more heat** than running at a lower frame rate. Starting in `v1.0.0-beta.27`, GameZ eliminates background and screen-off polling, sleeps static screens faster, auto-pauses to **0% GPU usage** when you leave a game or open notifications, and proactively eases `AUTO` Flow Scale down when your phone warms up. For long `2×` / `3×` sessions, **use a phone cooler** to prevent thermal throttling, protect battery health, and hold peak FPS steady.

### 10b. Should I turn off Game Turbo or other floating overlays?

Yes! Disable your phone's built-in gaming overlay — **Game Turbo** (POCO / Xiaomi / Redmi), **Game Booster** (Samsung), **Games Toolkit** (OnePlus / realme / OPPO), **Ultra Game Mode** (vivo / iQOO), **Game Genie** (ASUS) — plus built-in FPS counters, chat bubbles, and any other floating overlays before launching a game with GameZ. Competing overlays interfere while GameZ generates frames and can cause stutter, flicker, or FPS drops below native.

### 11. Can GameZ get you banned in BGMI, PUBG, or other competitive games?

GameZ is built to stay safe: it never modifies, patches, or injects code into game files or memory. It runs strictly externally as a system-level overlay using standard Android capabilities — just like built-in gaming modes from phone manufacturers.

### 12. What permissions does it need?

Only what is strictly required, and the app walks you through each one on first launch: **Wireless Debugging** (or Shizuku / PC ADB on Android 9 & 10 — one-time setup for non-root engine activation, Deep Booster, and Refresh-Rate Lock), **Display over other apps** (used solely for the external overlay and instant auto-pause — **no Accessibility Service required**), and **Notifications / Unrestricted Battery** so Android doesn't stop the engine mid-match.

### 13. What data does it collect — and is there any malware or hidden info-stealing code inside?

Zero malware, zero spyware, and zero personal data collection. GameZ runs 100% locally on your device — it does not read messages, passwords, or private files, and never sends your personal information to any server. It checks GitHub once every 24 hours (and on reboot) solely to verify official app integrity and check for required updates. No accounts, no paid subscriptions, and no activation keys. Read the full [Privacy Policy](PRIVACY.md).

### 14. How does GameZ benefit flagship phones?

Even top flagships get held back by game-side 60 FPS locks on 120Hz / 144Hz / 165Hz screens. GameZ unlocks 60 → 120 FPS and smooth **3×** high-refresh modes effortlessly, lets flagships push higher `65%–100%` Flow Scale for crisp motion, adds high-refresh Spatial Sharpness + HDR Color Vibrance, locks refresh rates, and provides live 1% Low and frame-time graphs while running cooler.

### 15. Where is the download link?

The open beta is live now — download the latest signed APK directly from [GitHub Releases](https://github.com/HM-dev3/Gamz/releases). Install it, finish the in-app setup wizard, and you're ready to play.

---

## Part 2: 10 More Things You Should Know About GameZ

### 16. Do I need Root or a PC to use GameZ?

No root and no PC required on Android 11+! Everything activates directly on your phone using Android's built-in Wireless Debugging with a step-by-step guide inside the app. On Android 9 & 10, you can use Shizuku, a quick one-line PC USB ADB command, or optional Root.

### 17. Do I have to set up Wireless Debugging every single time I play?

No. Once you pair and activate the engine, it stays active automatically in the background unless you manually turn off Wireless Debugging or reboot your phone — and reconnecting takes just one tap. GameZ still needs internet access for its required daily (every 24 hours) and post-reboot online check-in.

### 18. Does GameZ work on ALL games, or only PUBG / BGMI?

It works with virtually any Android game or app — you can even add any title manually using the **+ Add** library picker and save a dedicated Auto-Profile per game.

### 19. Will the overlay get stuck or block my screen when I reply to messages or go Home?

Never. The moment you pull down your notification shade, swipe to Recents, or go Home, GameZ instantly auto-pauses and clears the overlay, then seamlessly resumes the second you return to your game.

### 20. What other features are included besides Frame Generation?

GameZ is a complete gaming suite: **Deep Booster** (force-stops selected background apps + clears cache/RAM), **Spatial Sharpness**, **HDR Color Vibrance**, a freely draggable **Metrics HUD** (FPS, AVG, 1% Low, Frame-Time Graph, CPU, RAM, GPU, Temp, Power), **Zero-Lag Tactical Crosshair**, **Focus Shield** (Gaming DND + Auto-Brightness Lock), **Refresh-Rate Lock**, and a **Private Game Vault**.

### 21. Can I use Sharpness, HDR Color Vibrance, and Booster even with Frame Generation turned OFF?

Yes! Every feature works independently, so you can enjoy vibrant HDR-style colors, crisp sharpness, boosted RAM, and live metrics even on games where you prefer native FPS.

### 22. Can I change settings in the middle of a match without leaving the game?

Yes — just tap or swipe the sleek edge handle on the side of your screen to open the **In-Game Command Dock**. You can drag it vertically so it never blocks your fire or peek buttons, and tune Z-FG, Sharpness, HDR, Metrics, Crosshair, or Quick Boost live over your match.

### 23. What is "Flow Scale" and which setting should I pick?

Flow Scale controls motion-tracking detail: **20%–35% Economy Mode** targets smooth 30 → 60 on mid/low GPUs, **50%** balances speed and clarity, and **65%–100%** delivers maximum detail on upper-mid and flagship GPUs. **AUTO** (default) automatically adapts to keep gameplay smooth and cool.

### 24. If I hide a game in the Private GameZ Vault, will I lose my game data or login?

Not at all! Hiding a game only removes its icon from your home screen and app drawer — all your data, updates, and logins stay 100% untouched. It launches directly from GameZ and includes a one-tap **Restore All** button anytime.

### 25. Will GameZ keep getting updates and new features after launch?

100% yes. This launch is just v1 — we're actively listening to every comment and beta report to add more chipset optimizations, requested features, and performance upgrades continuously.
