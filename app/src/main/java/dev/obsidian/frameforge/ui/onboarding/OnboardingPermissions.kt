package dev.obsidian.frameforge.ui.onboarding

import android.Manifest
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat
import java.util.Locale

enum class OnboardingPermission(
    val title: String,
    val description: String,
    val reassurance: String
) {
    Notifications(
        title = "Notifications",
        description = "Keeps the foreground engine and quick status notification active.",
        reassurance = ""
    ),
    Battery(
        title = "Unrestricted Battery (Optional)",
        description = "Recommended so OEM power managers do not stop the background engine or auto-pause listener. You can continue setup even if your device hides this page.",
        reassurance = ""
    ),
    Overlay(
        title = "Display Over Other Apps",
        description = "Lets GameZ render interpolated frames, the Edge Beacon, live metrics HUD, and command dock over supported games.",
        reassurance = "Used solely to render your overlay and frame output; reads zero personal content"
    )
}

data class PermissionStatus(
    val permission: OnboardingPermission,
    val granted: Boolean
)

object OnboardingPermissions {

    fun all(context: Context): List<PermissionStatus> =
        OnboardingPermission.entries.map { PermissionStatus(it, isGranted(context, it)) }

    fun grantedCount(context: Context): Int = OnboardingPermission.entries.count { isGranted(context, it) }

    fun corePermissionsGranted(statuses: List<PermissionStatus>): Boolean {
        val grantedMap = statuses.associate { it.permission to it.granted }
        return grantedMap[OnboardingPermission.Notifications] == true &&
            grantedMap[OnboardingPermission.Overlay] == true
    }

    fun batteryGuidanceForDevice(
        manufacturer: String = Build.MANUFACTURER.orEmpty(),
        brand: String = Build.BRAND.orEmpty()
    ): String {
        val mfr = manufacturer.lowercase(Locale.US)
        val br = brand.lowercase(Locale.US)
        return when {
            mfr.contains("xiaomi") || br.contains("xiaomi") || br.contains("redmi") || br.contains("poco") ->
                "Xiaomi / Redmi / POCO: Settings → Battery → App Battery Saver → GameZ → No restrictions"
            mfr.contains("samsung") || br.contains("samsung") ->
                "Samsung: App Info → Battery → Unrestricted"
            mfr.contains("oneplus") || mfr.contains("oppo") || mfr.contains("realme") ||
                br.contains("oneplus") || br.contains("oppo") || br.contains("realme") ->
                "OnePlus / OPPO / realme: App Info → Battery usage → Allow background activity"
            mfr.contains("vivo") || mfr.contains("iqoo") || br.contains("vivo") || br.contains("iqoo") ->
                "Vivo / iQOO: App Info → Battery → High background power consumption"
            else ->
                "Stock Android: App Info → App battery usage → Unrestricted"
        }
    }

    fun isGranted(context: Context, permission: OnboardingPermission): Boolean = when (permission) {
        OnboardingPermission.Notifications ->
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
        OnboardingPermission.Battery ->
            context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName)
        OnboardingPermission.Overlay -> Settings.canDrawOverlays(context)
    }

    private fun startFirst(context: Context, vararg intents: Intent): Boolean {
        for (intent in intents) {
            val launched = runCatching {
                context.startActivity(Intent(intent).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }.isSuccess
            if (launched) {
                return true
            }
        }
        return false
    }

    private fun settingsFallback(): Intent = Intent(Settings.ACTION_SETTINGS)

    fun openSettings(context: Context, permission: OnboardingPermission) {
        when (permission) {
            OnboardingPermission.Notifications -> openNotificationSettings(context)
            OnboardingPermission.Battery -> {
                val mfr = Build.MANUFACTURER.orEmpty().lowercase(Locale.US)
                val br = Build.BRAND.orEmpty().lowercase(Locale.US)
                val isXiaomi = mfr.contains("xiaomi") || br.contains("xiaomi") ||
                    br.contains("redmi") || br.contains("poco")
                val intents = mutableListOf(
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    )
                )
                if (isXiaomi) {
                    val label = runCatching {
                        context.applicationInfo.loadLabel(context.packageManager).toString()
                    }.getOrDefault("GameZ")
                    intents += Intent().apply {
                        component = ComponentName(
                            "com.miui.powerkeeper",
                            "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"
                        )
                        putExtra("package_name", context.packageName)
                        putExtra("package_label", label)
                    }
                }
                intents += Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                intents += Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:${context.packageName}")
                )
                intents += settingsFallback()
                startFirst(context, *intents.toTypedArray())
            }
            OnboardingPermission.Overlay -> {
                startFirst(
                    context,
                    Intent(
                        Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                        Uri.parse("package:${context.packageName}")
                    ),
                    Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    settingsFallback()
                )
            }
        }
    }

    fun openNotificationSettings(context: Context) {
        val appSettings = Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
        startFirst(
            context,
            appSettings,
            Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
            settingsFallback()
        )
    }

    fun openWirelessDebugging(context: Context) {
        startFirst(
            context,
            Intent(Settings.ACTION_APPLICATION_DEVELOPMENT_SETTINGS),
            Intent(Settings.ACTION_SETTINGS)
        )
    }

    fun openAppInfo(context: Context) {
        startFirst(
            context,
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.parse("package:${context.packageName}")
            ),
            settingsFallback()
        )
    }
}
