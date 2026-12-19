package dev.obsidian.frameforge.data

import androidx.compose.runtime.Immutable

enum class RefreshRateLock(val hz: Int, val label: String) {
    AUTO(0, "AUTO"),
    HZ60(60, "60"),
    HZ90(90, "90"),
    HZ120(120, "120");

    companion object {
        fun fromHz(hz: Int): RefreshRateLock = entries.firstOrNull { it.hz == hz } ?: AUTO
    }
}

@Immutable
data class FocusShieldSettings(
    val silenceNotifications: Boolean = false,
    val autoBrightnessLock: Boolean = false,
    val mistouchGuard: Boolean = false
) {
    val anyEnabled: Boolean
        get() = silenceNotifications || autoBrightnessLock || mistouchGuard
}

@Immutable
data class GameProfile(
    val useGlobalDefaults: Boolean = true,
    val multiplier: Float = 2.0f,
    val customMultiplier: Boolean = false,
    val flowScale: Float = 0.50f,
    val sharpness: Float = 0.5f,
    val hdrEnabled: Boolean = false,
    val hdrIntensity: Float = 0.5f,
    val refreshRateLock: RefreshRateLock = RefreshRateLock.AUTO,
    val focus: FocusShieldSettings = FocusShieldSettings(),
    val crosshairEnabled: Boolean = false,
    val autoBoostOnLaunch: Boolean = false,
    val hideFromHome: Boolean = false
)
