package dev.obsidian.frameforge.privileged

import android.os.Build
import android.view.SurfaceControl
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.shizuku.RefreshRateController
import java.util.Locale
import java.util.concurrent.TimeUnit

object DeviceCapabilities {

    data class Report(
        val oem: String,
        val oemLabel: String,
        val skipScreenshotPath: String,
        val trustedOverlayPath: String,
        val launcherHideProbe: String,
        val dndProbe: String,
        val restoreProbe: String,
        val activeHz: Int?,
        val refreshRoute: String,
        val refreshKeys: String
    )

    @Volatile
    private var cached: Report? = null

    @Volatile
    var launcherHideMethod: String = "unverified"
        private set

    @Volatile
    var dndMethod: String = "unverified"
        private set

    @Volatile
    var skipScreenshotPath: String = "undiscovered"
        private set

    @Volatile
    var trustedOverlayPath: String = "undiscovered"
        private set

    fun current(): Report? = cached

    fun markLauncherHide(method: String) {
        launcherHideMethod = method
    }

    fun markDnd(method: String) {
        dndMethod = method
    }

    fun markExclusion(skipPath: String, trustedPath: String) {
        skipScreenshotPath = skipPath
        trustedOverlayPath = trustedPath
    }

    fun probeOnce(exec: (String) -> String? = { command -> runCommand(command) }) {
        if (cached != null) {
            return
        }
        val oemLabelReader = { key: String -> exec("getprop $key")?.trim().orEmpty() }
        val profile = RefreshRateController.detectProfile(oemLabelReader)
        val skipPath = discoverTransactionMethod("setSkipScreenshot", "setSkipScreenshot")
        val trustedPath = discoverTransactionMethod("setTrustedOverlay", "setTrustedOverlay")
        skipScreenshotPath = skipPath
        trustedOverlayPath = trustedPath
        val pmList = exec("pm list packages -d")
        val pmHelp = exec("pm help")
        val hideAvailable = pmHelp?.contains(" hide ") == true || pmHelp?.contains("\n  hide ") == true
        val launcherProbe = buildString {
            append(if (pmList != null) "pm_list_ok" else "pm_list_blocked")
            append(";disable-user=yes")
            append(";pm_hide=").append(if (hideAvailable) "yes" else "no")
        }
        val notificationHelp = exec("cmd notification help") ?: runRawCommand("cmd notification help")
        val dndAvailable = notificationHelp?.contains("set_dnd") == true
        val zenMode = exec("settings get global zen_mode")
        val headsUp = exec("settings get global heads_up_notifications_enabled")
        val dndProbe = buildString {
            append("cmd_set_dnd=").append(if (dndAvailable) "yes" else "no")
            append(";settings_fallback=").append(if (zenMode != null || headsUp != null) "yes" else "no")
        }
        val keyValues = RefreshRateController.captureKeys(exec, profile)
        val readable = keyValues.values.any { it != "null" }
        val restoreProbe = when {
            readable -> "snapshot_readable"
            exec("cmd display get-active-mode 0")?.contains("Mode ID") == true -> "snapshot_default_null"
            else -> "snapshot_empty_or_blocked"
        }
        val activeHz = RefreshRateController.activeModeHz(exec)
        val keysLabel = keyValues.entries.joinToString(",") { "${it.key}=${it.value}" }
        val route = RefreshRateController.verifiedRoute.ifEmpty {
            profile.keys.joinToString(",", transform = { "${it.id} (candidate)" })
        }
        cached = Report(
            oem = profile.oem,
            oemLabel = profile.label,
            skipScreenshotPath = skipPath,
            trustedOverlayPath = trustedPath,
            launcherHideProbe = launcherProbe,
            dndProbe = dndProbe,
            restoreProbe = restoreProbe,
            activeHz = activeHz,
            refreshRoute = "$route;${if (activeHz != null) "active=${activeHz}Hz" else "active=--"}",
            refreshKeys = keysLabel
        )
    }

    fun capabilityPayload(): Map<String, String> {
        probeOnce()
        val report = cached
        val profile = RefreshRateController.detectProfile()
        return linkedMapOf(
            "oem" to (report?.oem ?: profile.oem),
            "oemLabel" to (report?.oemLabel ?: profile.label).replace(' ', '_'),
            "refreshRoute" to (RefreshRateController.verifiedRoute.ifEmpty { report?.refreshRoute.orEmpty() }).replace(' ', '_'),
            "skipPath" to skipScreenshotPath.replace(' ', '_'),
            "trustedPath" to trustedOverlayPath.replace(' ', '_'),
            "launcherHide" to launcherHideMethod.replace(' ', '_'),
            "launcherProbe" to (report?.launcherHideProbe ?: "unknown"),
            "dndMethod" to dndMethod.replace(' ', '_'),
            "dndProbe" to (report?.dndProbe ?: "unknown"),
            "restoreProbe" to (report?.restoreProbe ?: "unknown"),
            "refreshKeys" to (report?.refreshKeys ?: "unknown"),
            "daemonVersion" to BuildConfig.VERSION_CODE.toString()
        )
    }

    private fun discoverTransactionMethod(preferred: String, nameHint: String): String {
        return runCatching {
            val transactionClass = Class.forName("android.view.SurfaceControl\$Transaction")
            val methods = transactionClass.methods
            val exact = methods.firstOrNull { method ->
                method.name == preferred &&
                    method.parameterTypes.size == 2 &&
                    method.parameterTypes[0] == SurfaceControl::class.java &&
                    method.parameterTypes[1] == Boolean::class.javaPrimitiveType
            }
            if (exact != null) {
                return "${preferred}(SurfaceControl,boolean)"
            }
            val flexible = methods.firstOrNull { method ->
                method.name.equals(nameHint, ignoreCase = true) &&
                    method.parameterTypes.size == 2 &&
                    method.parameterTypes[0] == SurfaceControl::class.java
            }
            if (flexible != null) {
                val types = flexible.parameterTypes.joinToString(",") { it.simpleName }
                return "${flexible.name}($types)"
            }
            val alternative = methods.firstOrNull { method ->
                method.name.contains(nameHint, ignoreCase = true) &&
                    method.parameterTypes.isNotEmpty() &&
                    method.parameterTypes[0] == SurfaceControl::class.java
            }
            if (alternative != null) {
                val types = alternative.parameterTypes.joinToString(",") { it.simpleName }
                return "${alternative.name}($types)"
            }
            "unavailable"
        }.getOrDefault("unavailable")
    }

    private fun runRawCommand(command: String): String? {
        return runCatching {
            val process = ProcessBuilder("/system/bin/sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(4, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                return null
            }
            output.trim()
        }.getOrNull()
    }

    private fun runCommand(command: String): String? {
        return runCatching {
            val process = ProcessBuilder("/system/bin/sh", "-c", command)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val completed = process.waitFor(4, TimeUnit.SECONDS)
            if (!completed) {
                process.destroyForcibly()
                return null
            }
            if (process.exitValue() == 0) output.trim() else null
        }.getOrNull()
    }

    fun launcherHideCandidates(exec: (String) -> String?): List<String> {
        val methods = ArrayList<String>()
        methods += "pm disable-user --user 0"
        val help = exec("pm help")
        if (help == null || help.contains(" hide ") || help.contains("\n  hide ")) {
            methods += "pm hide"
        }
        return methods
    }

    fun describe(): String {
        val report = cached ?: return "oem=unknown"
        return "oem=${report.oem} skip=${report.skipScreenshotPath} trusted=${report.trustedOverlayPath} " +
            "activeHz=${report.activeHz ?: "--"} route=${report.refreshRoute}"
    }
}
