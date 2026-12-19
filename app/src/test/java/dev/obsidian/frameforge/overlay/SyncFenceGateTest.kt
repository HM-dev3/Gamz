package dev.obsidian.frameforge.overlay

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SyncFenceGateTest {

    @Test
    fun invalidSyncFenceIsTreatedAsAlreadySignaled() {
        var awaited = false
        val ready = GameOverlayService.isProducerFenceReady(false) {
            awaited = true
            false
        }
        assertTrue(ready)
        assertFalse(awaited)
    }

    @Test
    fun validSyncFenceRespectsAwaitResult() {
        assertTrue(GameOverlayService.isProducerFenceReady(true) { true })
        assertFalse(GameOverlayService.isProducerFenceReady(true) { false })
    }
}
