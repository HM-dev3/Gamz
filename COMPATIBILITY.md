# GameZ — Device & Processor Compatibility (v1)

## Minimum Requirements

- **Android 10 or higher (64-bit arm64-v8a)** · **Modern GPU with graphics acceleration** · **Zero Root needed**
- **Android 11–17 activation:** Built-in Wireless Debugging, Shizuku, or PC ADB.
- **Android 10 activation:** One-tap Shizuku detection, copyable 1-line PC USB ADB command, or optional Root if present.

## Automatic Hardware Optimization & 3-Tier Verdict

On first launch, GameZ checks your device's real-world graphics performance (`PROBE_SCHEMA_VERSION = 14`) and displays an upfront **3-tier Compatibility Verdict**:

- **Guaranteed · Verified Working** — Proven hardware path with full frame-generation support.
- **May Not Work · Beta** — Experimental / variable driver path (e.g., PowerVR or emerging GPUs); start in Economy Mode (`2×`, `20%–35%` Flow Scale) or wait for future optimization updates.
- **Not Working · Unsupported** — Hardware compute cannot finish frames inside the real-time budget (or 32-bit / Android 9-); unlocks **Lightweight Performance Mode** instead.

Behind the scenes, GameZ automatically picks the fastest safe engine tier:

1. **Flagship** — Full performance mode with `2×`, `3×`, and Custom multipliers, plus `50%–100%` Flow Scale headroom.
2. **Upper-Mid** — Balanced mode with automatic `AUTO` Flow Scale tuning (and `35%` cap on Vulkan 1.1 compatibility paths plus `1.5K` `3.1M` px fallback on **POCO X6 Pro** / **Redmi Turbo 3**).
3. **Economy Mode (`20%–35%` Flow Scale)** — Lightweight Vulkan 1.1 frame generation tuned for mid-range and budget GPUs targeting smooth `30 → 60` (`2×`) gameplay — now directly probed on **iQOO Neo 7 (Mali-G610 MC6)**, **Vivo Y28s**, **Redmi 13C**, **Tecno Spark 20 Pro+**, **Galaxy M33**, **Galaxy A03**, **OPPO A5x**, **OnePlus Nord**, **Realme 9 SE**, **Nothing Phone 1**, and **Xiaomi Pad 7**.
4. **Lightweight Performance Mode** — Clean fallback for ultra-low-end GPUs (such as PowerVR GE8320) with an honest notice and zero added lag; unlocks **Deep Booster, Spatial Sharpness + HDR Vibrance, Refresh-Rate Lock, Metrics HUD, Tactical Crosshair, Focus Shield, and Private Game Vault**.

## Fully Supported & Recommended Now

### Snapdragon (Adreno 7xx / 8xx)
- e.g., Snapdragon 7+ Gen 2 / 7 Gen 3 / 7+ Gen 3, 8 Gen 1 / 2 / 3, 8s Gen 3 / 4, 8 Elite series

### MediaTek Dimensity (8000 & 9000 Series)
- Modern Mali / Immortalis GPUs (e.g., Dimensity 8100, 8200, 8300, 8400, 9000, 9200, 9300, 9400)

### Samsung Exynos (Xclipse GPU)
- Newer Exynos chips (e.g., Exynos 1480, 1580, 2200, 2400+)

## Mid-Range & Economy Mode

- Supported mid-range and budget GPUs — including **Adreno 710, Adreno 702, Adreno 619, Adreno 610, Mali-G57 / G68 / G77 / G78 / G610 / G615**, and chips such as **Snapdragon 4s Gen 2 / 680 / 685 / 695 / 720G / 778G / 865 / 870 / 888**, **Exynos 1280**, **Dimensity 700 / 6080 / 6100+ / 6300 / 7050 / 7200 / 7300**, **Helio G85 / G99 / G99 Ultra / G100 / G200** (including **Infinix Hot 60 Pro / XOS 15 144 Hz**), and **Google Tensor** — automatically switch into GameZ's lighter Economy Mode when needed.
- **Recommended settings:** leave **Flow Scale on `AUTO`** (or `20%–35%` Economy Mode), `2×` multiplier (`30 → 60` on 60 Hz panels), and `0%` Sharpness.

## Recommended Setup for Best Thermals & Smoothness

- **Turn OFF your phone's built-in gaming overlay:** Disable **Game Turbo** (POCO / Xiaomi / Redmi), **Game Booster** (Samsung), **Games Toolkit** (OnePlus / realme / OPPO), **Ultra Game Mode** (vivo / iQOO), **Moto Gametime** (Motorola), **Game Genie** (ASUS), **XArena / Game Mode** (Infinix / Tecno), built-in FPS counters, chat bubbles, and other floating boosters before playing. Competing overlays fight GameZ while it generates frames and can cause stutter, flicker, or FPS drops.
- **Use a phone cooler during Frame Generation:** Higher FPS (`2×` / `3×`) drives extra GPU and display throughput, which naturally increases battery drain and heat. Pairing GameZ with an active phone cooler prevents thermal throttling, protects battery health, and holds boosted FPS steady.
- **Keep Flow Scale on `AUTO`:** GameZ automatically eases Flow Scale down when your phone warms up and steps back up once temperatures cool.

## Not Supported

- 32-bit-only (`armeabi-v7a`) devices
- Android 9 (API 28) or older
- Devices without modern hardware graphics drivers

---

If your phone is Android 10+ (64-bit arm64-v8a), GameZ will automatically detect your hardware and pick the fastest safe mode on first launch.
