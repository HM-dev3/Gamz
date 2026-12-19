package dev.obsidian.frameforge.ui.onboarding

import android.Manifest
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.PowerManager
import android.provider.Settings
import androidx.core.content.ContextCompat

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
        title = "Unrestricted Battery",
        description = "Stops Android and OEM power managers from killing the background engine and auto-pause listener.",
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

    fun corePermissionsGranted(statuses: List<PermissionStatus>): Boolean =
        statuses.all { it.granted }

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
                startFirst(
                    context,
                    Intent(
                        Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                        Uri.parse("package:${context.packageName}")
                    ),
                    Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS),
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}")),
                    settingsFallback()
                )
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
