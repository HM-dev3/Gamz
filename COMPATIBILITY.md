# GameZ — Device & Processor Compatibility (v1)

## Minimum Requirements

- **Android 10 or higher (API 29, 64-bit arm64-v8a)** · **Vulkan 1.1+ GPU** · **Zero Root needed**
- **Android 11–17 activation:** Built-in Wireless Debugging, Shizuku, or PC ADB.
- **Android 10 (API 29) activation:** One-tap Shizuku detection, copyable 1-line PC USB ADB / `adb tcpip 5555` command, or optional Root (`su`) if present.

## Automatic First-Run 4-Tier GPU Probe

On first launch, GameZ benchmarks your actual GPU execution time (`VkQueryPool` timestamps) and automatically selects the optimal engine tier:

1. **Flagship** — High-headroom FP16 pipeline, full `2×` / `3×` / Custom multipliers, `50%–100%` Flow Scale.
2. **Upper-Mid** — FP16 pipeline with `AUTO` Flow Scale governor (`35%–50%` typical, scaling dynamically under thermal load).
3. **Mid-Low (Vulkan 1.1 Flow Backend · Economy 20%–35%)** — Lean 5-pass Vulkan 1.1 optical-flow compute backend targeting smooth `30 → 60` (`2×`) within a 16.67 ms GPU budget.
4. **Ultra-Low (Zero-FG Performance Mode)** — Honest hardware notice with zero crashes or lag; unlocks the full lightweight gaming suite (**Deep Booster, &lt;1 ms single-pass Spatial Sharpness + HDR Vibrance, Refresh-Rate Lock, Metrics HUD, Tactical Crosshair, Focus Shield, and Private Game Vault**).

## Fully Supported & Recommended Now

### Snapdragon (Adreno 7xx / 8xx)
- e.g., Snapdragon 7+ Gen 2 / 7 Gen 3 / 7+ Gen 3, 8 Gen 1 / 2 / 3, 8s Gen 3 / 4, 8 Elite series

### MediaTek Dimensity (8000 & 9000 Series)
- Modern Mali / Immortalis GPUs (e.g., Dimensity 8100, 8200, 8300, 8400, 9000, 9200, 9300, 9400)

### Samsung Exynos (Xclipse GPU)
- Newer Exynos chips (e.g., Exynos 1480, 1580, 2200, 2400+)

## Vulkan 1.1 Flow Backend · Economy 20%–35% Mode

- Vulkan 1.1 GPUs such as **Adreno 710, Adreno 619, Adreno 610, Mali-G57 / G68 / G77 / G78 / G610 / G615**, and mid-range chips (**Snapdragon 680 / 695 / 720G / 778G / 865 / 870 / 888**, **Dimensity 700 / 7050 / 7200**, **Helio G85 / G99**, **Google Tensor**) automatically run the lean Vulkan 1.1 optical-flow compute backend with automatic FP16 → FP32 fallback when needed.
- **Recommended settings:** leave **Flow Scale on `AUTO`** (or `20%–35%` Economy Mode), `2×` multiplier (`30 → 60` on 60 Hz panels), and `0%` Sharpness.

## Not Supported

- 32-bit-only (`armeabi-v7a`) devices
- Android 9 (API 28) or older
- Devices without Vulkan 1.1 drivers

---

If your phone is Android 10+ (64-bit arm64-v8a) with Vulkan 1.1+, GameZ will automatically probe your hardware and pick the fastest safe tier on first launch.
