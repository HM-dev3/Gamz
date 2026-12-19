package dev.obsidian.frameforge.nativebridge

import android.content.Context
import android.view.WindowManager

object GpuTier {

    data class Info(
        val vendorId: Int,
        val deviceName: String,
        val recommendedFlowScale: Float,
        val tier: String,
        val vulkanApi: String = "",
        val frameGenSupported: Boolean = true,
        val engineMode: String = "vk13"
    )

    @Volatile
    private var cached: Info? = null

    val current: Info?
        get() = cached

    internal fun parseGpuInfo(raw: String): Info {
        val parts = raw.split('|')
        return if (parts.size >= 4) {
            val api = if (parts.size >= 5) parts[4] else ""
            val supported = if (parts.size >= 6) parts[5] != "0" else true
            val engineMode = parts.getOrNull(6)?.ifBlank { null }
                ?: if (supported) "vk13" else "none"
            Info(
                vendorId = parts[0].toIntOrNull() ?: 0,
                deviceName = parts[1],
                recommendedFlowScale = parts[2].toFloatOrNull() ?: 0.50f,
                tier = parts[3],
                vulkanApi = api,
                frameGenSupported = supported,
                engineMode = engineMode
            )
        } else {
            Info(0, "unknown", 0.50f, "mid", "", true, "vk13")
        }
    }

    fun resolve(context: Context): Info {
        cached?.let { return it }
        val metrics = runCatching {
            val windowManager = context.applicationContext.getSystemService(WindowManager::class.java)
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        }.getOrDefault(1080 to 2400)
        val longEdge = maxOf(metrics.first, metrics.second).coerceAtLeast(1)
        val shortEdge = minOf(metrics.first, metrics.second).coerceAtLeast(1)
        val raw = runCatching {
            if (NativeProbe.loaded) {
                NativeProbe.nativeGetGpuInfo(longEdge, shortEdge)
            } else {
                ""
            }
        }.getOrDefault("")
        val info = parseGpuInfo(raw)
        cached = info
        return info
    }
}
