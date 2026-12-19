package dev.obsidian.frameforge.shizuku

import android.content.Context
import android.os.Bundle
import android.os.IBinder
import android.os.IInterface
import android.os.Process
import android.os.StatFs
import android.os.SystemClock
import android.util.Log
import android.view.SurfaceControl
import dev.obsidian.frameforge.privileged.DeviceCapabilities
import java.io.File
import java.util.Locale
import java.util.concurrent.TimeUnit

class FrameForgeUserService : IFrameForgePrivilegedService.Stub {

    constructor() : super()

    constructor(@Suppress("UNUSED_PARAMETER") context: Context) : super()

    private var timestatsEnabled = false
    private var lastFlipCounter = -1L
    private var lastFlipAtMs = 0L
    private val telemetry = HardwareTelemetry()
    private var systemPackagesCache: Set<String>? = null
    private var systemPackagesCachedAt = 0L
    private var launcherPackageCache: String? = null
    private var launcherPackageCachedAt = 0L

    override fun getPrivilegedUid(): Int = Process.myUid()

    override fun applyPersistence(): Boolean {
        val commands = listOf(
            "settings put global adb_allowed_connection_time 0",
            "dumpsys deviceidle whitelist +$APP_PACKAGE",
            "cmd appops set $APP_PACKAGE RUN_IN_BACKGROUND allow",
            "cmd appops set $APP_PACKAGE RUN_ANY_IN_BACKGROUND allow",
            "device_config put activity_manager max_phantom_processes 2147483647",
            "setprop debug.graphics.game_default_frame_rate.disabled true"
        )
        var applied = true
        for (command in commands) {
            val ok = runCatching { runShell(command, PERSISTENCE_TIMEOUT_SECONDS).ok }.getOrDefault(false)
            if (!ok) {
                applied = false
                Log.w(TAG, "persistence command unavailable: $command")
            }
        }
        runCatching {
            runShell("cmd appops set $APP_PACKAGE SYSTEM_ALERT_WINDOW allow", SETTINGS_TIMEOUT_SECONDS)
        }
        runCatching {
            cleanupLegacyAccessibilityService(APP_PACKAGE)
        }
        Log.i(TAG, "persistence settings applied=$applied")
        return applied
    }

    override fun grantSilentCapture(targetUid: Int, packageName: String): Bundle {
        val result = Bundle()
        if (!isValidPackage(packageName) || targetUid <= 0) {
            result.putBoolean(KEY_OK, false)
            result.putString(KEY_ERROR, "invalid_target")
            return result
        }
        val overlayPermissions = applyOverlayPermissions(packageName)
        if (!overlayPermissions) {
            cleanupLegacyAccessibilityService(packageName)
            runCatching { applyPersistence() }
            result.putBoolean(KEY_OK, true)
            result.putString(KEY_ERROR, "consent_required")
            Log.w(TAG, "silent capture blocked by firmware app ops; falling back to user consent package=$packageName")
            return result
        }
        cleanupLegacyAccessibilityService(packageName)
        runCatching { applyPersistence() }
        val binder = runCatching { createProjectionBinder(targetUid, packageName) }
            .onFailure { error -> Log.w(TAG, "direct projection unavailable: ${error.message}") }
            .getOrNull()
        if (binder != null) {
            result.putBinder(KEY_PROJECTION, binder)
        }
        result.putBoolean(KEY_OK, true)
        result.putString(KEY_ERROR, "")
        Log.i(TAG, "silent capture granted package=$packageName uid=$targetUid direct=${binder != null}")
        return result
    }

    private fun createProjectionBinder(targetUid: Int, packageName: String): IBinder {
        exemptHiddenApis()
        val manager = projectionManager()
        val method = manager.javaClass.methods.firstOrNull { candidate ->
            candidate.name == "createProjection" &&
                candidate.parameterTypes.count { it == Int::class.javaPrimitiveType } >= 2 &&
                candidate.parameterTypes.any { it == String::class.java }
        }
        if (method == null) {
            val available = manager.javaClass.methods
                .filter { it.name == "createProjection" }
                .joinToString { candidate ->
                    candidate.parameterTypes.joinToString(",") { it.simpleName }
                }
            throw NoSuchMethodException("createProjection($available)")
        }
        val projection = method.invoke(
            manager,
            *projectionArguments(method.parameterTypes, targetUid, packageName)
        )
        return (projection as IInterface).asBinder()
    }

    private fun projectionArguments(
        types: Array<Class<*>>,
        targetUid: Int,
        packageName: String
    ): Array<Any?> {
        var integers = 0
        return types.map { type ->
            when {
                type == Int::class.javaPrimitiveType -> {
                    val value = if (integers == 0) targetUid else TYPE_SCREEN_CAPTURE
                    integers += 1
                    value
                }
                type == Boolean::class.javaPrimitiveType -> true
                type == String::class.java -> packageName
                type == android.os.UserHandle::class.java -> Process.myUserHandle()
                type.isPrimitive -> 0
                else -> null
            }
        }.toTypedArray()
    }

    override fun applySkipScreenshot(extras: Bundle?): Boolean {
        val controls = mutableListOf<SurfaceControl>()
        extras?.getParcelable<SurfaceControl>(KEY_SURFACE_CONTROL)?.let { controls += it }
        extras?.getParcelableArrayList<SurfaceControl>(KEY_SURFACE_CONTROLS)?.let { controls += it }
        if (controls.isEmpty()) {
            return false
        }
        return runCatching {
            exemptHiddenApis()
            val transactionClass = Class.forName("android.view.SurfaceControl\$Transaction")
            val transaction = transactionClass.getConstructor().newInstance()
            val skipMethod = findTransactionMethod(transactionClass, "setSkipScreenshot")
            val trustedMethod = findTransactionMethod(transactionClass, "setTrustedOverlay")
            if (skipMethod == null) {
                DeviceCapabilities.markExclusion(
                    "unavailable",
                    trustedMethod?.let { describeMethod(it) } ?: "unavailable"
                )
                Log.w(TAG, "overlay exclusion path=unavailable skip=true trusted=${trustedMethod != null}")
                return false
            }
            val applyArr = extras?.containsKey(KEY_HIGH_FRAME_RATE) == true
            val highFrameRate = extras?.getBoolean(KEY_HIGH_FRAME_RATE, false) == true
            val forceOpaque = extras?.getBoolean(KEY_FORCE_OPAQUE_ALPHA, false) == true
            val alphaMethod = if (forceOpaque && trustedMethod != null) {
                transactionClass.methods.firstOrNull { method ->
                    method.name == "setAlpha" &&
                        method.parameterTypes.size == 2 &&
                        method.parameterTypes[0] == SurfaceControl::class.java &&
                        method.parameterTypes[1] == Float::class.javaPrimitiveType
                }
            } else {
                null
            }
            var opaqueApplied = false
            var arrApplied = false
            val categoryMethod = if (applyArr) {
                transactionClass.methods.firstOrNull { method ->
                    method.name == "setFrameRateCategory" &&
                        method.parameterTypes.size == 3 &&
                        method.parameterTypes[0] == SurfaceControl::class.java &&
                        method.parameterTypes[1] == Int::class.javaPrimitiveType &&
                        method.parameterTypes[2] == Boolean::class.javaPrimitiveType
                }
            } else {
                null
            }
            val strategyMethod = if (applyArr && highFrameRate) {
                transactionClass.methods.firstOrNull { method ->
                    method.name == "setFrameRateSelectionStrategy" &&
                        method.parameterTypes.size == 2 &&
                        method.parameterTypes[0] == SurfaceControl::class.java &&
                        method.parameterTypes[1] == Int::class.javaPrimitiveType
                }
            } else {
                null
            }
            controls.forEach { control ->
                skipMethod.invoke(transaction, control, true)
                trustedMethod?.invoke(transaction, control, true)
                if (alphaMethod != null) {
                    val ok = runCatching {
                        alphaMethod.invoke(transaction, control, 1.0f)
                    }.isSuccess
                    if (ok) {
                        opaqueApplied = true
                    }
                }
                if (categoryMethod != null) {
                    val category = resolveFrameRateCategory(highFrameRate)
                    val ok = runCatching {
                        categoryMethod.invoke(transaction, control, category, false)
                    }.isSuccess
                    if (ok) {
                        arrApplied = true
                    }
                }
                if (strategyMethod != null) {
                    val strategy = resolveSelectionStrategyOverride()
                    val ok = runCatching {
                        strategyMethod.invoke(transaction, control, strategy)
                    }.isSuccess
                    if (ok) {
                        arrApplied = true
                    }
                }
            }
            transactionClass.getMethod("apply").invoke(transaction)
            val skipPath = describeMethod(skipMethod)
            val trustedPath = trustedMethod?.let { describeMethod(it) } ?: "unavailable"
            DeviceCapabilities.markExclusion(skipPath, trustedPath)
            Log.i(TAG, "overlay exclusion path=$skipPath trustedPath=$trustedPath layers=${controls.size} arrHigh=$highFrameRate arrApplied=$arrApplied opaque=$opaqueApplied")
            true
        }.onFailure { error ->
            Log.e(TAG, "overlay exclusion failed", error)
        }.getOrDefault(false)
    }

    private fun findTransactionMethod(transactionClass: Class<*>, name: String): java.lang.reflect.Method? {
        val methods = transactionClass.methods
        val exact = methods.firstOrNull { method ->
            method.name == name &&
                method.parameterTypes.size == 2 &&
                method.parameterTypes[0] == SurfaceControl::class.java &&
                method.parameterTypes[1] == Boolean::class.javaPrimitiveType
        }
        if (exact != null) {
            return exact
        }
        val hint = if (name == "setTrustedOverlay") "TrustedOverlay" else "SkipScreenshot"
        return methods.firstOrNull { method ->
            method.name.equals(name, ignoreCase = true) &&
                method.parameterTypes.size == 2 &&
                method.parameterTypes[0] == SurfaceControl::class.java
        } ?: methods.firstOrNull { method ->
            method.name.contains(hint, ignoreCase = true) &&
                method.parameterTypes.isNotEmpty() &&
                method.parameterTypes[0] == SurfaceControl::class.java
        }
    }

    private fun resolveFrameRateCategory(high: Boolean): Int {
        val fieldName = if (high) "FRAME_RATE_CATEGORY_HIGH" else "FRAME_RATE_CATEGORY_DEFAULT"
        val fallback = if (high) 5 else 0
        return runCatching {
            Class.forName("android.view.Surface").getField(fieldName).getInt(null)
        }.getOrDefault(fallback)
    }

    private fun resolveSelectionStrategyOverride(): Int =
        runCatching {
            SurfaceControl::class.java
                .getField("FRAME_RATE_SELECTION_STRATEGY_OVERRIDE_CHILDREN")
                .getInt(null)
        }.getOrDefault(1)

    private fun describeMethod(method: java.lang.reflect.Method): String {
        val types = method.parameterTypes.joinToString(",") { it.simpleName }
        return "${method.name}($types)"
    }

    override fun queryForegroundPackage(): String = guard {
        val windowDump = runShell("dumpsys window", DUMPSYS_TIMEOUT_SECONDS)
        val activityDump = if (windowDump.ok) {
            ShellResult(0, "")
        } else {
            runShell("dumpsys activity activities", DUMPSYS_TIMEOUT_SECONDS)
        }
        val source = when {
            windowDump.ok -> windowDump.output
            activityDump.ok -> activityDump.output
            else -> ""
        }
        if (source.isBlank()) {
            return@guard PrivilegedPayload.build(
                "ok" to 0,
                "uid" to Process.myUid(),
                "package" to "",
                "shade" to 0,
                "error" to "dumpsys_failed"
            )
        }
        val lines = source.lines()
        val displayStart = lines.indexOfFirst { it.contains("mDisplayId=0") }
        val primaryLines = if (displayStart >= 0) lines.drop(displayStart) else lines
        var focusPackage = ""
        var focusLine = ""
        for (marker in listOf("mCurrentFocus", "mFocusedApp")) {
            for (line in primaryLines) {
                if (!line.contains(marker)) continue
                val candidate = COMPONENT_PATTERN.find(line)?.groupValues?.get(1).orEmpty()
                val lower = line.lowercase(Locale.US)
                if (isValidPackage(candidate) && candidate != "android") {
                    focusPackage = candidate
                    focusLine = line
                    break
                }
                if (SHADE_KEYWORDS.any { lower.contains(it) }) {
                    focusLine = line
                    break
                }
            }
            if (focusLine.isNotEmpty()) break
        }
        val focusLower = focusLine.lowercase(Locale.US)
        val shadeVisible = parseNotificationShadeVisible(lines)
        val focusShadeWindow = SHADE_KEYWORDS.any { focusLower.contains(it) } || shadeVisible
        val focusSystem = focusShadeWindow || focusPackage == "com.android.systemui" ||
            isPermissionPackage(focusPackage)
        var foreground = if (focusPackage.isNotEmpty()) focusPackage else ""
        if (!isValidPackage(foreground) || foreground == "android") {
            for (marker in listOf("topResumedActivity", "ResumedActivity")) {
                val line = primaryLines.firstOrNull { it.contains(marker) } ?: continue
                val candidate = COMPONENT_PATTERN.find(line)?.groupValues?.get(1).orEmpty()
                if (isValidPackage(candidate) && candidate != "android") {
                    foreground = candidate
                    break
                }
            }
        }
        if (foreground.isEmpty() && activityDump.ok) {
            val resumed = activityDump.output.lineSequence().firstOrNull { line ->
                line.contains("ResumedActivity") || line.contains("mResumedActivity")
            }
            foreground = resumed?.let { line ->
                COMPONENT_PATTERN.find(line)?.groupValues?.get(1).orEmpty()
            }.orEmpty()
        }
        if (focusShadeWindow) {
            foreground = "com.android.systemui"
        } else if (focusSystem) {
            foreground = focusPackage
        }
        PrivilegedPayload.build(
            "ok" to booleanInt(foreground.isNotEmpty()),
            "uid" to Process.myUid(),
            "package" to foreground,
            "shade" to booleanInt(focusSystem || shadeVisible),
            "error" to ""
        )
    }

    override fun querySurfaceFlingerFps(packageName: String): String = guard {
        if (!isValidPackage(packageName)) {
            return@guard PrivilegedPayload.build(
                "ok" to 0,
                "fps" to "0",
                "source" to "none",
                "error" to "invalid_package"
            )
        }
        if (!timestatsEnabled) {
            timestatsEnabled = runShell(
                "dumpsys SurfaceFlinger --timestats -enable",
                DUMPSYS_TIMEOUT_SECONDS
            ).ok
        }
        val dump = runShell(
            "dumpsys SurfaceFlinger --timestats -dump -clear",
            DUMPSYS_TIMEOUT_SECONDS
        )
        val timestatsFps = if (dump.ok) parseTimestatsFps(dump.output, packageName) else 0f
        val pageFlip = if (timestatsFps > 0.5f) 0f else pageFlipFps()
        val fps = if (timestatsFps > 0.5f) timestatsFps else pageFlip
        val source = when {
            timestatsFps > 0.5f -> "timestats"
            pageFlip > 0f -> "pageflip"
            else -> "none"
        }
        PrivilegedPayload.build(
            "ok" to booleanInt(fps > 0f),
            "uid" to Process.myUid(),
            "package" to packageName,
            "fps" to String.format(Locale.US, "%.2f", fps),
            "source" to source,
            "error" to ""
        )
    }

    override fun readSystemMetrics(): String = guard {
        val snapshot = telemetry.snapshot()
        val totalKb = snapshot.ramTotalKb
        val usedKb = (totalKb - snapshot.ramAvailableKb).coerceAtLeast(0L)
        val ramPct = if (totalKb > 0L) usedKb * 100.0 / totalKb else 0.0
        PrivilegedPayload.build(
            "ok" to 1,
            "cpu" to formatDecimal(snapshot.cpuPct.toDouble()),
            "ramPct" to formatDecimal(ramPct),
            "ramUsedMb" to (usedKb / 1024L),
            "ramTotalMb" to (totalKb / 1024L),
            "gpu" to (if (snapshot.gpuPct >= 0f) formatDecimal(snapshot.gpuPct.toDouble()) else "--"),
            "gpuNode" to telemetry.gpuNodeName,
            "temp" to (if (snapshot.tempC >= 0f) formatDecimal(snapshot.tempC.toDouble()) else "--"),
            "tempNode" to telemetry.tempNodeName,
            "power" to (if (snapshot.powerW >= 0f) formatDecimal(snapshot.powerW.toDouble()) else "--"),
            "powerNode" to telemetry.powerNodeName
        )
    }

    override fun queryDeviceCapabilities(): String = guard {
        val payload = DeviceCapabilities.capabilityPayload()
        val snapshot = telemetry.snapshot()
        val entries = ArrayList<Pair<String, Any?>>()
        payload.forEach { entries += it.key to it.value }
        entries += "gpuNode" to telemetry.gpuNodeName
        entries += "gpuLive" to (if (snapshot.gpuPct >= 0f) formatDecimal(snapshot.gpuPct.toDouble()) else "--")
        entries += "tempNode" to telemetry.tempNodeName
        entries += "tempLive" to (if (snapshot.tempC >= 0f) formatDecimal(snapshot.tempC.toDouble()) else "--")
        entries += "powerNode" to telemetry.powerNodeName
        entries += "powerLive" to (if (snapshot.powerW >= 0f) formatDecimal(snapshot.powerW.toDouble()) else "--")
        PrivilegedPayload.build(*entries.toTypedArray())
    }

    override fun launchPackage(packageName: String): String = guard {
        if (!isValidPackage(packageName)) {
            return@guard PrivilegedPayload.build(
                "ok" to 0,
                "method" to "none",
                "error" to "invalid_package"
            )
        }
        val resolved = runCatching {
            runShell(
                "cmd package resolve-activity --brief --user 0 $packageName",
                SETTINGS_TIMEOUT_SECONDS
            )
        }.getOrNull()
        val component = resolved?.takeIf { it.ok }?.let { parseResolvedComponent(it.output, packageName) }
        if (component != null) {
            val started = runCatching {
                runShell(
                    "am start --user 0 -a android.intent.action.MAIN -c android.intent.category.LAUNCHER -n $component",
                    SETTINGS_TIMEOUT_SECONDS
                )
            }.getOrNull()
            if (started != null && started.ok && !started.output.contains("Error:", ignoreCase = true)) {
                return@guard PrivilegedPayload.build(
                    "ok" to 1,
                    "method" to "am_start",
                    "error" to ""
                )
            }
        }
        val monkey = runCatching {
            runShell(
                "monkey -p $packageName -c android.intent.category.LAUNCHER 1",
                SETTINGS_TIMEOUT_SECONDS
            )
        }.getOrNull()
        val ok = monkey != null && monkey.ok && !monkey.output.contains("No activities found", ignoreCase = true)
        PrivilegedPayload.build(
            "ok" to booleanInt(ok),
            "method" to if (ok) "monkey" else "none",
            "error" to if (ok) "" else "launch_failed"
        )
    }

    override fun queryActiveProjectionPackage(): String = guard {
        val result = runShell("dumpsys media_projection", SETTINGS_TIMEOUT_SECONDS)
        val pkg = if (result.ok) parseActiveProjectionPackage(result.output) else ""
        PrivilegedPayload.build(
            "ok" to booleanInt(result.ok),
            "package" to pkg
        )
    }

    override fun shutdownForUpgrade() {
        Log.i(TAG, "privileged daemon shutting down for upgrade")
        Thread({
            runCatching { Thread.sleep(120L) }
            kotlin.system.exitProcess(0)
        }, "frameforge-upgrade-exit").apply {
            isDaemon = true
            start()
        }
    }

    override fun setPackageHidden(packageName: String, hidden: Boolean): String = guard {
        if (!isValidPackage(packageName) || isProtectedPackage(packageName)) {
            return@guard PrivilegedPayload.build(
                "ok" to 0,
                "package" to packageName,
                "hidden" to booleanInt(hidden),
                "error" to "protected_package",
                "message" to "protected_package"
            )
        }
        var usedMethod = "none"
        var succeeded = false
        if (hidden) {
            if (isPackageDisabled(packageName) || isPackageHiddenUsingHide(packageName)) {
                succeeded = true
                usedMethod = if (isPackageDisabled(packageName)) "pm_disable_user" else "pm_hide"
            }
            if (!succeeded) {
                val disableOk = runCatching {
                    runShell("pm disable-user --user 0 $packageName", SETTINGS_TIMEOUT_SECONDS).ok
                }.getOrDefault(false)
                if (disableOk && isPackageDisabled(packageName)) {
                    succeeded = true
                    usedMethod = "pm_disable_user"
                }
            }
            if (!succeeded) {
                val hideOk = runCatching {
                    runShell("pm hide $packageName", SETTINGS_TIMEOUT_SECONDS).ok
                }.getOrDefault(false)
                if (hideOk && isPackageHiddenUsingHide(packageName)) {
                    succeeded = true
                    usedMethod = "pm_hide"
                }
            }
        } else {
            val enableOk = runCatching {
                runShell("pm enable --user 0 $packageName", SETTINGS_TIMEOUT_SECONDS).ok
            }.getOrDefault(false)
            val unhideOk = runCatching {
                runShell("pm unhide $packageName", SETTINGS_TIMEOUT_SECONDS).ok
            }.getOrDefault(false)
            succeeded = (enableOk || unhideOk) && !isPackageDisabled(packageName) && !isPackageHiddenUsingHide(packageName)
            usedMethod = if (enableOk) "pm_enable_user" else "pm_unhide"
        }
        if (succeeded && hidden) {
            DeviceCapabilities.markLauncherHide(usedMethod)
        }
        val error = if (succeeded) "" else "hide_blocked"
        val message = if (succeeded) {
            ""
        } else {
            "Launcher change blocked by firmware policy. Enable USB debugging (Security settings) or disable MIUI optimization."
        }
        Log.i(TAG, "launcher hide package=$packageName hidden=$hidden ok=$succeeded method=$usedMethod")
        PrivilegedPayload.build(
            "ok" to booleanInt(succeeded),
            "package" to packageName,
            "hidden" to booleanInt(hidden),
            "disabled" to booleanInt(isPackageDisabled(packageName)),
            "method" to usedMethod,
            "error" to error,
            "message" to message
        )
    }

    private fun isPackageDisabled(packageName: String): Boolean =
        runCatching {
            runShell("pm list packages -d", SETTINGS_TIMEOUT_SECONDS).output
                .lineSequence()
                .any { it.trim() == "package:$packageName" }
        }.getOrDefault(false)

    private fun isPackageHiddenUsingHide(packageName: String): Boolean = runCatching {
        val all = runShell("pm list packages -u", SETTINGS_TIMEOUT_SECONDS).output
            .lineSequence()
            .any { it.trim() == "package:$packageName" }
        val visible = runShell("pm list packages", SETTINGS_TIMEOUT_SECONDS).output
            .lineSequence()
            .any { it.trim() == "package:$packageName" }
        val disabled = isPackageDisabled(packageName)
        (all || disabled) && !visible
    }.getOrDefault(false)

    override fun captureSystemSnapshot(): String = guard {
        val profile = RefreshRateController.detectProfile()
        val exec: (String) -> String? = { command ->
            runShell(command, SETTINGS_TIMEOUT_SECONDS).takeIf { it.ok }?.output
        }
        val keys = RefreshRateController.captureKeys(exec, profile)
        PrivilegedPayload.build(
            "ok" to 1,
            "minRefresh" to keys["system/min_refresh_rate"].orEmpty().ifBlank { "null" },
            "peakRefresh" to keys["system/peak_refresh_rate"].orEmpty().ifBlank { "null" },
            "userRefresh" to keys["system/user_refresh_rate"].orEmpty().ifBlank { "null" },
            "miuiRefresh" to keys["secure/miui_refresh_rate"].orEmpty().ifBlank { "null" },
            "refreshMode" to keys["secure/refresh_rate_mode"].orEmpty().ifBlank { "null" },
            "oplusRefresh" to keys["secure/oplus_customize_screen_refresh_rate"].orEmpty().ifBlank { "null" },
            "vivoSysRefresh" to keys["system/vivo_screen_refresh_rate_mode"].orEmpty().ifBlank { "null" },
            "vivoSecRefresh" to keys["secure/vivo_screen_refresh_rate_mode"].orEmpty().ifBlank { "null" },
            "honorRefresh" to keys["secure/hw_screen_refresh_rate"].orEmpty().ifBlank { "null" },
            "tranRefresh" to keys["system/tran_refresh_mode"].orEmpty().ifBlank { "null" },
            "userPrefMode" to RefreshRateController.parseUserPreferredMode(exec("cmd display get-user-preferred-display-mode 0")),
            "matchContentPref" to RefreshRateController.parseMatchContentPref(exec("cmd display get-match-content-frame-rate-pref")),
            "brightnessMode" to settingsGet("system", "screen_brightness_mode"),
            "brightness" to settingsGet("system", "screen_brightness"),
            "zenMode" to settingsGet("global", "zen_mode"),
            "headsUp" to settingsGet("global", "heads_up_notifications_enabled")
        )
    }

    override fun applySystemOverrides(
        minRefresh: String,
        peakRefresh: String,
        dndOn: Int,
        headsUpOff: Int,
        brightnessLock: Int
    ): String = guard {
        val applied = ArrayList<String>()
        val warnings = ArrayList<String>()
        val exec: (String) -> String? = { command ->
            runShell(command, SETTINGS_TIMEOUT_SECONDS).takeIf { it.ok }?.output
        }
        var refreshMessage = ""
        var reachedHz = 0
        val profile = RefreshRateController.detectProfile()
        if (minRefresh != "KEEP" && minRefresh.isNotBlank()) {
            val hz = minRefresh.toIntOrNull()
            if (hz != null && hz > 0) {
                runShell("setprop debug.graphics.game_default_frame_rate.disabled true", SETTINGS_TIMEOUT_SECONDS)
                val result = RefreshRateController.applyLock(exec, profile, hz)
                reachedHz = result.reachedHz ?: 0
                refreshMessage = result.message
                if (result.applied) {
                    applied += "refresh"
                } else {
                    warnings += "refresh_${result.message}"
                }
                Log.i(
                    TAG,
                    "refresh lock oem=${profile.oem} request=$hz reached=${result.reachedHz} route=${result.route.joinToString("+") { it.id }} message=${result.message}"
                )
            }
        }
        if (dndOn != 0) {
            var ok = runCatching {
                runShell("cmd notification set_dnd priority", SETTINGS_TIMEOUT_SECONDS).ok
            }.getOrDefault(false)
            var method = "cmd_notification_set_dnd"
            if (!ok) {
                ok = runCatching {
                    runShell("settings put global zen_mode 1", SETTINGS_TIMEOUT_SECONDS).ok
                }.getOrDefault(false)
                method = "settings_global_zen_mode"
            }
            if (ok) {
                applied += "dnd"
                DeviceCapabilities.markDnd(method)
            } else {
                warnings += "dnd_blocked"
            }
        }
        if (headsUpOff != 0) {
            val ok = runCatching {
                runShell("settings put global heads_up_notifications_enabled 0", SETTINGS_TIMEOUT_SECONDS).ok
            }.getOrDefault(false)
            if (ok) {
                applied += "headsUp"
            } else {
                warnings += "heads_up_blocked"
            }
        }
        if (brightnessLock != 0) {
            val ok = runCatching {
                runShell("settings put system screen_brightness_mode 0", SETTINGS_TIMEOUT_SECONDS).ok
            }.getOrDefault(false)
            if (ok) {
                applied += "brightness"
            } else {
                warnings += "brightness_blocked"
            }
        }
        val message = if (warnings.isEmpty()) "" else warnings.joinToString("+")
        Log.i(
            TAG,
            "system overrides min=$minRefresh peak=$peakRefresh dnd=$dndOn headsUpOff=$headsUpOff brightness=$brightnessLock applied=${applied.joinToString(",")} reachedHz=$reachedHz refreshMsg=$refreshMessage warnings=$message"
        )
        PrivilegedPayload.build(
            "ok" to 1,
            "applied" to applied.joinToString(",").ifBlank { "none" },
            "reachedHz" to reachedHz,
            "route" to RefreshRateController.verifiedRoute.replace(",", "+"),
            "message" to message
        )
    }

    override fun restoreSystemSnapshot(payload: String): String = guard {
        val values = PrivilegedPayload.parse(payload)
        val exec: (String) -> String? = { command ->
            runShell(command, SETTINGS_TIMEOUT_SECONDS).takeIf { it.ok }?.output
        }
        RefreshRateController.restoreKey(exec, "system", "min_refresh_rate", values["minRefresh"].orEmpty())
        RefreshRateController.restoreKey(exec, "system", "peak_refresh_rate", values["peakRefresh"].orEmpty())
        RefreshRateController.restoreKey(exec, "system", "user_refresh_rate", values["userRefresh"].orEmpty())
        RefreshRateController.restoreKey(exec, "secure", "miui_refresh_rate", values["miuiRefresh"].orEmpty())
        RefreshRateController.restoreKey(exec, "secure", "refresh_rate_mode", values["refreshMode"].orEmpty())
        if (values.containsKey("oplusRefresh")) {
            RefreshRateController.restoreKey(exec, "secure", "oplus_customize_screen_refresh_rate", values["oplusRefresh"].orEmpty())
        }
        if (values.containsKey("vivoSysRefresh")) {
            RefreshRateController.restoreKey(exec, "system", "vivo_screen_refresh_rate_mode", values["vivoSysRefresh"].orEmpty())
        }
        if (values.containsKey("vivoSecRefresh")) {
            RefreshRateController.restoreKey(exec, "secure", "vivo_screen_refresh_rate_mode", values["vivoSecRefresh"].orEmpty())
        }
        if (values.containsKey("honorRefresh")) {
            RefreshRateController.restoreKey(exec, "secure", "hw_screen_refresh_rate", values["honorRefresh"].orEmpty())
        }
        if (values.containsKey("tranRefresh")) {
            RefreshRateController.restoreKey(exec, "system", "tran_refresh_mode", values["tranRefresh"].orEmpty())
        }
        if (values.containsKey("userPrefMode")) {
            RefreshRateController.restoreUserPreferredMode(exec, values["userPrefMode"].orEmpty())
        }
        if (values.containsKey("matchContentPref")) {
            RefreshRateController.restoreMatchContentPref(exec, values["matchContentPref"].orEmpty())
        }
        val brightnessMode = values["brightnessMode"].orEmpty()
        val brightness = values["brightness"].orEmpty()
        val zen = values["zenMode"].orEmpty()
        val headsUp = values["headsUp"].orEmpty()
        restoreSetting("system", "screen_brightness_mode", brightnessMode)
        restoreSetting("system", "screen_brightness", brightness)
        when (zen) {
            "", "null" -> Unit
            "0" -> {
                runShell("cmd notification set_dnd off", SETTINGS_TIMEOUT_SECONDS)
                runShell("settings put global zen_mode 0", SETTINGS_TIMEOUT_SECONDS)
            }
            "1" -> runShell("cmd notification set_dnd priority", SETTINGS_TIMEOUT_SECONDS)
            else -> runShell("settings put global zen_mode $zen", SETTINGS_TIMEOUT_SECONDS)
        }
        restoreSetting("global", "heads_up_notifications_enabled", headsUp)
        Log.i(
            TAG,
            "system snapshot restored min=${values["minRefresh"]} peak=${values["peakRefresh"]} user=${values["userRefresh"]} miui=${values["miuiRefresh"]} mode=${values["refreshMode"]} brightnessMode=$brightnessMode brightness=$brightness zen=$zen headsUp=$headsUp"
        )
        PrivilegedPayload.build("ok" to 1)
    }

    private fun settingsGet(namespace: String, key: String): String =
        runShell("settings get $namespace $key", SETTINGS_TIMEOUT_SECONDS).output.trim().ifBlank { "null" }

    private fun restoreSetting(namespace: String, key: String, value: String) {
        if (value.isBlank() || value == "null") {
            runShell("settings delete $namespace $key", SETTINGS_TIMEOUT_SECONDS)
        } else {
            runShell("settings put $namespace $key $value", SETTINGS_TIMEOUT_SECONDS)
        }
    }

    private fun isProtectedPackage(packageName: String): Boolean {
        if (packageName == "dev.obsidian.frameforge") {
            return true
        }
        if (packageName in CRITICAL_PACKAGES) {
            return true
        }
        if (packageName.endsWith("permissioncontroller")) {
            return true
        }
        if (packageName in systemPackages()) {
            return true
        }
        if (packageName in inputMethodPackages()) {
            return true
        }
        return packageName == defaultLauncherPackage()
    }

    private fun systemPackages(): Set<String> {
        val now = SystemClock.elapsedRealtime()
        val cached = systemPackagesCache
        if (cached != null && now - systemPackagesCachedAt < PACKAGE_CACHE_TTL_MILLIS) {
            return cached
        }
        val output = runShell("pm list packages -s", SETTINGS_TIMEOUT_SECONDS).output
        val packages = output.lineSequence()
            .map { it.trim().removePrefix("package:") }
            .filter { it.isNotBlank() }
            .toSet()
        systemPackagesCache = packages
        systemPackagesCachedAt = now
        return packages
    }

    private fun inputMethodPackages(): Set<String> {
        val default = settingsGet("secure", "default_input_method")
        val enabled = settingsGet("secure", "enabled_input_methods")
        val packages = HashSet<String>()
        listOf(default, enabled).forEach { raw ->
            raw.split(':', ';').forEach { component ->
                val pkg = component.substringBefore('/').trim()
                if (pkg.isNotBlank() && pkg != "null") {
                    packages += pkg
                }
            }
        }
        return packages
    }

    private fun defaultLauncherPackage(): String {
        val now = SystemClock.elapsedRealtime()
        val cached = launcherPackageCache
        if (cached != null && now - launcherPackageCachedAt < PACKAGE_CACHE_TTL_MILLIS) {
            return cached
        }
        val output = runShell(
            "cmd package resolve-activity --brief -a android.intent.action.MAIN -c android.intent.category.HOME",
            SETTINGS_TIMEOUT_SECONDS
        ).output
        val pkg = COMPONENT_PATTERN.find(output)?.groupValues?.get(1).orEmpty()
        launcherPackageCache = pkg
        launcherPackageCachedAt = now
        return pkg
    }

    override fun executeDeepBoost(packagesCsv: String, protectedCsv: String): Bundle {
        val result = Bundle()
        val startedAt = SystemClock.elapsedRealtime()
        val targets = packagesCsv.split(',')
            .map { it.trim() }
            .filter {
                isValidPackage(it) &&
                    it != "dev.obsidian.frameforge" &&
                    it !in CRITICAL_PACKAGES
            }
            .distinct()
        val protectedPackages = protectedCsv.split(',')
            .map { it.trim() }
            .filter { isValidPackage(it) && it !in targets }
            .toSet() + "dev.obsidian.frameforge"
        val ramBeforeMb = readMemAvailableMb()
        val runningBefore = runningPackagesDirect()
        val targetsRunningBefore = targets.count { it in runningBefore }
        val protectedRunning = protectedPackages.count {
            it in runningBefore && it != "dev.obsidian.frameforge"
        }
        var forceStopOk = 0
        targets.forEach { packageName ->
            if (runShell("am force-stop $packageName", BOOST_TIMEOUT_SECONDS).ok) {
                forceStopOk += 1
            }
        }
        val killAllOk: Boolean
        val trimMemoryOk: Boolean
        val protectedSkip = protectedRunning > 0
        if (protectedSkip) {
            killAllOk = false
            trimMemoryOk = false
            Log.i(TAG, "deep boost skipping kill-all and send-trim-memory to protect unchecked apps=$protectedRunning")
        } else {
            killAllOk = runShell("am kill-all", BOOST_TIMEOUT_SECONDS).ok
            trimMemoryOk = runShell("am send-trim-memory --user all RUNNING_LOW", BOOST_TIMEOUT_SECONDS).ok
        }
        val freeBefore = dataAvailableBytes()
        val trimCachesOk = runShell("pm trim-caches 9999999999", TRIM_TIMEOUT_SECONDS).ok
        val freeAfter = dataAvailableBytes()
        runCatching { Thread.sleep(RECLAMATION_WAIT_MILLIS) }
        val ramAfterMb = readMemAvailableMb()
        val runningAfter = runningPackagesDirect()
        val appsStopped = targets.count { it in runningBefore && it !in runningAfter }
        val cacheFreedMb = if (freeBefore > 0L && freeAfter > freeBefore) {
            (freeAfter - freeBefore) / MEGABYTE
        } else {
            0L
        }
        val ramFreedMb = (ramAfterMb - ramBeforeMb).coerceAtLeast(0L)
        val durationMs = SystemClock.elapsedRealtime() - startedAt
        result.putInt("appsStopped", appsStopped)
        result.putLong("ramBeforeMb", ramBeforeMb)
        result.putLong("ramAfterMb", ramAfterMb)
        result.putLong("ramFreedMb", ramFreedMb)
        result.putLong("cacheFreedMb", cacheFreedMb)
        result.putLong("durationMs", durationMs)
        result.putInt("targets", targets.size)
        result.putInt("targetsRunningBefore", targetsRunningBefore)
        result.putInt("forceStopOk", forceStopOk)
        result.putInt("protectedRunning", protectedRunning)
        result.putBoolean("killAllOk", killAllOk)
        result.putBoolean("trimMemoryOk", trimMemoryOk)
        result.putBoolean("trimCachesOk", trimCachesOk)
        Log.i(
            TAG,
            "deep boost targets=${targets.size} targetsRunningBefore=$targetsRunningBefore appsStopped=$appsStopped " +
                "forceStopOk=$forceStopOk protectedRunning=$protectedRunning killAllOk=$killAllOk trimMemoryOk=$trimMemoryOk " +
                "ramBeforeMb=$ramBeforeMb ramAfterMb=$ramAfterMb ramFreedMb=$ramFreedMb " +
                "cacheFreedMb=$cacheFreedMb durationMs=$durationMs trimCachesOk=$trimCachesOk"
        )
        return result
    }

    override fun queryRunningPackages(): String = guard {
        val packages = runningPackagesDirect().sorted().joinToString(",")
        PrivilegedPayload.build(
            "ok" to 1,
            "uid" to Process.myUid(),
            "packages" to packages
        )
    }

    private fun readMemAvailableMb(): Long {
        val snapshot = telemetry.snapshot()
        return snapshot.ramAvailableKb / 1024L
    }

    private fun runningPackagesDirect(): Set<String> {
        val packages = HashSet<String>()
        val entries = runCatching { File("/proc").listFiles() }.getOrNull().orEmpty()
        for (entry in entries) {
            if (!entry.isDirectory || entry.name.toIntOrNull() == null) {
                continue
            }
            val pid = entry.name
            val raw = runCatching {
                File("/proc/$pid/cmdline").readBytes()
            }.getOrNull() ?: continue
            if (raw.isEmpty()) {
                continue
            }
            val length = raw.indexOf(0.toByte()).let { if (it < 0) raw.size else it }
            if (length <= 0) {
                continue
            }
            val name = String(raw, 0, length)
            val packageName = name.substringBefore(':')
            if (isValidPackage(packageName)) {
                packages.add(packageName)
            }
        }
        return packages
    }

    private fun dataAvailableBytes(): Long = runCatching {
        StatFs("/data").availableBytes
    }.getOrDefault(-1L)

    private fun formatDecimal(value: Double): String =
        String.format(Locale.US, "%.1f", value)

    private fun projectionManager(): Any {
        val serviceManager = Class.forName("android.os.ServiceManager")
        val binder = serviceManager
            .getMethod("getService", String::class.java)
            .invoke(null, MEDIA_PROJECTION_SERVICE) as IBinder
        val stub = Class.forName("android.media.projection.IMediaProjectionManager\$Stub")
        return stub.getMethod("asInterface", IBinder::class.java).invoke(null, binder)
            ?: throw IllegalStateException("media projection manager unavailable")
    }

    private fun cleanupLegacyAccessibilityService(packageName: String) {
        val current = runShell(
            "settings get secure enabled_accessibility_services",
            SETTINGS_TIMEOUT_SECONDS
        ).output.trim()
        if (current.isEmpty() || current == "null") {
            return
        }
        val existing = current.split(':').filter { it.isNotBlank() }
        val prefix = "$packageName/".lowercase(Locale.US)
        val filtered = existing.filterNot { entry ->
            entry.trim().lowercase(Locale.US).startsWith(prefix)
        }
        if (filtered.size == existing.size) {
            return
        }
        if (filtered.isEmpty()) {
            runShell("settings delete secure enabled_accessibility_services", SETTINGS_TIMEOUT_SECONDS)
        } else {
            runShell(
                "settings put secure enabled_accessibility_services ${quote(filtered.joinToString(":"))}",
                SETTINGS_TIMEOUT_SECONDS
            )
        }
        Log.i(TAG, "legacy accessibility entry removed removed=${existing.size - filtered.size}")
    }

    private fun applyOverlayPermissions(packageName: String): Boolean {
        val commands = listOf(
            "settings put global block_untrusted_touches 0" to false,
            "am compat disable BLOCK_UNTRUSTED_TOUCHES $packageName" to false,
            "cmd appops set $packageName SYSTEM_ALERT_WINDOW allow" to false,
            "cmd appops set $packageName PROJECT_MEDIA allow" to true
        )
        var required = true
        commands.forEach { (command, critical) ->
            if (!runShell(command, SETTINGS_TIMEOUT_SECONDS).ok) {
                Log.w(TAG, "overlay permission command failed: $command")
                if (critical) {
                    required = false
                }
            }
        }
        return required
    }

    private fun exemptHiddenApis() {
        runCatching {
            val runtime = Class.forName("dalvik.system.VMRuntime")
            val instance = runtime.getMethod("getRuntime").invoke(null)
            runtime.getMethod("setHiddenApiExemptions", Array<String>::class.java)
                .invoke(
                    instance,
                    arrayOf(
                        "Landroid/media/projection/",
                        "Landroid/os/ServiceManager;",
                        "Landroid/view/SurfaceControl;",
                        "Landroid/view/SurfaceControl\$Transaction;"
                    )
                )
        }
    }

    private fun parseTimestatsFps(output: String, packageName: String): Float {
        var layer = ""
        var preferred = 0f
        var fallback = 0f
        output.lineSequence().forEach { raw ->
            val line = raw.trim()
            val lower = line.lowercase(Locale.US)
            if (lower.contains("layername")) {
                layer = line.substringAfter('=', "").ifBlank { line.substringAfter(':', "") }.trim()
            }
            if (lower.contains("averagefps")) {
                val value = FLOAT_PATTERN.find(line)?.groupValues?.get(1)?.toFloatOrNull()
                if (value != null && (layer.contains(packageName) || line.contains(packageName))) {
                    val surfaceLayer = layer.contains("SurfaceView", true) ||
                        layer.contains("BLAST", true)
                    if (surfaceLayer) {
                        preferred = maxOf(preferred, value)
                    } else {
                        fallback = maxOf(fallback, value)
                    }
                }
            }
        }
        return if (preferred > 0f) preferred else fallback
    }

    private fun pageFlipFps(): Float {
        val result = runShell("service call SurfaceFlinger 1013", DUMPSYS_TIMEOUT_SECONDS)
        if (!result.ok) {
            return 0f
        }
        val counter = HEX_WORD_PATTERN.findAll(result.output)
            .mapNotNull { it.value.toLongOrNull(16) }
            .filter { it > 0L }
            .maxOrNull() ?: return 0f
        val now = SystemClock.elapsedRealtime()
        val previous = lastFlipCounter
        val previousAt = lastFlipAtMs
        lastFlipCounter = counter
        lastFlipAtMs = now
        if (previous <= 0L || previousAt <= 0L || counter <= previous) {
            return 0f
        }
        val elapsedSeconds = (now - previousAt) / 1000f
        if (elapsedSeconds < 0.2f) {
            return 0f
        }
        val fps = (counter - previous) / elapsedSeconds
        return if (fps in 1f..1000f) fps else 0f
    }

    private fun runShell(command: String, timeoutSeconds: Long): ShellResult {
        val process = try {
            ProcessBuilder("/system/bin/sh", "-c", command)
                .redirectErrorStream(true)
                .start()
        } catch (error: Throwable) {
            return ShellResult(-1, error.message.orEmpty())
        }

        val output = StringBuilder()
        val reader = Thread {
            runCatching {
                process.inputStream.bufferedReader().use { stream ->
                    output.append(stream.readText())
                }
            }
        }
        reader.isDaemon = true
        reader.start()

        val completed = runCatching {
            process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
        }.getOrDefault(false)

        if (!completed) {
            process.destroyForcibly()
            runCatching { process.waitFor(2, TimeUnit.SECONDS) }
        }
        runCatching { reader.join(1000) }

        val exitCode = if (completed) {
            runCatching { process.exitValue() }.getOrDefault(-1)
        } else {
            TIMEOUT_EXIT_CODE
        }
        return ShellResult(exitCode, output.toString().trim())
    }

    private fun isValidPackage(value: String): Boolean =
        value.length in 1..MAX_PACKAGE_LENGTH && PACKAGE_PATTERN.matches(value)

    private fun isPermissionPackage(value: String): Boolean =
        value == "com.android.permissioncontroller" || value == "com.google.android.permissioncontroller"

    private fun booleanInt(value: Boolean): Int = if (value) 1 else 0

    private fun quote(value: String): String = "'" + value.replace("'", "'\\''") + "'"

    private inline fun guard(block: () -> String): String = try {
        block()
    } catch (error: Throwable) {
        PrivilegedPayload.build("ok" to 0, "error" to (error.message ?: "exception"))
    }

    private data class ShellResult(val exitCode: Int, val output: String) {
        val ok: Boolean
            get() = exitCode == 0
    }

    companion object {
        private const val TAG = "FrameForgeDaemon"
        private const val APP_PACKAGE = "dev.obsidian.frameforge"
        private const val KEY_SURFACE_CONTROL = "surface_control"
        private const val KEY_SURFACE_CONTROLS = "surface_controls"
        private const val KEY_HIGH_FRAME_RATE = "high_frame_rate"
        private const val KEY_FORCE_OPAQUE_ALPHA = "force_opaque_alpha"
        private const val KEY_PROJECTION = "projection"
        private const val KEY_OK = "ok"
        private const val KEY_ERROR = "error"
        private const val MEDIA_PROJECTION_SERVICE = "media_projection"
        private const val TYPE_SCREEN_CAPTURE = 0
        private const val MAX_PACKAGE_LENGTH = 255
        private const val SETTINGS_TIMEOUT_SECONDS = 6L
        private const val DUMPSYS_TIMEOUT_SECONDS = 20L
        private const val PERSISTENCE_TIMEOUT_SECONDS = 8L
        private const val BOOST_TIMEOUT_SECONDS = 10L
        private const val TRIM_TIMEOUT_SECONDS = 25L
        private const val RECLAMATION_WAIT_MILLIS = 250L
        private const val MEGABYTE = 1024L * 1024L
        private const val PACKAGE_CACHE_TTL_MILLIS = 300000L
        private const val NODE_KGSL_BUSY = "kgsl_gpubusy"
        private const val NODE_KGSL_PERCENT = "kgsl_pct"
        private const val TIMEOUT_EXIT_CODE = 124
        private val PACKAGE_PATTERN = Regex("^[a-zA-Z0-9._]+$")
        private val COMPONENT_EXACT_PATTERN = Regex("^[a-zA-Z0-9._]+/[a-zA-Z0-9._$]+$")
        private val COMPONENT_PATTERN = Regex("([a-zA-Z0-9._]+)/")
        private val FLOAT_PATTERN = Regex("([0-9]+(?:\\.[0-9]+)?)")
        private val NUMBER_PATTERN = Regex("[0-9]+(?:\\.[0-9]+)?")
        private val HEX_WORD_PATTERN = Regex("([0-9a-fA-F]{8})")
        private val PROJECTION_PACKAGE_PATTERN = Regex("packageName:\\s*([a-zA-Z0-9._]+)")

        internal fun parseActiveProjectionPackage(dump: String): String {
            val sectionIndex = dump.indexOf("Projection:")
            if (sectionIndex < 0) {
                return ""
            }
            val match = PROJECTION_PACKAGE_PATTERN.find(dump, sectionIndex) ?: return ""
            val candidate = match.groupValues[1].trim()
            return if (PACKAGE_PATTERN.matches(candidate)) candidate else ""
        }
        private val CRITICAL_PACKAGES = setOf(
            "android",
            "com.android.systemui",
            "com.android.settings",
            "com.android.shell",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.android.webview",
            "com.google.android.webview",
            "com.google.android.gms",
            "com.google.android.gsf",
            "com.android.vending",
            "com.android.providers.settings"
        )
        private val SHADE_KEYWORDS = listOf(
            "notificationshade",
            "statusbar",
            "recents",
            "overview",
            "volumedialog",
            "powerdialog",
            "systemui",
            "permissioncontroller"
        )

        internal fun parseResolvedComponent(output: String, packageName: String): String? {
            if (!PACKAGE_PATTERN.matches(packageName)) {
                return null
            }
            for (raw in output.lineSequence()) {
                val candidate = raw.trim()
                if (COMPONENT_EXACT_PATTERN.matches(candidate) && candidate.startsWith("$packageName/")) {
                    return candidate
                }
            }
            return null
        }

        internal fun parseNotificationShadeVisible(lines: List<String>): Boolean {
            var inShade = false
            var hasOnScreen = false
            var onScreen = false
            var hasVisible = false
            var visible = false
            var hasSurface = false
            var lastHidden = false
            var viewHidden = false
            for (raw in lines) {
                val line = raw.trim()
                if (line.startsWith("Window #")) {
                    if (inShade) {
                        break
                    }
                    if (line.contains("NotificationShade}") || line.contains("NotificationShade ")) {
                        inShade = true
                    }
                    continue
                }
                if (!inShade) continue
                if (line.contains("isOnScreen=true")) {
                    hasOnScreen = true
                    onScreen = true
                } else if (line.contains("isOnScreen=false")) {
                    hasOnScreen = true
                    onScreen = false
                }
                if (line.contains("isVisible=true")) {
                    hasVisible = true
                    visible = true
                } else if (line.contains("isVisible=false")) {
                    hasVisible = true
                    visible = false
                }
                if (line.contains("mHasSurface=true")) {
                    hasSurface = true
                }
                if (line.contains("mLastHidden=true")) {
                    lastHidden = true
                }
                if (line.contains("mViewVisibility=0x4") || line.contains("mViewVisibility=0x8")) {
                    viewHidden = true
                }
            }
            if (!inShade) {
                return false
            }
            return when {
                hasOnScreen -> onScreen
                hasVisible -> visible
                else -> hasSurface && !lastHidden && !viewHidden
            }
        }
    }
}
