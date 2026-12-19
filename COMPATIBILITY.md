# GameZ — Device & Processor Compatibility (v1)

## Minimum Requirements

- **Android 13 or higher (64-bit)** · **Zero Root needed**

## Fully Supported & Recommended Now

### Snapdragon (Adreno 7xx / 8xx)
- e.g., Snapdragon 7+ Gen 2 / 7 Gen 3 / 7+ Gen 3, 8 Gen 1 / 2 / 3, 8s Gen 3 / 4, 8 Elite series

### MediaTek Dimensity (8000 & 9000 Series)
- Modern Mali / Immortalis GPUs (e.g., Dimensity 8100, 8200, 8300, 8400, 9000, 9200, 9300, 9400)

### Samsung Exynos (Xclipse GPU)
- Newer Exynos chips (e.g., Exynos 1480, 1580, 2200, 2400+)

## Experimental (Built-In Open-Source Vulkan 1.1 Flow Backend)

- Vulkan 1.1 GPUs such as **Adreno 710, Adreno 619, Adreno 610, and Mali-G77 MC9** now run GameZ's built-in MIT open-source Vulkan 1.1 optical-flow compute backend automatically.
- **Recommended settings on Vulkan 1.1 GPUs:** start at `2×` multiplier, `25%–35%` Flow Scale (`Adreno 610` defaults to `25%`), and `0%` Sharpness. On `60 Hz` displays, max output is `60 FPS` (`30 → 60`).
- Mid-range / older 64-bit Snapdragon (e.g., 778G, 865, 870, 888)
- Older Dimensity (e.g., 700 / 7050 / 7200)
- Google Tensor

Frame generation performance varies by GPU driver and thermal headroom; **Deep Booster, Sharpness, HDR Vibrance, Crosshair, and Metrics HUD** also work independently.

## Skip for Now (Coming in Future Updates)

- Phones on Android 12 or older
- 32-bit devices
- Entry-level Helio / legacy Mali chips

---

If your phone is in the **Recommended** list, you're good to install right away. If you're on an older chip, sit tight — wider optimization is coming in upcoming updates!
