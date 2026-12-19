package dev.obsidian.frameforge.overlay

import kotlin.math.roundToInt

class SurfaceFlingerFpsTracker {
    private val samples = ArrayDeque<Pair<Long, Float>>()
    private var current = 0f
    private var average = 0f
    private var low1 = 0f

    @Synchronized
    fun addSample(fps: Float, nowMs: Long = System.currentTimeMillis()) {
        if (!fps.isFinite() || fps <= 0f) {
            return
        }
        samples.addLast(nowMs to fps)
        while (samples.isNotEmpty() && nowMs - samples.first().first > WINDOW_AVG_MS) {
            samples.removeFirst()
        }
        val recent = samples.filter { nowMs - it.first <= WINDOW_CURRENT_MS }
        current = if (recent.isNotEmpty()) {
            recent.map { it.second }.average().toFloat()
        } else {
            samples.last().second
        }
        average = samples.map { it.second }.average().toFloat()
        val window = samples
            .filter { nowMs - it.first <= WINDOW_LOW_MS }
            .map { 1000f / it.second }
            .sorted()
        low1 = if (window.size >= 3) {
            val index = ((window.size - 1) * 0.99f).roundToInt().coerceIn(0, window.size - 1)
            val worst = window[index]
            if (worst > 0f) 1000f / worst else 0f
        } else {
            0f
        }
    }

    @Synchronized
    fun reset() {
        samples.clear()
        current = 0f
        average = 0f
        low1 = 0f
    }

    @Synchronized
    fun snapshot(): Triple<Int, Int, Int> =
        Triple(current.roundToInt(), average.roundToInt(), low1.roundToInt())

    private companion object {
        const val WINDOW_CURRENT_MS = 500L
        const val WINDOW_AVG_MS = 30_000L
        const val WINDOW_LOW_MS = 10_000L
    }
}
