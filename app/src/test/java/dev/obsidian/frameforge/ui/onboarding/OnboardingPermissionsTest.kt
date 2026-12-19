package dev.obsidian.frameforge.ui.onboarding

import android.view.Surface
import dev.obsidian.frameforge.overlay.GameOverlayService
import dev.obsidian.frameforge.shizuku.RefreshRateController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class OnboardingPermissionsTest {

    @Test
    fun corePermissionsGrantedAllowsBatteryOptional() {
        assertEquals(3, OnboardingPermission.entries.size)
        assertEquals(
            listOf(
                OnboardingPermission.Notifications,
                OnboardingPermission.Battery,
                OnboardingPermission.Overlay
            ),
            OnboardingPermission.entries
        )

        val all = OnboardingPermission.entries.map { PermissionStatus(it, true) }
        assertTrue(OnboardingPermissions.corePermissionsGranted(all))

        val missingOverlay = OnboardingPermission.entries.map {
            PermissionStatus(it, it != OnboardingPermission.Overlay)
        }
        assertFalse(OnboardingPermissions.corePermissionsGranted(missingOverlay))

        val missingNotifications = OnboardingPermission.entries.map {
            PermissionStatus(it, it != OnboardingPermission.Notifications)
        }
        assertFalse(OnboardingPermissions.corePermissionsGranted(missingNotifications))

        val missingBattery = OnboardingPermission.entries.map {
            PermissionStatus(it, it != OnboardingPermission.Battery)
        }
        assertTrue(OnboardingPermissions.corePermissionsGranted(missingBattery))
    }

    @Test
    fun batteryGuidanceForDeviceMapsOemPaths() {
        assertTrue(OnboardingPermissions.batteryGuidanceForDevice("Xiaomi", "Redmi").contains("App Battery Saver"))
        assertTrue(OnboardingPermissions.batteryGuidanceForDevice("samsung", "samsung").contains("Unrestricted"))
        assertTrue(OnboardingPermissions.batteryGuidanceForDevice("OnePlus", "OnePlus").contains("Allow background activity"))
        assertTrue(OnboardingPermissions.batteryGuidanceForDevice("vivo", "iQOO").contains("High background power"))
        assertTrue(OnboardingPermissions.batteryGuidanceForDevice("Google", "google").contains("Stock Android"))
    }

    @Test
    fun resolveOrientedSizeMatchesDisplayRotation() {
        assertEquals(1220 to 2712, GameOverlayService.resolveOrientedSize(1220, 2712, 1220, 2712, Surface.ROTATION_0))
        assertEquals(2712 to 1220, GameOverlayService.resolveOrientedSize(1220, 2712, 1220, 2712, Surface.ROTATION_90))
        assertEquals(2712 to 1220, GameOverlayService.resolveOrientedSize(1220, 2712, 1220, 2712, Surface.ROTATION_270))
        assertEquals(2560 to 1600, GameOverlayService.resolveOrientedSize(2560, 1600, 2560, 1600, Surface.ROTATION_0))
        assertEquals(1600 to 2560, GameOverlayService.resolveOrientedSize(2560, 1600, 2560, 1600, Surface.ROTATION_90))
        assertEquals(1920 to 1080, GameOverlayService.resolveOrientedSize(1080, 1920, 1220, 2712, Surface.ROTATION_90))
        assertEquals(1080 to 2400, GameOverlayService.resolveOrientedSize(1080, 2400, 0, 0, Surface.ROTATION_90))
    }

    @Test
    fun refreshRateSettingValueMapsOneUiEnum() {
        val oneUiKey = RefreshRateController.SettingKey("secure", "refresh_rate_mode")
        val peakKey = RefreshRateController.SettingKey("system", "peak_refresh_rate")
        assertEquals("0", RefreshRateController.settingValueForKey(oneUiKey, 60))
        assertEquals("1", RefreshRateController.settingValueForKey(oneUiKey, 90))
        assertEquals("1", RefreshRateController.settingValueForKey(oneUiKey, 120))
        assertEquals("120", RefreshRateController.settingValueForKey(peakKey, 120))
    }
}
