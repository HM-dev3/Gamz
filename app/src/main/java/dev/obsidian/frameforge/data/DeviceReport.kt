package dev.obsidian.frameforge.data

import android.content.Context
import android.os.Build
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.nativebridge.GpuTier
import dev.obsidian.frameforge.overlay.GameOverlayService
import dev.obsidian.frameforge.nativebridge.NativeProbe
import dev.obsidian.frameforge.shizuku.BatteryTelemetry
import dev.obsidian.frameforge.shizuku.IFrameForgePrivilegedService
import dev.obsidian.frameforge.shizuku.PrivilegedPayload
import dev.obsidian.frameforge.shizuku.SystemMetrics
import kotlin.math.roundToInt

object DeviceReport {

    fun build(context: Context, service: IFrameForgePrivilegedService?): String {
        val builder = StringBuilder()
        builder.appendLine("GameZ Device Report")
        builder.appendLine("app=${BuildConfig.VERSION_NAME} (code=${BuildConfig.VERSION_CODE})")
        builder.appendLine(
            "device=${Build.MANUFACTURER} ${Build.MODEL} (${Build.DEVICE}) sdk=${Build.VERSION.SDK_INT} android=${Build.VERSION.RELEASE}"
        )
        builder.appendLine("soc=${Build.SOC_MANUFACTURER} ${Build.SOC_MODEL}")
        runCatching {
            val dm = context.getSystemService(android.hardware.display.DisplayManager::class.java)
            val display = dm?.getDisplay(android.view.Display.DEFAULT_DISPLAY)
            val mode = display?.mode
            val peak = display?.supportedModes?.maxOfOrNull { it.refreshRate } ?: 0f
            if (mode != null) {
                builder.appendLine(
                    "display=active=${mode.refreshRate.roundToInt()}Hz peak=${peak.roundToInt()}Hz size=${mode.physicalWidth}x${mode.physicalHeight}"
                )
            }
        }
        val tier = runCatching { GpuTier.resolve(context) }.getOrNull()
        if (tier != null) {
            builder.appendLine(
                "gpu=${tier.deviceName} vendor=0x${tier.vendorId.toString(16)} tier=${tier.tier} recommendedFlowScale=${(tier.recommendedFlowScale * 100f).roundToInt()}% vulkan=${tier.vulkanApi.ifBlank { "unknown" }} fgSupported=${tier.frameGenSupported} engine=${tier.engineMode}"
            )
        }
        val liveSnap = GameOverlayService.snapshot.value
        val preferActiveReport = liveSnap.paused || !liveSnap.running
        val activeVulkanReport = if (preferActiveReport) GameOverlayService.lastActiveVulkanReport else ""
        val nativeReport = if (activeVulkanReport.isNotBlank()) {
            activeVulkanReport
        } else {
            runCatching {
                if (NativeProbe.loaded) NativeProbe.nativeGetDeviceReport() else ""
            }.getOrDefault("")
        }
        if (nativeReport.isNotBlank()) {
            builder.appendLine(
                if (activeVulkanReport.isNotBlank()) "--- vulkan runtime (in-game) ---" else "--- vulkan runtime ---"
            )
            nativeReport.lines().forEach { builder.appendLine(it) }
        } else {
            val persistedVulkan = GameOverlayService.persistedVulkanReport(context)
            if (persistedVulkan.isNotBlank()) {
                builder.appendLine("--- vulkan runtime (last session) ---")
                persistedVulkan.lines().forEach { builder.appendLine(it) }
            } else {
                builder.appendLine("--- vulkan runtime ---")
                builder.appendLine("uninitialized (start the engine once)")
            }
        }
        val overlayDiag = GameOverlayService.lastOverlayDiagnostics
        if (overlayDiag.isNotBlank()) {
            builder.appendLine("overlay=$overlayDiag")
        } else {
            val persistedOverlay = GameOverlayService.persistedOverlayDiagnostics(context)
            if (persistedOverlay.isNotBlank()) {
                builder.appendLine("lastOverlay=$persistedOverlay")
            }
        }
        builder.appendLine("--- privileged engine ---")
        val app = context.applicationContext as? dev.obsidian.frameforge.FrameForgeApp
        val engineState = app
            ?.container
            ?.privilegedBridge
            ?.state
            ?.value
        if (engineState != null) {
            builder.appendLine(
                "status=${engineState.connectionStatus} transport=${engineState.transport} uid=${engineState.privilegedUid} paired=${engineState.paired}"
            )
            builder.appendLine(
                "daemonVersion=${engineState.daemonVersionCode} expected=${BuildConfig.VERSION_CODE} outdated=${engineState.daemonOutdated}"
            )
            builder.appendLine("identity=${app.container.adbKeyManager.diagnosticSummary()}")
            engineState.pairingEndpoint?.let {
                builder.appendLine("pairingPort=${it.port} pairingHost=${it.host}")
            }
            engineState.connectEndpoint?.let {
                builder.appendLine("connectPort=${it.port} connectHost=${it.host}")
            }
            builder.appendLine("message=${engineState.message}")
            if (engineState.lastError.isNotBlank()) {
                builder.appendLine("lastError=${engineState.lastError}")
            }
        } else {
            builder.appendLine("status=unavailable")
        }
        builder.appendLine("--- daemon capabilities ---")
        if (service == null) {
            builder.appendLine("daemon=offline")
            return builder.toString().trimEnd()
        }
        val caps = runCatching {
            PrivilegedPayload.parse(service.queryDeviceCapabilities())
        }.getOrNull().orEmpty()
        if (caps.isEmpty()) {
            builder.appendLine("capabilities=unavailable")
        } else {
            ORDERED_KEYS.forEach { key ->
                caps[key]?.let { builder.appendLine("$key=$it") }
            }
        }
        builder.appendLine("--- live telemetry ---")
        val metrics = runCatching { SystemMetrics.parse(service.readSystemMetrics()) }.getOrNull()
        if (metrics != null) {
            builder.appendLine(
                "cpu=${metrics.cpuPct}% ram=${metrics.ramUsedMb}/${metrics.ramTotalMb}MB (${metrics.ramPct}%)"
            )
            builder.appendLine("gpuSensor=${metrics.gpuPct}% node=${metrics.gpuNode}")
            builder.appendLine("temp=${metrics.tempC}C node=${metrics.tempNode}")
            builder.appendLine("power=${metrics.powerW}W node=${metrics.powerNode}")
        }
        val battery = runCatching { BatteryTelemetry.read(context) }.getOrNull()
        if (battery != null) {
            builder.appendLine(
                "battery temp=${battery.tempC}C power=${battery.powerW}W charging=${battery.charging} currentUa=${battery.rawCurrent} voltageMv=${battery.rawVoltage}"
            )
        }
        val live = GameOverlayService.snapshot.value
        val active = if (live.outFps > 0) live else GameOverlayService.lastActiveSnapshot
        if (live.running || active.outFps > 0) {
            builder.appendLine("--- in-game telemetry ---")
            builder.appendLine(
                "gpu=${active.gpuPct}% node=${active.gpuNode} temp=${active.tempC}C node=${active.tempNode} power=${active.powerW}W node=${active.powerNode}"
            )
            builder.appendLine(
                "baseFps=${active.baseFps} outFps=${active.outFps} gpuMs=${active.gpuMs} flowMs=${active.flowMs} genMs=${active.genMs} sharpenMs=${active.sharpenMs} lsfgSet=${active.lsfgSetCode} lsfgInitMs=${active.lsfgInitMs} lsfgCacheLoaded=${active.lsfgCacheLoaded}"
            )
        }
        return builder.toString().trimEnd()
    }

    private val ORDERED_KEYS = listOf(
        "oem",
        "oemLabel",
        "refreshRoute",
        "refreshKeys",
        "skipPath",
        "trustedPath",
        "launcherHide",
        "launcherProbe",
        "dndMethod",
        "dndProbe",
        "restoreProbe",
        "daemonVersion",
        "gpuNode",
        "gpuLive",
        "tempNode",
        "tempLive",
        "powerNode",
        "powerLive"
    )
}
