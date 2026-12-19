package dev.obsidian.frameforge.ui.onboarding

import android.content.Context

object OnboardingStore {

    private const val PREFS = "gamez_onboarding"
    private const val KEY_PERMISSIONS_DONE = "permissions_done"
    private const val KEY_GUIDE_DONE = "guide_done"

    private fun prefs(context: Context) = context.applicationContext
        .getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    fun permissionsDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_PERMISSIONS_DONE, false)

    fun setPermissionsDone(context: Context) {
        prefs(context).edit().putBoolean(KEY_PERMISSIONS_DONE, true).apply()
    }

    fun guideDone(context: Context): Boolean =
        prefs(context).getBoolean(KEY_GUIDE_DONE, false)

    fun setGuideDone(context: Context) {
        prefs(context).edit().putBoolean(KEY_GUIDE_DONE, true).apply()
    }
}
