package dev.obsidian.frameforge.overlay

import android.content.Context
import androidx.compose.runtime.Immutable
import dev.obsidian.frameforge.nativebridge.GpuTier
import dev.obsidian.frameforge.data.FocusShieldSettings
import dev.obsidian.frameforge.data.RefreshRateLock
import kotlin.math.roundToInt

enum class OverlayEdge {
    LEFT,
    RIGHT
}

enum class CrosshairShape(val label: String) {
    DOT("DOT"),
    CROSS("CROSS"),
    OPEN("OPEN"),
    CHEVRON("CHEVRON")
}

@Immutable
data class CrosshairSettings(
    val enabled: Boolean = false,
    val shape: CrosshairShape = CrosshairShape.CROSS,
    val colorArgb: Int = 0xFFFFFFFF.toInt(),
    val sizeDp: Float = 16f,
    val gapDp: Float = 4f,
    val thicknessDp: Float = 1.5f,
    val opacity: Float = 0.9f,
    val outline: Boolean = true,
    val offsetX: Int = 0,
    val offsetY: Int = 0
)

val CrosshairColors = listOf(
    HudAccent("WHITE", 0xFFFFFFFF.toInt()),
    HudAccent("GREEN", 0xFF00FF66.toInt()),
    HudAccent("CYAN", 0xFF00E5FF.toInt()),
    HudAccent("RED", 0xFFFF3B30.toInt()),
    HudAccent("YELLOW", 0xFFFFD60A.toInt())
)

fun crosshairAccentLabel(argb: Int): String =
    CrosshairColors.firstOrNull { it.argb == argb }?.label ?: "CUSTOM"

enum class HudLayout {
    PILL,
    STACKED
}

enum class HudScale(val factor: Float) {
    S(0.85f),
    M(1.0f),
    L(1.2f)
}

data class HudAccent(val label: String, val argb: Int)

val FlowScaleOptions = listOf(0.25f, 0.35f, 0.50f, 0.65f, 0.75f, 1.00f)

val HudAccentColors = listOf(
    HudAccent("PEARL WHITE", 0xFFFFFFFF.toInt()),
    HudAccent("SKY BLUE", 0xFF6BB6FF.toInt()),
    HudAccent("ICE CYAN", 0xFF00E5FF.toInt()),
    HudAccent("EMERALD", 0xFF2ED573.toInt()),
    HudAccent("AMBER", 0xFFF59E0B.toInt())
)

@Immutable
data class BeaconSettings(
    val opacity: Float = 0.80f,
    val yPortrait: Float = 0.5f,
    val yLandscape: Float = 0.5f
)

const val MultiplierMin = 1.0f
const val MultiplierMax = 3.0f
const val CustomMultiplierMin = 1.0f

fun clampMultiplier(value: Float): Float =
    if (value.isFinite()) value.coerceIn(MultiplierMin, MultiplierMax) else 1.0f

fun snapMultiplier(value: Float): Float =
    ((clampMultiplier(value) * 10f).roundToInt() / 10f).coerceIn(MultiplierMin, MultiplierMax)

fun formatMultiplier(value: Float): String {
    val snapped = snapMultiplier(value)
    val tenths = (snapped * 10f).roundToInt()
    return "${tenths / 10}.${tenths % 10}×"
}

fun snapFlowScale(value: Float): Float =
    FlowScaleOptions.minByOrNull { kotlin.math.abs(it - value) } ?: 0.50f

fun highBaseFpsHint(baseFps: Int, multiplier: Float, refreshHz: Int): String {
    if (baseFps <= 0 || refreshHz < 60 || multiplier <= 1.001f) {
        return ""
    }
    val rounded = multiplier.roundToInt()
    val isInteger = kotlin.math.abs(multiplier - rounded) < 0.02f && rounded >= 2
    if (isInteger && baseFps.toFloat() > refreshHz / 1.65f) {
        val cap2x = (refreshHz / 2).coerceAtLeast(30)
        val cap3x = (refreshHz / 3).coerceAtLeast(30)
        return "Game at $baseFps FPS ($refreshHz Hz) · Cap game to $cap2x FPS (2×) or $cap3x FPS (3×), or use Custom"
    }
    if (!isInteger && baseFps.toFloat() > refreshHz / 1.12f) {
        return "Game at $baseFps FPS already fills $refreshHz Hz · Lower in-game FPS cap to generate frames"
    }
    return ""
}

@Immutable
data class EngineSettings(
    val multiplier: Float = 1.0f,
    val customMultiplier: Boolean = false,
    val sharpness: Float = 0.5f,
    val flowScale: Float = 0.50f,
    val hdrEnabled: Boolean = false,
    val hdrIntensity: Float = 0.5f,
    val edge: OverlayEdge = OverlayEdge.RIGHT
) {
    val hdrLiveIntensity: Float
        get() = if (hdrEnabled) hdrIntensity.coerceIn(0f, 1f) else 0f

    val compositorRequired: Boolean
        get() = multiplier > 1.001f || sharpness > 0.0001f || (hdrEnabled && hdrIntensity > 0.0001f)
}

@Immutable
data class MetricsSettings(
    val hudVisible: Boolean = true,
    val showFps: Boolean = true,
    val showAvg: Boolean = true,
    val showLow1: Boolean = true,
    val showCpu: Boolean = true,
    val showRam: Boolean = true,
    val showGpu: Boolean = true,
    val showTemp: Boolean = false,
    val showPower: Boolean = false,
    val showGraph: Boolean = false,
    val locked: Boolean = false,
    val accentArgb: Int = 0xFFFFFFFF.toInt(),
    val backgroundAlpha: Float = 0.80f,
    val layout: HudLayout = HudLayout.PILL,
    val scale: HudScale = HudScale.M,
    val portraitX: Float = 1.0f,
    val portraitY: Float = 0.02f,
    val landscapeX: Float = 1.0f,
    val landscapeY: Float = 0.04f
)

@Immutable
data class EngineLiveSnapshot(
    val running: Boolean = false,
    val compositorActive: Boolean = false,
    val baseFps: Int = 0,
    val outFps: Int = 0,
    val nativeFps: Int = 0,
    val currentFps: Int = 0,
    val avgFps: Int = 0,
    val low1Fps: Int = 0,
    val cpuPct: Float = 0f,
    val ramPct: Float = 0f,
    val ramUsedMb: Int = 0,
    val ramTotalMb: Int = 0,
    val gpuPct: Float = -1f,
    val gpuNode: String = "--",
    val tempC: Float = -1f,
    val tempNode: String = "--",
    val powerW: Float = -1f,
    val powerNode: String = "--",
    val frameIntervalsMs: List<Float> = emptyList(),
    val crosshair: CrosshairSettings = CrosshairSettings(),
    val profileLabel: String = "",
    val refreshLockHz: Int = 0,
    val displayRefreshHz: Int = 0,
    val focusShieldOn: Boolean = false,
    val gpuMs: Float = 0f,
    val flowMs: Float = 0f,
    val genMs: Float = 0f,
    val sharpenMs: Float = 0f,
    val lsfgReady: Boolean = false,
    val lsfgSetCode: Int = 0,
    val lsfgInitMs: Float = 0f,
    val lsfgCacheLoaded: Boolean = false,
    val fpsSource: String = "idle",
    val paused: Boolean = false,
    val boostRunning: Boolean = false,
    val boostFreedMb: Int = 0,
    val boostStopped: Int = 0,
    val boostCacheFreedMb: Int = 0,
    val boostDurationMs: Long = 0L,
    val overrideStatus: String = ""
)

class OverlayPreferences(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences("gamez_engine", Context.MODE_PRIVATE)

    fun snapshot(): EngineSettings {
        val multiplier = if (preferences.contains(KEY_MULTIPLIER)) {
            snapMultiplier(preferences.getFloat(KEY_MULTIPLIER, 1.0f))
        } else {
            when (preferences.getInt(KEY_LEGACY_FRAME_GEN, 0).coerceIn(0, 2)) {
                1 -> 2.0f
                2 -> 3.0f
                else -> 1.0f
            }
        }
        val custom = preferences.getBoolean(KEY_CUSTOM_MULTIPLIER, false) && multiplier > 1.001f
        val storedFlowScale = if (preferences.contains(KEY_FLOW_SCALE)) {
            preferences.getFloat(KEY_FLOW_SCALE, 0.50f)
        } else {
            GpuTier.current?.recommendedFlowScale ?: 0.50f
        }
        var effectiveFlowScale = storedFlowScale
        var effectiveMultiplier = multiplier
        var effectiveCustom = custom
        var effectiveSharpness = preferences.getFloat(KEY_SHARPNESS, 0.5f).coerceIn(0f, 1f)
        val resolvedTier = GpuTier.current
        if (resolvedTier != null && !preferences.getBoolean(KEY_FLOW_SCALE_TIER_MIGRATED_V9, false)) {
            val editor = preferences.edit()
                .putBoolean(KEY_FLOW_SCALE_TIER_MIGRATED, true)
                .putBoolean(KEY_FLOW_SCALE_TIER_MIGRATED_V9, true)
            val migrated = migratedFlowScale(storedFlowScale, resolvedTier.tier, resolvedTier.recommendedFlowScale)
            if (migrated != null) {
                effectiveFlowScale = migrated
                editor.putFloat(KEY_FLOW_SCALE, migrated)
            }
            editor.apply()
        }
        if (resolvedTier != null && !resolvedTier.frameGenSupported && !preferences.getBoolean(KEY_VULKAN11_DEFAULTS_V10, false)) {
            val editor = preferences.edit().putBoolean(KEY_VULKAN11_DEFAULTS_V10, true)
            val migratedDefaults = migratedVulkan11Defaults(
                effectiveMultiplier,
                effectiveSharpness,
                resolvedTier.frameGenSupported
            )
            if (migratedDefaults != null) {
                effectiveMultiplier = migratedDefaults.first
                effectiveSharpness = migratedDefaults.second
                if (effectiveMultiplier <= 1.001f) {
                    effectiveCustom = false
                    editor.putBoolean(KEY_CUSTOM_MULTIPLIER, false)
                }
                editor.putFloat(KEY_MULTIPLIER, effectiveMultiplier)
                editor.putFloat(KEY_SHARPNESS, effectiveSharpness)
            }
            editor.apply()
        }
        if (resolvedTier != null && resolvedTier.engineMode == "vk11" && resolvedTier.frameGenSupported && !preferences.getBoolean(KEY_VULKAN11_FLOW_UNLOCK_V13, false)) {
            val editor = preferences.edit().putBoolean(KEY_VULKAN11_FLOW_UNLOCK_V13, true)
            val migratedFlow = migratedVulkan11FlowDefaults(
                effectiveFlowScale,
                effectiveSharpness,
                resolvedTier.engineMode,
                resolvedTier.recommendedFlowScale
            )
            if (migratedFlow != null) {
                effectiveFlowScale = migratedFlow.first
                effectiveSharpness = migratedFlow.second
                editor.putFloat(KEY_FLOW_SCALE, effectiveFlowScale)
                editor.putFloat(KEY_SHARPNESS, effectiveSharpness)
            }
            editor.apply()
        }
        if (resolvedTier != null && resolvedTier.tier == "mid" && !preferences.getBoolean(KEY_MID_TIER_SHARPNESS_V14, false)) {
            val editor = preferences.edit().putBoolean(KEY_MID_TIER_SHARPNESS_V14, true)
            val migratedSharpness = migratedMidTierSharpness(effectiveSharpness, resolvedTier.tier)
            if (migratedSharpness != null) {
                effectiveSharpness = migratedSharpness
                editor.putFloat(KEY_SHARPNESS, effectiveSharpness)
            }
            editor.apply()
        }
        return EngineSettings(
            multiplier = effectiveMultiplier,
            customMultiplier = effectiveCustom,
            sharpness = effectiveSharpness,
            flowScale = snapFlowScale(effectiveFlowScale),
            hdrEnabled = preferences.getBoolean(KEY_HDR_ENABLED, false),
            hdrIntensity = preferences.getFloat(KEY_HDR_INTENSITY, 0.5f).coerceIn(0f, 1f),
            edge = preferences.getString(KEY_EDGE, null)?.let { value ->
                OverlayEdge.entries.firstOrNull { it.name == value }
            } ?: OverlayEdge.RIGHT
        )
    }

    fun write(settings: EngineSettings) {
        preferences.edit()
            .putFloat(KEY_MULTIPLIER, snapMultiplier(settings.multiplier))
            .putBoolean(KEY_CUSTOM_MULTIPLIER, settings.customMultiplier)
            .putFloat(KEY_SHARPNESS, settings.sharpness.coerceIn(0f, 1f))
            .putFloat(KEY_FLOW_SCALE, snapFlowScale(settings.flowScale))
            .putBoolean(KEY_HDR_ENABLED, settings.hdrEnabled)
            .putFloat(KEY_HDR_INTENSITY, settings.hdrIntensity.coerceIn(0f, 1f))
            .putString(KEY_EDGE, settings.edge.name)
            .remove(KEY_LEGACY_FRAME_GEN)
            .apply()
    }

    fun metricsSnapshot(): MetricsSettings = MetricsSettings(
        hudVisible = preferences.getBoolean(KEY_HUD_VISIBLE, true),
        showFps = preferences.getBoolean(KEY_SHOW_FPS, true),
        showAvg = preferences.getBoolean(KEY_SHOW_AVG, true),
        showLow1 = preferences.getBoolean(KEY_SHOW_LOW1, true),
        showCpu = preferences.getBoolean(KEY_SHOW_CPU, true),
        showRam = preferences.getBoolean(KEY_SHOW_RAM, true),
        showGpu = preferences.getBoolean(KEY_SHOW_GPU, true),
        showTemp = preferences.getBoolean(KEY_SHOW_TEMP, false),
        showPower = preferences.getBoolean(KEY_SHOW_POWER, false),
        showGraph = preferences.getBoolean(KEY_SHOW_GRAPH, false),
        locked = preferences.getBoolean(KEY_HUD_LOCKED, false),
        accentArgb = preferences.getInt(KEY_HUD_ACCENT, 0xFFFFFFFF.toInt()).let { stored ->
            if (HudAccentColors.any { it.argb == stored }) stored else 0xFFFFFFFF.toInt()
        },
        backgroundAlpha = preferences.getFloat(KEY_HUD_BG_ALPHA, 0.80f).coerceIn(0f, 1f),
        layout = preferences.getString(KEY_HUD_LAYOUT, null)?.let { value ->
            HudLayout.entries.firstOrNull { it.name == value }
        } ?: HudLayout.PILL,
        scale = preferences.getString(KEY_HUD_SCALE, null)?.let { value ->
            HudScale.entries.firstOrNull { it.name == value }
        } ?: HudScale.M,
        portraitX = preferences.getFloat(KEY_HUD_PORTRAIT_X, 1.0f).coerceIn(0f, 1f),
        portraitY = preferences.getFloat(KEY_HUD_PORTRAIT_Y, 0.02f).coerceIn(0f, 1f),
        landscapeX = preferences.getFloat(KEY_HUD_LANDSCAPE_X, 1.0f).coerceIn(0f, 1f),
        landscapeY = preferences.getFloat(KEY_HUD_LANDSCAPE_Y, 0.04f).coerceIn(0f, 1f)
    )

    fun writeMetrics(settings: MetricsSettings) {
        preferences.edit()
            .putBoolean(KEY_HUD_VISIBLE, settings.hudVisible)
            .putBoolean(KEY_SHOW_FPS, settings.showFps)
            .putBoolean(KEY_SHOW_AVG, settings.showAvg)
            .putBoolean(KEY_SHOW_LOW1, settings.showLow1)
            .putBoolean(KEY_SHOW_CPU, settings.showCpu)
            .putBoolean(KEY_SHOW_RAM, settings.showRam)
            .putBoolean(KEY_SHOW_GPU, settings.showGpu)
            .putBoolean(KEY_SHOW_TEMP, settings.showTemp)
            .putBoolean(KEY_SHOW_POWER, settings.showPower)
            .putBoolean(KEY_SHOW_GRAPH, settings.showGraph)
            .putBoolean(KEY_HUD_LOCKED, settings.locked)
            .putInt(KEY_HUD_ACCENT, settings.accentArgb)
            .putFloat(KEY_HUD_BG_ALPHA, settings.backgroundAlpha.coerceIn(0f, 1f))
            .putString(KEY_HUD_LAYOUT, settings.layout.name)
            .putString(KEY_HUD_SCALE, settings.scale.name)
            .putFloat(KEY_HUD_PORTRAIT_X, settings.portraitX.coerceIn(0f, 1f))
            .putFloat(KEY_HUD_PORTRAIT_Y, settings.portraitY.coerceIn(0f, 1f))
            .putFloat(KEY_HUD_LANDSCAPE_X, settings.landscapeX.coerceIn(0f, 1f))
            .putFloat(KEY_HUD_LANDSCAPE_Y, settings.landscapeY.coerceIn(0f, 1f))
            .apply()
    }

    fun engineTargetPackage(): String = preferences.getString(KEY_TARGET_PACKAGE, "").orEmpty()

    fun writeTargetPackage(packageName: String) {
        preferences.edit().putString(KEY_TARGET_PACKAGE, packageName).apply()
    }

    fun crosshairSnapshot(): CrosshairSettings = CrosshairSettings(
        enabled = preferences.getBoolean(KEY_CROSSHAIR_ENABLED, false),
        shape = preferences.getString(KEY_CROSSHAIR_SHAPE, null)?.let { value ->
            CrosshairShape.entries.firstOrNull { it.name == value }
        } ?: CrosshairShape.CROSS,
        colorArgb = preferences.getInt(KEY_CROSSHAIR_COLOR, 0xFFFFFFFF.toInt()).let { stored ->
            if (CrosshairColors.any { it.argb == stored }) stored else 0xFFFFFFFF.toInt()
        },
        sizeDp = preferences.getFloat(KEY_CROSSHAIR_SIZE, 16f).coerceIn(4f, 32f),
        gapDp = preferences.getFloat(KEY_CROSSHAIR_GAP, 4f).coerceIn(0f, 14f),
        thicknessDp = preferences.getFloat(KEY_CROSSHAIR_THICKNESS, 1.5f).coerceIn(1f, 4f),
        opacity = preferences.getFloat(KEY_CROSSHAIR_OPACITY, 0.9f).coerceIn(0.25f, 1f),
        outline = preferences.getBoolean(KEY_CROSSHAIR_OUTLINE, true),
        offsetX = preferences.getInt(KEY_CROSSHAIR_OFFSET_X, 0).coerceIn(-30, 30),
        offsetY = preferences.getInt(KEY_CROSSHAIR_OFFSET_Y, 0).coerceIn(-30, 30)
    )

    fun writeCrosshair(settings: CrosshairSettings) {
        preferences.edit()
            .putBoolean(KEY_CROSSHAIR_ENABLED, settings.enabled)
            .putString(KEY_CROSSHAIR_SHAPE, settings.shape.name)
            .putInt(KEY_CROSSHAIR_COLOR, settings.colorArgb)
            .putFloat(KEY_CROSSHAIR_SIZE, settings.sizeDp.coerceIn(4f, 32f))
            .putFloat(KEY_CROSSHAIR_GAP, settings.gapDp.coerceIn(0f, 14f))
            .putFloat(KEY_CROSSHAIR_THICKNESS, settings.thicknessDp.coerceIn(1f, 4f))
            .putFloat(KEY_CROSSHAIR_OPACITY, settings.opacity.coerceIn(0.25f, 1f))
            .putBoolean(KEY_CROSSHAIR_OUTLINE, settings.outline)
            .putInt(KEY_CROSSHAIR_OFFSET_X, settings.offsetX.coerceIn(-30, 30))
            .putInt(KEY_CROSSHAIR_OFFSET_Y, settings.offsetY.coerceIn(-30, 30))
            .apply()
    }

    fun focusSnapshot(): FocusShieldSettings = FocusShieldSettings(
        silenceNotifications = preferences.getBoolean(KEY_FOCUS_DND, false),
        autoBrightnessLock = preferences.getBoolean(KEY_FOCUS_BRIGHTNESS, false),
        mistouchGuard = preferences.getBoolean(KEY_FOCUS_MISTOUCH, false)
    )

    fun writeFocus(settings: FocusShieldSettings) {
        preferences.edit()
            .putBoolean(KEY_FOCUS_DND, settings.silenceNotifications)
            .putBoolean(KEY_FOCUS_BRIGHTNESS, settings.autoBrightnessLock)
            .putBoolean(KEY_FOCUS_MISTOUCH, settings.mistouchGuard)
            .apply()
    }

    fun refreshLockSnapshot(): RefreshRateLock =
        RefreshRateLock.fromHz(preferences.getInt(KEY_REFRESH_LOCK, 0))

    fun writeRefreshLock(lock: RefreshRateLock) {
        preferences.edit().putInt(KEY_REFRESH_LOCK, lock.hz).apply()
    }

    fun beaconSnapshot(): BeaconSettings = BeaconSettings(
        opacity = preferences.getFloat(KEY_BEACON_OPACITY, 0.80f).coerceIn(0.35f, 1f),
        yPortrait = preferences.getFloat(KEY_BEACON_Y_PORTRAIT, 0.5f).coerceIn(0f, 1f),
        yLandscape = preferences.getFloat(KEY_BEACON_Y_LANDSCAPE, 0.5f).coerceIn(0f, 1f)
    )

    fun writeBeacon(settings: BeaconSettings) {
        preferences.edit()
            .putFloat(KEY_BEACON_OPACITY, settings.opacity.coerceIn(0.35f, 1f))
            .putFloat(KEY_BEACON_Y_PORTRAIT, settings.yPortrait.coerceIn(0f, 1f))
            .putFloat(KEY_BEACON_Y_LANDSCAPE, settings.yLandscape.coerceIn(0f, 1f))
            .apply()
    }

    fun preferConsentCapture(): Boolean =
        preferences.getBoolean(KEY_PREFER_CONSENT_CAPTURE, false)

    fun writePreferConsentCapture(prefer: Boolean) {
        preferences.edit().putBoolean(KEY_PREFER_CONSENT_CAPTURE, prefer).apply()
    }

    fun anyAppOverlay(): Boolean =
        preferences.getBoolean(KEY_ANY_APP_OVERLAY, false)

    fun writeAnyAppOverlay(enabled: Boolean) {
        preferences.edit().putBoolean(KEY_ANY_APP_OVERLAY, enabled).apply()
    }

    internal companion object {
        internal fun migratedVulkan11FlowDefaults(
            flowScale: Float,
            sharpness: Float,
            engineMode: String,
            recommendedFlowScale: Float
        ): Pair<Float, Float>? {
            if (engineMode != "vk11") {
                return null
            }
            val nextFlowScale = if (flowScale > recommendedFlowScale + 0.01f) recommendedFlowScale else flowScale
            val nextSharpness = if (sharpness in 0.49f..0.51f) 0.0f else sharpness
            return if (nextFlowScale != flowScale || nextSharpness != sharpness) {
                nextFlowScale to nextSharpness
            } else {
                null
            }
        }

        internal fun migratedVulkan11Defaults(
            multiplier: Float,
            sharpness: Float,
            frameGenSupported: Boolean
        ): Pair<Float, Float>? {
            if (frameGenSupported) {
                return null
            }
            val nextMultiplier = if (multiplier > 1.001f) 1.0f else multiplier
            val nextSharpness = if (sharpness in 0.49f..0.51f) 0.0f else sharpness
            return if (nextMultiplier != multiplier || nextSharpness != sharpness) {
                nextMultiplier to nextSharpness
            } else {
                null
            }
        }

        internal fun migratedFlowScale(stored: Float, tier: String, recommended: Float): Float? =
            if ((tier == "mid" || tier == "upper-mid") &&
                recommended <= 0.36f &&
                stored >= 0.48f &&
                stored <= 0.52f
            ) {
                0.35f
            } else {
                null
            }
        internal fun migratedMidTierSharpness(currentSharpness: Float, tier: String): Float? =
            if (tier == "mid" && kotlin.math.abs(currentSharpness - 0.5f) < 0.02f) {
                0.0f
            } else {
                null
            }

        const val KEY_MULTIPLIER = "multiplier"
        const val KEY_CUSTOM_MULTIPLIER = "multiplier_custom"
        const val KEY_LEGACY_FRAME_GEN = "frame_gen"
        const val KEY_SHARPNESS = "sharpness"
        const val KEY_FLOW_SCALE = "flow_scale"
        const val KEY_FLOW_SCALE_TIER_MIGRATED = "flow_scale_tier_migrated_v6"
        const val KEY_FLOW_SCALE_TIER_MIGRATED_V9 = "flow_scale_tier_migrated_v9"
        const val KEY_VULKAN11_DEFAULTS_V10 = "vulkan11_defaults_v10"
        const val KEY_VULKAN11_FLOW_UNLOCK_V13 = "vulkan11_flow_unlock_v13"
        const val KEY_MID_TIER_SHARPNESS_V14 = "mid_tier_sharpness_v14"
        const val KEY_PREFER_CONSENT_CAPTURE = "prefer_consent_capture"
        const val KEY_ANY_APP_OVERLAY = "any_app_overlay"
        const val KEY_HDR_ENABLED = "hdr_enabled"
        const val KEY_HDR_INTENSITY = "hdr_intensity"
        const val KEY_EDGE = "edge"
        const val KEY_TARGET_PACKAGE = "target_package"
        const val KEY_HUD_VISIBLE = "hud_visible"
        const val KEY_SHOW_FPS = "hud_show_fps"
        const val KEY_SHOW_AVG = "hud_show_avg"
        const val KEY_SHOW_LOW1 = "hud_show_low1"
        const val KEY_SHOW_CPU = "hud_show_cpu"
        const val KEY_SHOW_RAM = "hud_show_ram"
        const val KEY_SHOW_GPU = "hud_show_gpu"
        const val KEY_HUD_LOCKED = "hud_locked"
        const val KEY_HUD_ACCENT = "hud_accent"
        const val KEY_HUD_BG_ALPHA = "hud_bg_alpha"
        const val KEY_HUD_LAYOUT = "hud_layout"
        const val KEY_HUD_SCALE = "hud_scale"
        const val KEY_HUD_PORTRAIT_X = "hud_portrait_x"
        const val KEY_HUD_PORTRAIT_Y = "hud_portrait_y"
        const val KEY_HUD_LANDSCAPE_X = "hud_landscape_x"
        const val KEY_HUD_LANDSCAPE_Y = "hud_landscape_y"
        const val KEY_SHOW_TEMP = "hud_show_temp"
        const val KEY_SHOW_POWER = "hud_show_power"
        const val KEY_SHOW_GRAPH = "hud_show_graph"
        const val KEY_CROSSHAIR_ENABLED = "crosshair_enabled"
        const val KEY_CROSSHAIR_SHAPE = "crosshair_shape"
        const val KEY_CROSSHAIR_COLOR = "crosshair_color"
        const val KEY_CROSSHAIR_SIZE = "crosshair_size"
        const val KEY_CROSSHAIR_GAP = "crosshair_gap"
        const val KEY_CROSSHAIR_THICKNESS = "crosshair_thickness"
        const val KEY_CROSSHAIR_OPACITY = "crosshair_opacity"
        const val KEY_CROSSHAIR_OUTLINE = "crosshair_outline"
        const val KEY_CROSSHAIR_OFFSET_X = "crosshair_offset_x"
        const val KEY_CROSSHAIR_OFFSET_Y = "crosshair_offset_y"
        const val KEY_FOCUS_DND = "focus_dnd"
        const val KEY_FOCUS_BRIGHTNESS = "focus_brightness"
        const val KEY_FOCUS_MISTOUCH = "focus_mistouch"
        const val KEY_REFRESH_LOCK = "refresh_lock_hz"
        const val KEY_BEACON_OPACITY = "beacon_opacity"
        const val KEY_BEACON_Y_PORTRAIT = "beacon_y_portrait"
        const val KEY_BEACON_Y_LANDSCAPE = "beacon_y_landscape"
    }
}
