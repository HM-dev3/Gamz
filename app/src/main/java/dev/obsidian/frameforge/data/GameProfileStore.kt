package dev.obsidian.frameforge.data

import android.content.Context
import org.json.JSONObject

class GameProfileStore(context: Context) {

    private val preferences = context.applicationContext
        .getSharedPreferences("gamez_profiles", Context.MODE_PRIVATE)
    private val cache = HashMap<String, GameProfile>()

    @Synchronized
    fun get(packageName: String): GameProfile? {
        cache[packageName]?.let { return it }
        val raw = preferences.getString(packageName, null) ?: return null
        val parsed = runCatching { decode(JSONObject(raw)) }.getOrNull() ?: return null
        cache[packageName] = parsed
        return parsed
    }

    @Synchronized
    fun put(packageName: String, profile: GameProfile) {
        cache[packageName] = profile
        preferences.edit().putString(packageName, encode(profile).toString()).apply()
    }

    @Synchronized
    fun remove(packageName: String) {
        cache.remove(packageName)
        preferences.edit().remove(packageName).apply()
    }

    @Synchronized
    fun all(): Map<String, GameProfile> {
        val result = HashMap<String, GameProfile>()
        preferences.all.forEach { (key, value) ->
            if (value is String) {
                runCatching { decode(JSONObject(value)) }.getOrNull()?.let {
                    result[key] = it
                    cache[key] = it
                }
            }
        }
        return result
    }

    private fun encode(profile: GameProfile): JSONObject = JSONObject()
        .put("useGlobalDefaults", profile.useGlobalDefaults)
        .put("multiplier", profile.multiplier.toDouble())
        .put("customMultiplier", profile.customMultiplier)
        .put("flowScale", profile.flowScale.toDouble())
        .put("sharpness", profile.sharpness.toDouble())
        .put("hdrEnabled", profile.hdrEnabled)
        .put("hdrIntensity", profile.hdrIntensity.toDouble())
        .put("refreshRateLock", profile.refreshRateLock.hz)
        .put("silenceNotifications", profile.focus.silenceNotifications)
        .put("autoBrightnessLock", profile.focus.autoBrightnessLock)
        .put("mistouchGuard", profile.focus.mistouchGuard)
        .put("crosshairEnabled", profile.crosshairEnabled)
        .put("autoBoostOnLaunch", profile.autoBoostOnLaunch)
        .put("hideFromHome", profile.hideFromHome)

    private fun decode(json: JSONObject): GameProfile = GameProfile(
        useGlobalDefaults = json.optBoolean("useGlobalDefaults", true),
        multiplier = json.optDouble("multiplier", 2.0).toFloat(),
        customMultiplier = json.optBoolean("customMultiplier", false),
        flowScale = json.optDouble("flowScale", 0.5).toFloat(),
        sharpness = json.optDouble("sharpness", 0.5).toFloat(),
        hdrEnabled = json.optBoolean("hdrEnabled", false),
        hdrIntensity = json.optDouble("hdrIntensity", 0.5).toFloat(),
        refreshRateLock = RefreshRateLock.fromHz(json.optInt("refreshRateLock", 0)),
        focus = FocusShieldSettings(
            silenceNotifications = json.optBoolean("silenceNotifications", false),
            autoBrightnessLock = json.optBoolean("autoBrightnessLock", false),
            mistouchGuard = json.optBoolean("mistouchGuard", false)
        ),
        crosshairEnabled = json.optBoolean("crosshairEnabled", false),
        autoBoostOnLaunch = json.optBoolean("autoBoostOnLaunch", false),
        hideFromHome = json.optBoolean("hideFromHome", false)
    )
}
