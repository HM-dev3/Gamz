package dev.obsidian.frameforge.ui.components

import android.os.SystemClock
import android.view.HapticFeedbackConstants
import android.view.View
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalView

private class HapticDebounce(private val view: View) {
    private var lastAt = 0L

    fun tick() {
        val now = SystemClock.elapsedRealtime()
        if (now - lastAt < 40L) {
            return
        }
        lastAt = now
        runCatching { view.performHapticFeedback(HapticFeedbackConstants.CLOCK_TICK) }
    }
}

@Composable
fun rememberHapticTick(): () -> Unit {
    val view = LocalView.current
    val debounce = remember(view) { HapticDebounce(view) }
    return remember(debounce) { { debounce.tick() } }
}
