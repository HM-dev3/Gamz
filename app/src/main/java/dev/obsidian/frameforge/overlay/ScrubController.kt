package dev.obsidian.frameforge.overlay

import android.os.SystemClock
import androidx.compose.runtime.MutableFloatState
import androidx.compose.runtime.mutableFloatStateOf
import kotlin.math.roundToInt

class ScrubController(
    initial: Float,
    private val min: Float,
    private val max: Float,
    private val step: Float,
    private val onPreview: (Float) -> Unit,
    private val onCommit: (Float) -> Unit
) {
    val value: MutableFloatState = mutableFloatStateOf(initial.coerceIn(min, max))
    private var dragging = false
    private var lastPreviewNs = 0L

    fun fromFraction(fraction: Float): Float {
        val span = (max - min).coerceAtLeast(1e-6f)
        val raw = min + span * fraction.coerceIn(0f, 1f)
        val snapped = if (step > 0f) ((raw / step).roundToInt() * step) else raw
        return snapped.coerceIn(min, max)
    }

    fun fractionOf(value: Float): Float {
        val span = (max - min).coerceAtLeast(1e-6f)
        return ((value - min) / span).coerceIn(0f, 1f)
    }

    fun begin() {
        dragging = true
        scrubbing = true
        lastPreviewNs = 0L
    }

    fun drag(fraction: Float) {
        val next = fromFraction(fraction)
        value.floatValue = next
        val now = SystemClock.elapsedRealtimeNanos()
        if (now - lastPreviewNs >= 16_000_000L) {
            lastPreviewNs = now
            onPreview(next)
        }
    }

    fun tap(fraction: Float) {
        begin()
        val next = fromFraction(fraction)
        value.floatValue = next
        onPreview(next)
        end()
    }

    fun nudge(delta: Float) {
        val next = fromFraction(fractionOf(value.floatValue) + delta / (max - min).coerceAtLeast(1e-6f))
        value.floatValue = next
        onPreview(next)
        onCommit(next)
    }

    fun end() {
        if (!dragging) {
            return
        }
        dragging = false
        scrubbing = false
        val current = value.floatValue
        onPreview(current)
        onCommit(current)
    }

    fun cancel() {
        if (!dragging) {
            return
        }
        dragging = false
        scrubbing = false
        val current = value.floatValue
        onPreview(current)
        onCommit(current)
    }


    fun sync(external: Float) {
        if (!dragging) {
            val clamped = external.coerceIn(min, max)
            if (clamped != value.floatValue) {
                value.floatValue = clamped
            }
        }
    }

    companion object {
        @Volatile
        var scrubbing: Boolean = false
    }
}
