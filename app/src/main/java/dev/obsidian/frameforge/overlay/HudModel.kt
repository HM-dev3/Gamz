package dev.obsidian.frameforge.overlay

import java.util.Locale
import kotlin.math.roundToInt
data class HudSegment(val label: String, val value: String)
data class GraphPoint(val position: Float, val ms: Float)

object HudModel {

    const val GRAPH_WINDOW_MS = 8000f
    const val GRAPH_BUCKETS = 80
    const val GRAPH_MAX_MS = 35f

    fun graphSeries(intervals: List<Float>): List<GraphPoint> {
        if (intervals.isEmpty()) {
            return emptyList()
        }
        val count = intervals.size
        val clean = FloatArray(count)
        var total = 0f
        for (index in 0 until count) {
            val raw = intervals[index]
            val ms = if (raw.isFinite()) raw.coerceIn(0f, 500f) else 0f
            clean[index] = ms
            total += ms
        }
        if (total <= 0.001f) {
            return emptyList()
        }
        val span = minOf(total, GRAPH_WINDOW_MS)
        val startTime = total - span
        val buckets = GRAPH_BUCKETS
        val sums = FloatArray(buckets)
        val counts = IntArray(buckets)
        var cumulative = 0f
        for (index in 0 until count) {
            val center = cumulative + clean[index] * 0.5f
            cumulative += clean[index]
            if (center < startTime) {
                continue
            }
            val slot = (((center - startTime) / span) * buckets).toInt().coerceIn(0, buckets - 1)
            sums[slot] += clean[index].coerceAtMost(GRAPH_MAX_MS)
            counts[slot] += 1
        }
        val values = FloatArray(buckets)
        val filled = BooleanArray(buckets)
        for (index in 0 until buckets) {
            if (counts[index] > 0) {
                values[index] = sums[index] / counts[index]
                filled[index] = true
            }
        }
        var first = -1
        var last = -1
        for (index in 0 until buckets) {
            if (filled[index]) {
                if (first < 0) {
                    first = index
                }
                last = index
            }
        }
        if (first < 0) {
            return emptyList()
        }
        var carried = values[first]
        for (index in first..last) {
            if (filled[index]) {
                carried = values[index]
            } else {
                values[index] = carried
            }
        }
        val smoothed = FloatArray(last - first + 1)
        for (index in first..last) {
            val prev = if (index > first) values[index - 1] else values[index]
            val next = if (index < last) values[index + 1] else values[index]
            smoothed[index - first] = prev * 0.25f + values[index] * 0.5f + next * 0.25f
        }
        val points = ArrayList<GraphPoint>(smoothed.size)
        for (index in smoothed.indices) {
            val slot = first + index
            val position = ((slot + 0.5f) / buckets).coerceIn(0f, 1f)
            points += GraphPoint(position, smoothed[index])
        }
        return points
    }

    fun segments(stats: EngineLiveSnapshot, settings: MetricsSettings): List<HudSegment> {
        val list = ArrayList<HudSegment>(6)
        if (settings.showFps) {
            list += HudSegment("FPS", stats.currentFps.toString())
        }
        if (settings.showAvg) {
            list += HudSegment("AVG", stats.avgFps.toString())
        }
        if (settings.showLow1) {
            list += HudSegment("1%L", stats.low1Fps.toString())
        }
        if (settings.showCpu) {
            list += HudSegment("CPU", "${stats.cpuPct.roundToInt()}%")
        }
        if (settings.showRam) {
            val value = if (stats.ramTotalMb > 0) {
                val used = String.format(Locale.US, "%.1f", stats.ramUsedMb / 1024f)
                val total = (stats.ramTotalMb / 1024f).roundToInt()
                "$used/${total}G"
            } else {
                "--"
            }
            list += HudSegment("RAM", value)
        }
        if (settings.showGpu) {
            val value = if (stats.gpuPct >= 0f) "${stats.gpuPct.roundToInt()}%" else "--"
            list += HudSegment("GPU", value)
        }
        if (settings.showTemp) {
            val value = if (stats.tempC >= 0f) "${stats.tempC.roundToInt()}°C" else "--"
            list += HudSegment("TEMP", value)
        }
        if (settings.showPower) {
            val value = if (stats.powerW >= 0f) formatPower(stats.powerW) else "--"
            list += HudSegment("PWR", value)
        }
        return list
    }

    fun rows(segments: List<HudSegment>, layout: HudLayout): List<List<HudSegment>> {
        if (segments.isEmpty()) {
            return emptyList()
        }
        if (layout == HudLayout.PILL) {
            return listOf(segments)
        }
        val split = (segments.size + 1) / 2
        return listOf(segments.take(split), segments.drop(split)).filter { it.isNotEmpty() }
    }

    fun accentLabel(argb: Int): String =
        HudAccentColors.firstOrNull { it.argb == argb }?.label ?: "CUSTOM"

    fun formatPower(watts: Float): String =
        if (watts < 1f) String.format(Locale.US, "%.2fW", watts) else String.format(Locale.US, "%.1fW", watts)
}
