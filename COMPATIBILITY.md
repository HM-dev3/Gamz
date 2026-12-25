# GameZ — Device & Processor Compatibility (v1)

## Minimum Requirements

- **Android 9 or higher (API 28–37, 64-bit arm64-v8a)** · **Zero Root needed**
- **Android 11–17 activation:** Built-in Wireless Debugging, Shizuku, or PC ADB.
- **Android 9 &amp; 10 activation:** Dedicated activation path with one-tap **Shizuku**, copyable **`adb tcpip 5555`** and 1-line **PC USB ADB** commands, or optional **Root**.

## Automatic Hardware Optimization &amp; Zero-FG Gaming Suite

On first launch, GameZ runs a fast local Vulkan probe (`PROBE_SCHEMA_VERSION = 17`) checking hardware buffer support (`VK_ANDROID_external_memory_android_hardware_buffer`), compute formats, and real-time timing:

- **Guaranteed · Verified Working** — Proven hardware path with full frame-generation support.
- **May Not Work · Beta** — Experimental / variable driver path; start in Economy Mode (`2×`, `20%–35%` Flow Scale).
- **Zero-FG Gaming Suite** — Automatically unlocked whenever an Android 9 device lacks `VK_ANDROID_external_memory_android_hardware_buffer`, runs a PowerVR Unisoc driver, or falls outside the real-time frame-gen budget. Frame Generation is cleanly disabled with an honest one-line status while **Deep Booster, DND, Footstep EQ, Mistouch Lock, Brightness Lock, Live Ping, Metrics HUD, Crosshair, and Private Game Vault** stay unlocked.

## Universal Chipset Matrix

| Chipset Family | GPU | Tier | Recommended Flow Scale | Multiplier Cap | Backend |
| :--- | :--- | :--- | :--- | :--- | :--- |
| **Snapdragon 7+ Gen 2 / 7 Gen 3 / 8 Gen 1–3 / 8s / 8 Elite** | Adreno 730–840 | Flagship | `50%–65%` (`AUTO`) | `3×` | Vulkan 1.3 |
| **MediaTek Dimensity 9200 / 9300 / 9400** | Immortalis-G715 / G720 / G925 | Flagship | `50%–65%` (`AUTO`) | `3×` | Vulkan 1.3 |
| **Samsung Exynos 1480 / 1580 / 2200 / 2400+** | Xclipse 530–950 | Upper-Mid / Flagship | `50%` (`AUTO`) | `3×` | Vulkan 1.3 |
| **MediaTek Dimensity 8000 / 8100 / 8200 / 8300** | Mali-G610 MC6 / Mali-G615 MC6 | Upper-Mid | `35%–50%` (`AUTO`) | `3×` (governor capped) | Vulkan 1.3 / 1.1 |
| **MediaTek Dimensity 1000 / 1000+** | Mali-G77 MC9 | Upper-Mid | `50%` (`AUTO`) | `2×` / `3×` | Vulkan 1.1 Flow |
| **MediaTek Dimensity 7200 / 7200-Ultra** | Mali-G610 MC4 | Upper-Mid | `35%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **MediaTek Dimensity 7030 / 7050** | Mali-G68 MC4 | Mid | `35%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **MediaTek Dimensity 700 / 6020 / 6080 / 6100+ / 6300 / 6400** | Mali-G57 MC2 | Economy (`mid-low`) | `20%–25%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **MediaTek Helio G95** | Mali-G76 MC4 | Mid | `35%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **MediaTek Helio G96 / G99 / G100 / G200** | Mali-G57 MC2 | Economy (`mid-low`) | `20%–25%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **MediaTek Helio G80 / G85 / G88** | Mali-G52 MC2 | Economy (`mid-low`) | `20%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **Unisoc T760 / T820** | Mali-G57 MC4 | Mid | `35%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **Unisoc T606 / T616** | Mali-G57 MC1 / MP1 | Economy (`mid-low`) | `20%` (`AUTO`) | `2×` | Vulkan 1.1 Flow |
| **Unisoc SC9863A / T310 / PowerVR** | PowerVR Rogue GE8320 / GE8322 | Zero-FG Suite | N/A | Off | Zero-FG Gaming Suite |

## Android 9 (API 28) Platform Safeguards

- Internal game audio playback capture (`AudioPlaybackCapture`) requires Android 10+; on Android 9, the screen recorder automatically limits audio options to **Mic** and **Mute**.
- Media saves use legacy public `Movies/GameZ` and `Pictures/GameZ` storage with `MediaScannerConnection` on Android 9, and scoped `MediaStore` (`IS_PENDING` / `RELATIVE_PATH`) on Android 10–17.
- Cross-vendor Vulkan 1.1 fallback avoids `VK_EXT_robustness2` (uses 1×1 dummy descriptors), handles `VK_QUEUE_FAMILY_EXTERNAL` and `SYNC_FD` `poll()` fallback, supports FP32 fallback, and uses tile-friendly `LOAD_OP_DONT_CARE` / `STORE_OP_DONT_CARE`.

## Not Supported

- 32-bit-only (`armeabi-v7a`) devices
- Android 8.1 (API 27) or older
