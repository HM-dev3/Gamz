package dev.obsidian.frameforge.overlay

import dev.obsidian.frameforge.nativebridge.GpuTier
import dev.obsidian.frameforge.privileged.PrivilegedBridge
import dev.obsidian.frameforge.privileged.adb.AdbTlsShellClient
import dev.obsidian.frameforge.shizuku.FrameForgeUserService
import dev.obsidian.frameforge.shizuku.RefreshRateController
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameOverlayGuardTest {

    @Test
    fun notificationShadeVisibleMatchesCollapsedAndExpandedDumps() {
        val collapsedAndroid17 = listOf(
            "  Window #5 Window{c5e389d u0 NotificationShade}:",
            "    mViewVisibility=0x4 mHaveFrame=true mObscured=false",
            "    mHasSurface=false isReadyForDisplay()=false",
            "    isOnScreen=false",
            "    isVisible=false",
            "  Window #6 Window{80d7163 u0 StatusBar}:"
        )
        assertFalse(FrameForgeUserService.parseNotificationShadeVisible(collapsedAndroid17))

        val expandedAndroid17 = listOf(
            "  Window #5 Window{c5e389d u0 NotificationShade}:",
            "    mViewVisibility=0x0 mHaveFrame=true mObscured=false",
            "    mHasSurface=true isReadyForDisplay()=true",
            "    isOnScreen=true",
            "    isVisible=true",
            "  Window #6 Window{80d7163 u0 StatusBar}:"
        )
        assertTrue(FrameForgeUserService.parseNotificationShadeVisible(expandedAndroid17))

        val collapsedColorOsWithRetainedSurface = listOf(
            "  Window #4 Window{ab12cd u0 NotificationShade}:",
            "    mViewVisibility=0x0 mHaveFrame=true",
            "    mHasSurface=true isReadyForDisplay()=false",
            "    isOnScreen=false",
            "    isVisible=false",
            "  Window #5 Window{ef34gh u0 StatusBar}:"
        )
        assertFalse(FrameForgeUserService.parseNotificationShadeVisible(collapsedColorOsWithRetainedSurface))

        val legacyHiddenSurface = listOf(
            "  Window #4 Window{ab12cd u0 NotificationShade}:",
            "    mHasSurface=true",
            "    mLastHidden=true",
            "  Window #5 Window{ef34gh u0 StatusBar}:"
        )
        assertFalse(FrameForgeUserService.parseNotificationShadeVisible(legacyHiddenSurface))

        val legacyVisibleSurface = listOf(
            "  Window #4 Window{ab12cd u0 NotificationShade}:",
            "    mHasSurface=true",
            "    mLastHidden=false",
            "  Window #5 Window{ef34gh u0 StatusBar}:"
        )
        assertTrue(FrameForgeUserService.parseNotificationShadeVisible(legacyVisibleSurface))
    }

    @Test
    fun trackedGamePackageCoversSessionAndLibraryEntries() {
        assertFalse(
            GameOverlayService.isTrackedGamePackage(
                pkg = "",
                sessionTargets = setOf("com.olzhas.carparking.multyplayer"),
                addedLibrary = emptySet(),
                removedLibrary = emptySet(),
                hasProfile = false,
                manifestIsGame = true
            )
        )
        assertTrue(
            GameOverlayService.isTrackedGamePackage(
                pkg = "com.olzhas.carparking.multyplayer",
                sessionTargets = setOf("com.olzhas.carparking.multyplayer"),
                addedLibrary = emptySet(),
                removedLibrary = emptySet(),
                hasProfile = false,
                manifestIsGame = false
            )
        )
        assertTrue(
            GameOverlayService.isTrackedGamePackage(
                pkg = "com.example.customgame",
                sessionTargets = emptySet(),
                addedLibrary = setOf("com.example.customgame"),
                removedLibrary = emptySet(),
                hasProfile = false,
                manifestIsGame = false
            )
        )
        assertTrue(
            GameOverlayService.isTrackedGamePackage(
                pkg = "com.example.profilegame",
                sessionTargets = emptySet(),
                addedLibrary = emptySet(),
                removedLibrary = emptySet(),
                hasProfile = true,
                manifestIsGame = false
            )
        )
        assertFalse(
            GameOverlayService.isTrackedGamePackage(
                pkg = "com.example.removedgame",
                sessionTargets = emptySet(),
                addedLibrary = emptySet(),
                removedLibrary = setOf("com.example.removedgame"),
                hasProfile = false,
                manifestIsGame = true
            )
        )
        assertTrue(
            GameOverlayService.isTrackedGamePackage(
                pkg = "com.tencent.ig",
                sessionTargets = emptySet(),
                addedLibrary = emptySet(),
                removedLibrary = emptySet(),
                hasProfile = false,
                manifestIsGame = true
            )
        )
    }

    @Test
    fun parseManualConnectInputHandlesPortsAndIpv4() {
        assertEquals(null to 41823, PrivilegedBridge.parseManualConnectInput("41823"))
        assertEquals(null to 41823, PrivilegedBridge.parseManualConnectInput(":41823"))
        assertEquals("192.168.1.5" to 41823, PrivilegedBridge.parseManualConnectInput("192.168.1.5:41823"))
        assertNull(PrivilegedBridge.parseManualConnectInput(""))
        assertNull(PrivilegedBridge.parseManualConnectInput("0"))
        assertNull(PrivilegedBridge.parseManualConnectInput("99999"))
        assertNull(PrivilegedBridge.parseManualConnectInput("abc"))
        assertNull(PrivilegedBridge.parseManualConnectInput("999.168.1.5:41823"))
    }

    @Test
    fun activeSnapshotGuardRequiresRevealedSteadyStateInGame() {
        assertTrue(GameOverlayService.shouldRecordActiveSnapshot(OverlayState.ACTIVE_IN_GAME, false, true, 90))
        assertFalse(GameOverlayService.shouldRecordActiveSnapshot(OverlayState.ACTIVE_IN_GAME, false, true, 4))
        assertFalse(GameOverlayService.shouldRecordActiveSnapshot(OverlayState.ACTIVE_IN_GAME, true, true, 90))
        assertFalse(GameOverlayService.shouldRecordActiveSnapshot(OverlayState.ACTIVE_IN_GAME, false, false, 90))
        assertFalse(GameOverlayService.shouldRecordActiveSnapshot(OverlayState.PAUSED_BACKGROUND, false, true, 90))
        assertFalse(GameOverlayService.shouldRecordActiveSnapshot(OverlayState.PAUSED_SYSTEM_UI, false, true, 90))
        assertFalse(GameOverlayService.shouldRecordActiveSnapshot(OverlayState.ACTIVE_IN_GAME, false, true, 0))
    }

    @Test
    fun parseResolvedComponentExtractsValidLaunchActivity() {
        val sample = "priority=0 preferredOrder=0 match=0x108000 specificIndex=-1 isDefault=true\ncom.mobile.legends/com.moba.unityplugin.MobaGameMainActivity"
        assertEquals(
            "com.mobile.legends/com.moba.unityplugin.MobaGameMainActivity",
            FrameForgeUserService.parseResolvedComponent(sample, "com.mobile.legends")
        )
        assertNull(FrameForgeUserService.parseResolvedComponent("No activity found", "com.mobile.legends"))
        assertNull(FrameForgeUserService.parseResolvedComponent("com.other.app/.Main", "com.mobile.legends"))
        assertNull(FrameForgeUserService.parseResolvedComponent("com.mobile.legends/.Main;id", "com.mobile.legends"))
    }

    @Test
    fun oneUiRefreshRateModePrefersAdaptiveHighRefresh() {
        val key = RefreshRateController.SettingKey("secure", "refresh_rate_mode")
        assertEquals("0", RefreshRateController.settingValueForKey(key, 60))
        assertEquals("1", RefreshRateController.settingValueForKey(key, 120))

        val oneUiProfile = RefreshRateController.OemProfile(
            oem = "oneui",
            label = "Samsung One UI",
            keys = listOf(
                RefreshRateController.SettingKey("system", "min_refresh_rate"),
                RefreshRateController.SettingKey("system", "peak_refresh_rate"),
                key
            )
        )
        val adaptiveCalls = ArrayList<String>()
        RefreshRateController.applyLock(
            exec = { command ->
                adaptiveCalls += command
                when {
                    command == "settings get secure refresh_rate_mode" -> "1"
                    command == "dumpsys display" -> "mActiveModeId=2 DisplayModeRecord{mMode={id=2, width=1080, height=2316, fps=60.0}}"
                    else -> ""
                }
            },
            profile = oneUiProfile,
            targetHz = 120,
            settleAttempts = 1,
            settleDelayMillis = 0L
        )
        assertTrue(adaptiveCalls.contains("settings put secure refresh_rate_mode 1"))
        assertFalse(adaptiveCalls.contains("settings put secure refresh_rate_mode 2"))

        val legacyCalls = ArrayList<String>()
        val legacyResult = RefreshRateController.applyLock(
            exec = { command ->
                legacyCalls += command
                when {
                    command == "settings get secure refresh_rate_mode" -> "0"
                    command == "dumpsys display" && legacyCalls.contains("settings put secure refresh_rate_mode 2") ->
                        "mActiveModeId=1 DisplayModeRecord{mMode={id=1, width=1080, height=2400, fps=120.0}}"
                    command == "dumpsys display" ->
                        "mActiveModeId=2 DisplayModeRecord{mMode={id=2, width=1080, height=2400, fps=60.0}}"
                    else -> ""
                }
            },
            profile = oneUiProfile,
            targetHz = 120,
            settleAttempts = 1,
            settleDelayMillis = 0L
        )
        assertTrue(legacyResult.applied)
        assertTrue(legacyCalls.contains("settings put secure refresh_rate_mode 1"))
        assertTrue(legacyCalls.contains("settings put secure refresh_rate_mode 2"))
    }

    @Test
    fun flowScaleMigrationDropsLegacyHalfToRecommended35() {
        assertEquals(0.35f, OverlayPreferences.migratedFlowScale(0.50f, "mid", 0.35f))
        assertEquals(0.35f, OverlayPreferences.migratedFlowScale(0.50f, "upper-mid", 0.35f))
        assertNull(OverlayPreferences.migratedFlowScale(0.50f, "upper-mid", 0.50f))
        assertNull(OverlayPreferences.migratedFlowScale(0.50f, "flagship", 0.35f))
        assertNull(OverlayPreferences.migratedFlowScale(0.65f, "upper-mid", 0.35f))
    }

    @Test
    fun gpuTierParseHandlesLegacyAndVulkanCapabilityFormats() {
        val legacy = GpuTier.parseGpuInfo("20803|Adreno (TM) 725|0.50|upper-mid")
        assertEquals(20803, legacy.vendorId)
        assertEquals("Adreno (TM) 725", legacy.deviceName)
        assertEquals(0.50f, legacy.recommendedFlowScale, 0.001f)
        assertEquals("upper-mid", legacy.tier)
        assertEquals("", legacy.vulkanApi)
        assertTrue(legacy.frameGenSupported)
        assertEquals("vk13", legacy.engineMode)

        val v13 = GpuTier.parseGpuInfo("20803|Adreno (TM) 750|0.50|flagship|1.3|1|vk13")
        assertEquals("1.3", v13.vulkanApi)
        assertTrue(v13.frameGenSupported)
        assertEquals("vk13", v13.engineMode)

        val v11Unlocked = GpuTier.parseGpuInfo("20803|Adreno (TM) 710|0.35|mid|1.1|1|vk11")
        assertEquals("1.1", v11Unlocked.vulkanApi)
        assertTrue(v11Unlocked.frameGenSupported)
        assertEquals("vk11", v11Unlocked.engineMode)

        val legacy6Unsupported = GpuTier.parseGpuInfo("20803|Legacy|0.25|mid|1.0|0")
        assertEquals("1.0", legacy6Unsupported.vulkanApi)
        assertFalse(legacy6Unsupported.frameGenSupported)
        assertEquals("none", legacy6Unsupported.engineMode)
    }

    @Test
    fun migratedVulkan11FlowDefaultsLowersScaleAndDefaultSharpnessOnlyForVk11() {
        assertEquals(0.35f to 0.0f, OverlayPreferences.migratedVulkan11FlowDefaults(0.50f, 0.50f, "vk11", 0.35f))
        assertEquals(0.25f to 0.20f, OverlayPreferences.migratedVulkan11FlowDefaults(0.35f, 0.20f, "vk11", 0.25f))
        assertEquals(0.35f to 0.0f, OverlayPreferences.migratedVulkan11FlowDefaults(0.35f, 0.50f, "vk11", 0.35f))
        assertNull(OverlayPreferences.migratedVulkan11FlowDefaults(0.35f, 0.0f, "vk11", 0.35f))
        assertNull(OverlayPreferences.migratedVulkan11FlowDefaults(0.50f, 0.50f, "vk13", 0.35f))
    }

    @Test
    fun migratedVulkan11DefaultsClearsMultiplierAndDefaultSharpnessOnlyWhenUnsupported() {
        assertEquals(1.0f to 0.0f, OverlayPreferences.migratedVulkan11Defaults(2.0f, 0.5f, false))
        assertEquals(1.0f to 0.2f, OverlayPreferences.migratedVulkan11Defaults(3.0f, 0.2f, false))
        assertEquals(1.0f to 0.0f, OverlayPreferences.migratedVulkan11Defaults(1.0f, 0.5f, false))
        assertNull(OverlayPreferences.migratedVulkan11Defaults(1.0f, 0.0f, false))
        assertNull(OverlayPreferences.migratedVulkan11Defaults(3.0f, 0.5f, true))
    }

    @Test
    fun parseActiveProjectionPackageReadsOwnerSafely() {
        val recorderDump = """
            MEDIA PROJECTION MANAGER (dumpsys media_projection)
            Media Projection:
            Projection:
                packageName: com.android.systemui
                uid: 10123
        """.trimIndent()
        assertEquals("com.android.systemui", FrameForgeUserService.parseActiveProjectionPackage(recorderDump))

        val ownDump = """
            Projection:
                packageName: dev.obsidian.frameforge
                uid: 10626
        """.trimIndent()
        assertEquals("dev.obsidian.frameforge", FrameForgeUserService.parseActiveProjectionPackage(ownDump))

        assertEquals("", FrameForgeUserService.parseActiveProjectionPackage("MEDIA PROJECTION MANAGER\nMedia Projection: null"))
    }

    @Test
    fun decideProjectionStopActionHandlesRecorderConsentPauseAndLoops() {
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.IGNORE,
            GameOverlayService.decideProjectionStopAction(true, true, OverlayState.ACTIVE_IN_GAME, "com.discord", "dev.obsidian.frameforge", false, true, 1000L, 0, 0)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.YIELD_EXTERNAL_RECORDER,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.ACTIVE_IN_GAME, "com.discord", "dev.obsidian.frameforge", false, true, 1000L, 0, 0)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.STOP_CONSENT_REVOKED,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.ACTIVE_IN_GAME, "", "dev.obsidian.frameforge", true, false, 1500L, 0, 0)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.FALLBACK_CONSENT_CAPTURE,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.ACTIVE_IN_GAME, "", "dev.obsidian.frameforge", false, false, 1500L, 1, 0)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.FALLBACK_CONSENT_CAPTURE,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.ACTIVE_IN_GAME, "", "dev.obsidian.frameforge", false, false, 25_000L, 0, 0)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.FALLBACK_CONSENT_CAPTURE,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.PAUSED_BACKGROUND, "", "dev.obsidian.frameforge", false, false, 25_000L, 1, 0)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.YIELD_EXTERNAL_RECORDER,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.ACTIVE_IN_GAME, "", "dev.obsidian.frameforge", false, true, 1200L, 0, 2)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.DEFER_UNTIL_IN_GAME,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.PAUSED_SYSTEM_UI, "", "dev.obsidian.frameforge", false, true, 20_000L, 0, 0)
        )
        assertEquals(
            GameOverlayService.Companion.ProjectionStopAction.REACQUIRE_SILENT,
            GameOverlayService.decideProjectionStopAction(false, true, OverlayState.ACTIVE_IN_GAME, "", "dev.obsidian.frameforge", false, true, 20_000L, 0, 0)
        )
    }

    @Test
    fun shouldReassertRefreshLockDetectsSustained60HzClamp() {
        assertTrue(GameOverlayService.shouldReassertRefreshLock(OverlayState.ACTIVE_IN_GAME, false, true, 2.0f, 120f, 16.67f))
        assertTrue(GameOverlayService.shouldReassertRefreshLock(OverlayState.ACTIVE_IN_GAME, false, true, 3.0f, 120f, 11.11f))
        assertFalse(GameOverlayService.shouldReassertRefreshLock(OverlayState.ACTIVE_IN_GAME, false, true, 2.0f, 90f, 11.11f))
        assertFalse(GameOverlayService.shouldReassertRefreshLock(OverlayState.ACTIVE_IN_GAME, false, true, 2.0f, 120f, 8.33f))
        assertFalse(GameOverlayService.shouldReassertRefreshLock(OverlayState.ACTIVE_IN_GAME, true, true, 2.0f, 120f, 16.67f))
        assertFalse(GameOverlayService.shouldReassertRefreshLock(OverlayState.PAUSED_BACKGROUND, false, true, 2.0f, 120f, 16.67f))
        assertFalse(GameOverlayService.shouldReassertRefreshLock(OverlayState.ACTIVE_IN_GAME, false, true, 1.0f, 120f, 16.67f))
        assertFalse(GameOverlayService.shouldReassertRefreshLock(OverlayState.ACTIVE_IN_GAME, false, true, 2.0f, 60f, 16.67f))
    }

    @Test
    fun highBaseFpsHintAndFlowScale25WorkCleanly() {
        assertTrue(highBaseFpsHint(91, 3.0f, 120).contains("60 FPS"))
        assertTrue(highBaseFpsHint(91, 3.0f, 120).contains("40 FPS"))
        assertEquals("", highBaseFpsHint(60, 2.0f, 120))
        assertEquals("", highBaseFpsHint(30, 3.0f, 120))
        assertTrue(highBaseFpsHint(115, 1.5f, 120).contains("120 Hz"))
        assertEquals("", highBaseFpsHint(91, 1.0f, 120))
        assertEquals(0.25f, snapFlowScale(0.25f), 0.001f)
        assertEquals(0.25f, snapFlowScale(0.28f), 0.001f)
        assertEquals(0.35f, snapFlowScale(0.35f), 0.001f)
    }

    @Test
    fun refreshRateControllerHandlesRenderRateDisplayModesAndOems() {
        val supported = """
            Supported modes for display 0:
              Mode ID: 1, Resolution: 1080x2400, Refresh Rate:  60.00 Hz
              Mode ID: 2, Resolution: 1080x2400, Refresh Rate:  120.00 Hz
              Mode ID: 3, Resolution: 1080x2400, Refresh Rate:  90.00 Hz
        """.trimIndent()
        val active = """
            Active mode for display 0:
              Mode ID: 1, Resolution: 1080x2400, Refresh Rate: 60.00 Hz
        """.trimIndent()
        assertEquals(Triple(1080, 2400, "120.00"), RefreshRateController.parseMatchingDisplayMode(supported, active, 120))
        assertEquals(Triple(1080, 2400, "90.00"), RefreshRateController.parseMatchingDisplayMode(supported, active, 90))
        assertEquals("none", RefreshRateController.parseUserPreferredMode("User preferred display mode: -1 -1 0.0"))
        assertEquals("1080 2400 120.00", RefreshRateController.parseUserPreferredMode("User preferred display mode: 1080 2400 120.00"))

        val activeHz = RefreshRateController.activeModeHz {
            "mActiveModeId=2 DisplayModeRecord{mMode={id=2, width=1080, height=2400, fps=120.0}} renderFrameRate 60.00"
        }
        assertEquals(60, activeHz)

        val honor = RefreshRateController.resolveProfile("HONOR", "HONOR") { key ->
            if (key == "ro.build.version.magic") "9.0" else ""
        }
        assertEquals("honor", honor.oem)
        assertTrue(honor.keys.any { it.id == "system/user_refresh_rate" })

        val vivo = RefreshRateController.resolveProfile("vivo", "iQOO") { key ->
            if (key == "ro.vivo.os.version") "16.0" else ""
        }
        assertEquals("originos", vivo.oem)
        assertTrue(vivo.keys.any { it.id == "system/user_refresh_rate" })

        val colorOs = RefreshRateController.resolveProfile("OPPO", "OPPO") { key ->
            if (key == "ro.build.version.oplusrom") "V15.0.0" else ""
        }
        assertEquals("coloros", colorOs.oem)
        assertTrue(colorOs.keys.any { it.id == "system/user_refresh_rate" })

        val oneUi = RefreshRateController.resolveProfile("samsung", "samsung") { key ->
            if (key == "ro.build.version.oneui") "90000" else ""
        }
        assertEquals("oneui", oneUi.oem)
        assertTrue(oneUi.keys.any { it.id == "secure/refresh_rate_mode" })

        val hyperOsProfile = RefreshRateController.resolveProfile("Xiaomi", "Redmi") { key ->
            if (key == "ro.mi.os.version.name") "OS4.0" else ""
        }
        val calls = ArrayList<String>()
        val result = RefreshRateController.applyLock(
            exec = { command ->
                calls += command
                when (command) {
                    "cmd display get-supported-modes 0" -> supported
                    "cmd display get-active-mode 0" -> active
                    "dumpsys display" -> "mActiveModeId=2 DisplayModeRecord{mMode={id=2, width=1080, height=2400, fps=120.0}}"
                    else -> ""
                }
            },
            profile = hyperOsProfile,
            targetHz = 120,
            settleAttempts = 1,
            settleDelayMillis = 0L
        )
        assertTrue(result.applied)
        assertTrue(calls.contains("settings put system user_refresh_rate 120"))
        assertTrue(calls.contains("settings put secure miui_refresh_rate 120"))
        assertTrue(calls.contains("cmd display set-user-preferred-display-mode 1080 2400 120.00 0 false"))
        assertTrue(calls.contains("cmd display set-match-content-frame-rate-pref 0"))

        assertEquals("1", RefreshRateController.parseMatchContentPref("Match content frame rate type: 1"))
        assertEquals("0", RefreshRateController.parseMatchContentPref("Match content frame rate type: 0"))
        assertEquals("none", RefreshRateController.parseMatchContentPref(""))
        val restoreCalls = ArrayList<String>()
        RefreshRateController.restoreMatchContentPref({ cmd -> restoreCalls += cmd; "" }, "1")
        assertEquals(listOf("cmd display set-match-content-frame-rate-pref 1"), restoreCalls)
        RefreshRateController.restoreMatchContentPref({ cmd -> restoreCalls += cmd; "" }, "none")
        assertEquals(1, restoreCalls.size)
    }

    @Test
    fun adbTlsCertificateRejectionAndDaemonCommandAreSafe() {
        val alert = javax.net.ssl.SSLHandshakeException("SSLV3_ALERT_CERTIFICATE_UNKNOWN")
        val wrapped = RuntimeException("handshake failed", alert)
        assertTrue(AdbTlsShellClient.isCertificateRejectedError(alert))
        assertTrue(AdbTlsShellClient.isCertificateRejectedError(wrapped))
        assertTrue(AdbTlsShellClient.isCertificateRejectedError(RuntimeException("peer sent BAD_CERTIFICATE")))
        assertFalse(AdbTlsShellClient.isCertificateRejectedError(java.net.ConnectException("Connection refused")))
        assertFalse(AdbTlsShellClient.isCertificateRejectedError(null))
        assertTrue(AdbTlsShellClient.DAEMON_COMMAND.contains("pidof app_process app_process64"))
        assertTrue(AdbTlsShellClient.DAEMON_COMMAND.contains("grep -a -q PrivilegedDaemonMain"))
        assertTrue(AdbTlsShellClient.DAEMON_COMMAND.contains("frameforge_privileged.pid"))
        assertFalse(AdbTlsShellClient.DAEMON_COMMAND.contains("pkill -f"))
        assertFalse(AdbTlsShellClient.DAEMON_COMMAND.contains("for p in /proc/[0-9]*"))
    }

    @Test
    fun migratedMidTierSharpnessOnlyResetsDefaultMidTier() {
        assertEquals(0.0f, OverlayPreferences.migratedMidTierSharpness(0.5f, "mid"))
        assertNull(OverlayPreferences.migratedMidTierSharpness(0.25f, "mid"))
        assertNull(OverlayPreferences.migratedMidTierSharpness(0.5f, "upper-mid"))
        assertNull(OverlayPreferences.migratedMidTierSharpness(0.5f, "flagship"))
    }

    @Test
    fun oemRefreshProfilesIncludeExtendedOemKeysAndMappings() {
        val colorOs = RefreshRateController.resolveProfile("realme", "realme") { key ->
            if (key == "ro.build.version.oplusrom") "V16.0" else ""
        }
        assertEquals("coloros", colorOs.oem)
        val oplusKey = RefreshRateController.SettingKey("secure", "oplus_customize_screen_refresh_rate")
        assertTrue(colorOs.keys.contains(oplusKey))
        assertEquals("1", RefreshRateController.settingValueForKey(oplusKey, 120))
        assertEquals("3", RefreshRateController.settingValueForKey(oplusKey, 90))
        assertEquals("2", RefreshRateController.settingValueForKey(oplusKey, 60))

        val originOs = RefreshRateController.resolveProfile("vivo", "iQOO") { key ->
            if (key == "ro.vivo.os.version") "17.0" else ""
        }
        assertEquals("originos", originOs.oem)
        assertTrue(originOs.keys.any { it.id == "system/vivo_screen_refresh_rate_mode" })
        assertTrue(originOs.keys.any { it.id == "secure/vivo_screen_refresh_rate_mode" })

        val honor = RefreshRateController.resolveProfile("HONOR", "HONOR") { key ->
            if (key == "ro.build.version.magic") "11.0" else ""
        }
        assertEquals("honor", honor.oem)
        assertTrue(honor.keys.any { it.id == "secure/hw_screen_refresh_rate" })

        val transsion = RefreshRateController.resolveProfile("INFINIX", "Infinix") { "" }
        assertEquals("transsion", transsion.oem)
        assertTrue(transsion.keys.any { it.id == "system/tran_refresh_mode" })
    }
}
