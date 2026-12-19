package dev.obsidian.frameforge

import android.app.Application
import android.content.Context
import dev.obsidian.frameforge.booster.BoosterManager
import dev.obsidian.frameforge.core.ShizukuManager
import dev.obsidian.frameforge.data.GameLibraryStore
import dev.obsidian.frameforge.data.GameProfileStore
import dev.obsidian.frameforge.data.InstalledGameScanner
import dev.obsidian.frameforge.overlay.OverlayPreferences
import dev.obsidian.frameforge.overlay.SessionHistoryStore
import dev.obsidian.frameforge.overlay.SessionTracker
import dev.obsidian.frameforge.overlay.SystemOverrideManager
import dev.obsidian.frameforge.privileged.PairingNotificationHelper
import dev.obsidian.frameforge.privileged.PrivilegedBridge
import dev.obsidian.frameforge.privileged.adb.AdbKeyManager
import dev.obsidian.frameforge.privileged.adb.WirelessAdbDiscovery

class FrameForgeApp : Application() {

    lateinit var container: AppContainer
        private set

    private val splashCompleted = java.util.concurrent.atomic.AtomicBoolean(false)

    fun claimSplash(): Boolean {
        val claimed = splashCompleted.compareAndSet(false, true)
        if (claimed) {
            android.util.Log.i("GameZ", "BootSplash claimed")
        }
        return claimed
    }

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
    }
}

class AppContainer(context: Context) {

    @Volatile
    var pendingProjection: android.os.Bundle? = null

    val gameScanner: InstalledGameScanner = InstalledGameScanner(context)

    val overlayPreferences: OverlayPreferences = OverlayPreferences(context)

    val adbKeyManager: AdbKeyManager = AdbKeyManager(context)

    val wirelessDiscovery: WirelessAdbDiscovery = WirelessAdbDiscovery(context)

    val pairingNotificationHelper: PairingNotificationHelper = PairingNotificationHelper(context)

    val shizukuManager: ShizukuManager = ShizukuManager(context)

    val privilegedBridge: PrivilegedBridge = PrivilegedBridge(
        context,
        shizukuManager,
        adbKeyManager,
        wirelessDiscovery,
        pairingNotificationHelper
    )

    val boosterManager: BoosterManager = BoosterManager(context, privilegedBridge)

    val gameLibrary: GameLibraryStore = GameLibraryStore(context)

    val gameProfiles: GameProfileStore = GameProfileStore(context)

    val sessionHistory: SessionHistoryStore = SessionHistoryStore(context)

    val sessionTracker: SessionTracker = SessionTracker(context, sessionHistory)

    val systemOverride: SystemOverrideManager = SystemOverrideManager(context)
}
