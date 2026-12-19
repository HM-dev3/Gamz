package dev.obsidian.frameforge.shizuku

import android.os.Build
import java.util.Locale

object RefreshRateController {

    data class SettingKey(val namespace: String, val key: String) {
        val id: String
            get() = "$namespace/$key"
    }

    data class OemProfile(
        val oem: String,
        val label: String,
        val keys: List<SettingKey>
    )

    data class LockResult(
        val reachedHz: Int?,
        val route: List<SettingKey>,
        val applied: Boolean,
        val message: String
    )

    private val AOSP_KEYS = listOf(
        SettingKey("system", "min_refresh_rate"),
        SettingKey("system", "peak_refresh_rate")
    )

    private val EXTENDED_AOSP_KEYS = listOf(
        SettingKey("system", "min_refresh_rate"),
        SettingKey("system", "peak_refresh_rate"),
        SettingKey("system", "user_refresh_rate")
    )

    private val HYPEROS_KEYS = listOf(
        SettingKey("system", "min_refresh_rate"),
        SettingKey("system", "peak_refresh_rate"),
        SettingKey("system", "user_refresh_rate"),
        SettingKey("secure", "miui_refresh_rate")
    )

    private val ONEUI_KEYS = listOf(
        SettingKey("system", "min_refresh_rate"),
        SettingKey("system", "peak_refresh_rate"),
        SettingKey("secure", "refresh_rate_mode")
    )

    private val COLOROS_KEYS = EXTENDED_AOSP_KEYS + SettingKey("secure", "oplus_customize_screen_refresh_rate")

    private val ORIGINOS_KEYS = EXTENDED_AOSP_KEYS + listOf(
        SettingKey("system", "vivo_screen_refresh_rate_mode"),
        SettingKey("secure", "vivo_screen_refresh_rate_mode")
    )

    private val HONOR_KEYS = EXTENDED_AOSP_KEYS + SettingKey("secure", "hw_screen_refresh_rate")

    private val TRANSSION_KEYS = EXTENDED_AOSP_KEYS + SettingKey("system", "tran_refresh_mode")

    private val SNAPSHOT_KEYS = listOf(
        SettingKey("system", "min_refresh_rate"),
        SettingKey("system", "peak_refresh_rate"),
        SettingKey("system", "user_refresh_rate"),
        SettingKey("secure", "miui_refresh_rate"),
        SettingKey("secure", "refresh_rate_mode"),
        SettingKey("secure", "oplus_customize_screen_refresh_rate"),
        SettingKey("system", "vivo_screen_refresh_rate_mode"),
        SettingKey("secure", "vivo_screen_refresh_rate_mode"),
        SettingKey("secure", "hw_screen_refresh_rate"),
        SettingKey("system", "tran_refresh_mode")
    )

    @Volatile
    private var cachedProfile: OemProfile? = null

    @Volatile
    private var cachedRoute: List<SettingKey>? = null

    val snapshotKeys: List<SettingKey>
        get() = SNAPSHOT_KEYS

    val verifiedRoute: String
        get() = cachedRoute?.joinToString(",", transform = { it.id }).orEmpty()

    fun systemProperty(name: String): String = runCatching {
        val clazz = Class.forName("android.os.SystemProperties")
        val value = clazz.getMethod("get", String::class.java, String::class.java)
            .invoke(null, name, "") as? String
        value.orEmpty()
    }.getOrDefault("")

    fun detectProfile(propertyReader: (String) -> String = ::systemProperty): OemProfile {
        cachedProfile?.let { return it }
        val profile = resolveProfile(
            manufacturer = Build.MANUFACTURER.orEmpty(),
            brand = Build.BRAND.orEmpty(),
            propertyReader = propertyReader
        )
        cachedProfile = profile
        return profile
    }

    internal fun resolveProfile(
        manufacturer: String,
        brand: String,
        propertyReader: (String) -> String
    ): OemProfile {
        val mfr = manufacturer.lowercase(Locale.US)
        val br = brand.lowercase(Locale.US)
        val hyperOs = propertyReader("ro.miui.ui.version.name").trim()
        val miOs = propertyReader("ro.mi.os.version.name").trim()
        val oneUi = propertyReader("ro.build.version.oneui").trim()
        val oplus = propertyReader("ro.build.version.oplusrom").trim()
        val magicOs = propertyReader("ro.build.version.magic").trim()
        val vivoOs = propertyReader("ro.vivo.os.version").trim()
        return when {
            (mfr.contains("xiaomi") || br.contains("xiaomi") || br.contains("redmi") ||
                br.contains("poco") || hyperOs.isNotEmpty() || miOs.isNotEmpty()) -> {
                val version = miOs.ifEmpty { hyperOs }
                OemProfile("hyperos", "Xiaomi HyperOS $version".trim(), HYPEROS_KEYS)
            }
            mfr.contains("samsung") || oneUi.isNotEmpty() ->
                OemProfile("oneui", "Samsung One UI $oneUi".trim(), ONEUI_KEYS)
            mfr.contains("honor") || br.contains("honor") || magicOs.isNotEmpty() ->
                OemProfile("honor", "Honor MagicOS $magicOs".trim(), HONOR_KEYS)
            mfr.contains("vivo") || br.contains("vivo") || br.contains("iqoo") || vivoOs.isNotEmpty() ->
                OemProfile("originos", "Vivo OriginOS $vivoOs".trim(), ORIGINOS_KEYS)
            mfr.contains("oneplus") || mfr.contains("oppo") ||
                mfr.contains("realme") || oplus.isNotEmpty() ->
                OemProfile("coloros", "ColorOS/OxygenOS $oplus".trim(), COLOROS_KEYS)
            mfr.contains("infinix") || mfr.contains("tecno") || mfr.contains("itel") ||
                br.contains("infinix") || br.contains("tecno") || br.contains("itel") ->
                OemProfile("transsion", "Transsion XOS/HiOS $manufacturer".trim(), TRANSSION_KEYS)
            mfr.contains("google") ->
                OemProfile("pixel", "Google Pixel", AOSP_KEYS)
            else ->
                OemProfile("aosp", "AOSP $manufacturer".trim(), AOSP_KEYS)
        }
    }

    fun captureKeys(exec: (String) -> String?, profile: OemProfile): Map<String, String> {
        val result = LinkedHashMap<String, String>()
        for (key in SNAPSHOT_KEYS) {
            val value = exec("settings get ${key.namespace} ${key.key}")?.trim().orEmpty()
            result[key.id] = value.ifBlank { "null" }
        }
        return result
    }

    fun restoreKey(exec: (String) -> String?, namespace: String, key: String, value: String) {
        if (value.isBlank()) {
            return
        }
        if (value == "null") {
            exec("settings delete $namespace $key")
        } else {
            exec("settings put $namespace $key $value")
        }
    }

    internal fun parseMatchingDisplayMode(
        supportedDump: String,
        activeDump: String,
        targetHz: Int
    ): Triple<Int, Int, String>? {
        if (targetHz <= 0 || supportedDump.isBlank()) {
            return null
        }
        val activeResMatch = ACTIVE_RESOLUTION_REGEX.find(activeDump)
        val modeMatches = SUPPORTED_MODE_REGEX.findAll(supportedDump).toList()
        if (modeMatches.isEmpty()) {
            return null
        }
        val targetWidth = activeResMatch?.groupValues?.get(1)?.toIntOrNull()
            ?: modeMatches.first().groupValues[1].toIntOrNull()
            ?: return null
        val targetHeight = activeResMatch?.groupValues?.get(2)?.toIntOrNull()
            ?: modeMatches.first().groupValues[2].toIntOrNull()
            ?: return null
        val sameRes = modeMatches.mapNotNull { match ->
            val w = match.groupValues[1].toIntOrNull() ?: return@mapNotNull null
            val h = match.groupValues[2].toIntOrNull() ?: return@mapNotNull null
            val hzStr = match.groupValues[3]
            val hz = hzStr.toFloatOrNull() ?: return@mapNotNull null
            if (w == targetWidth && h == targetHeight) Triple(w, h, hzStr) to hz else null
        }
        if (sameRes.isEmpty()) {
            return null
        }
        val maxEntry = sameRes.maxByOrNull { it.second } ?: return null
        if (targetHz.toFloat() >= maxEntry.second - 1.5f) {
            return maxEntry.first
        }
        val closest = sameRes.minByOrNull { kotlin.math.abs(it.second - targetHz.toFloat()) } ?: return null
        return if (kotlin.math.abs(closest.second - targetHz.toFloat()) <= 3.5f) closest.first else null
    }

    internal fun parseUserPreferredMode(output: String?): String {
        if (output.isNullOrBlank()) {
            return "none"
        }
        val match = USER_PREFERRED_MODE_REGEX.find(output) ?: return "none"
        val width = match.groupValues[1].toIntOrNull() ?: return "none"
        val height = match.groupValues[2].toIntOrNull() ?: return "none"
        val hzStr = match.groupValues[3]
        val hz = hzStr.toFloatOrNull() ?: return "none"
        if (width <= 0 || height <= 0 || hz <= 0f) {
            return "none"
        }
        return "$width $height $hzStr"
    }

    fun restoreUserPreferredMode(exec: (String) -> String?, saved: String) {
        if (saved.isBlank() || saved == "none" || saved == "null") {
            exec("cmd display clear-user-preferred-display-mode 0")
        } else {
            exec("cmd display set-user-preferred-display-mode $saved 0 false")
        }
    }

    internal fun parseMatchContentPref(output: String?): String {
        if (output.isNullOrBlank()) {
            return "none"
        }
        return MATCH_CONTENT_PREF_REGEX.find(output)?.groupValues?.get(1) ?: "none"
    }

    fun restoreMatchContentPref(exec: (String) -> String?, saved: String) {
        val code = saved.trim().toIntOrNull() ?: return
        exec("cmd display set-match-content-frame-rate-pref $code")
    }

    fun activeModeHz(exec: (String) -> String?): Int? {
        val dump = exec("dumpsys display") ?: return null
        val render = Regex("renderFrameRate ([0-9.]+)").find(dump)
            ?.groupValues?.get(1)?.toFloatOrNull()
        if (render != null && render >= 24f) {
            return kotlin.math.round(render).toInt()
        }
        val activeId = Regex("mActiveModeId=(\\d+)").find(dump)?.groupValues?.get(1)
        if (activeId != null) {
            val record = Regex("DisplayModeRecord\\{mMode=\\{id=$activeId,[^}]*?fps=([0-9.]+)").find(dump)
            val fps = record?.groupValues?.get(1)?.toFloatOrNull()
            if (fps != null) {
                return fps.toInt()
            }
        }
        val peak = Regex("mActiveSfDisplayMode=DisplayMode\\{[^}]*?peakRefreshRate=([0-9.]+)").find(dump)
            ?.groupValues?.get(1)?.toFloatOrNull()
        return peak?.toInt()
    }

    internal fun settingValueForKey(key: SettingKey, targetHz: Int): String =
        when (key.key) {
            "refresh_rate_mode" -> if (targetHz <= 65) "0" else "1"
            "oplus_customize_screen_refresh_rate" -> when {
                targetHz >= 110 -> "1"
                targetHz >= 80 -> "3"
                else -> "2"
            }
            else -> targetHz.toString()
        }

    fun applyLock(
        exec: (String) -> String?,
        profile: OemProfile,
        targetHz: Int,
        settleAttempts: Int = 4,
        settleDelayMillis: Long = 150L
    ): LockResult {
        if (targetHz <= 0) {
            return LockResult(null, emptyList(), false, "")
        }
        val hasRefreshMode = profile.keys.any { it.key == "refresh_rate_mode" }
        val restingMode = if (targetHz > 65 && hasRefreshMode) {
            exec("settings get secure refresh_rate_mode")?.trim().orEmpty()
        } else {
            ""
        }
        val applied = ArrayList<SettingKey>()
        for (key in profile.keys) {
            exec("settings put ${key.namespace} ${key.key} ${settingValueForKey(key, targetHz)}")
            applied += key
        }
        val supportedDump = exec("cmd display get-supported-modes 0").orEmpty()
        val activeDump = exec("cmd display get-active-mode 0").orEmpty()
        val preferred = parseMatchingDisplayMode(supportedDump, activeDump, targetHz)
        if (preferred != null) {
            val (width, height, hzStr) = preferred
            exec("cmd display set-user-preferred-display-mode $width $height $hzStr 0 false")
        }
        if (targetHz > 65) {
            exec("cmd display set-match-content-frame-rate-pref 0")
        }
        var reached = waitForMode(exec, targetHz, settleAttempts, settleDelayMillis)
        if (reached == null && targetHz > 65 && hasRefreshMode && restingMode != "1") {
            exec("settings put secure refresh_rate_mode 2")
            reached = waitForMode(exec, targetHz, settleAttempts, settleDelayMillis)
        }
        val ok = reached != null
        if (ok) {
            cachedRoute = applied
        }
        val mode = if (ok) {
            "locked"
        } else {
            val current = activeModeHz(exec)
            "unreached(active=${current ?: "--"}Hz,requested=${targetHz}Hz)"
        }
        return LockResult(reached, applied, ok, mode)
    }

    private fun waitForMode(
        exec: (String) -> String?,
        targetHz: Int,
        attempts: Int,
        delayMillis: Long
    ): Int? {
        repeat(attempts.coerceAtLeast(1)) { attempt ->
            val active = activeModeHz(exec)
            if (active != null && kotlin.math.abs(active - targetHz) <= 3) {
                return active
            }
            if (attempt < attempts - 1 && delayMillis > 0L) {
                runCatching { Thread.sleep(delayMillis) }
            }
        }
        return null
    }

    private val ACTIVE_RESOLUTION_REGEX = Regex("Resolution:\\s*(\\d+)x(\\d+)")
    private val SUPPORTED_MODE_REGEX = Regex("Resolution:\\s*(\\d+)x(\\d+),\\s*Refresh Rate:\\s*([0-9.]+)")
    private val USER_PREFERRED_MODE_REGEX = Regex("User preferred display mode:\\s*(-?\\d+)\\s+(-?\\d+)\\s+([0-9.]+)")
    private val MATCH_CONTENT_PREF_REGEX = Regex("Match content frame rate type:\\s*(\\d+)")
}
