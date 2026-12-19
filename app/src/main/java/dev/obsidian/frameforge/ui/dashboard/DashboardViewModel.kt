package dev.obsidian.frameforge.ui.dashboard

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Process
import android.provider.Settings
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.FrameForgeApp
import dev.obsidian.frameforge.booster.BoosterState
import dev.obsidian.frameforge.data.FocusShieldSettings
import dev.obsidian.frameforge.data.GameProfile
import dev.obsidian.frameforge.data.LibraryApp
import dev.obsidian.frameforge.data.RefreshRateLock
import dev.obsidian.frameforge.overlay.BeaconSettings
import dev.obsidian.frameforge.overlay.CrosshairSettings
import dev.obsidian.frameforge.overlay.EngineLiveSnapshot
import dev.obsidian.frameforge.overlay.EngineSettings
import dev.obsidian.frameforge.overlay.GameOverlayService
import dev.obsidian.frameforge.overlay.CustomMultiplierMin
import dev.obsidian.frameforge.overlay.LsfgAssets
import dev.obsidian.frameforge.overlay.MetricsSettings
import dev.obsidian.frameforge.overlay.MultiplierMax
import dev.obsidian.frameforge.overlay.SessionRecord
import dev.obsidian.frameforge.overlay.clampMultiplier
import dev.obsidian.frameforge.overlay.snapFlowScale
import dev.obsidian.frameforge.overlay.snapMultiplier
import dev.obsidian.frameforge.nativebridge.GpuTier
import dev.obsidian.frameforge.privileged.PrivilegedEngineState
import dev.obsidian.frameforge.shizuku.BatteryTelemetry
import dev.obsidian.frameforge.shizuku.PrivilegedPayload
import dev.obsidian.frameforge.shizuku.SystemMetrics
import dev.obsidian.frameforge.update.UpdateChecker
import dev.obsidian.frameforge.update.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.math.abs

data class LsfgStatus(
    val ready: Boolean = false,
    val label: String = "",
    val defaultSet: String = "",
    val fallbackSet: String = "",
    val availableSets: String = "",
    val hardwareSupported: Boolean = true,
    val gpuName: String = "",
    val vulkanApi: String = "",
    val engineMode: String = "vk13"
)

data class DashboardUiState(
    val games: List<LibraryApp> = emptyList(),
    val allApps: List<LibraryApp> = emptyList(),
    val loading: Boolean = true,
    val settings: EngineSettings = EngineSettings(),
    val metrics: MetricsSettings = MetricsSettings(),
    val crosshair: CrosshairSettings = CrosshairSettings(),
    val beacon: BeaconSettings = BeaconSettings(),
    val focus: FocusShieldSettings = FocusShieldSettings(),
    val refreshLock: RefreshRateLock = RefreshRateLock.AUTO,
    val anyAppOverlay: Boolean = false,
    val profiles: Map<String, GameProfile> = emptyMap(),
    val overlayRunning: Boolean = false,
    val lsfg: LsfgStatus = LsfgStatus(),
    val lsfgActiveSet: Int = 0,
    val live: EngineLiveSnapshot = EngineLiveSnapshot(),
    val booster: BoosterState = BoosterState(),
    val systemMetrics: SystemMetrics = SystemMetrics(),
    val sessions: List<SessionRecord> = emptyList(),
    val message: String = "",
    val updateLatest: UpdateInfo? = null,
    val updateAvailable: Boolean = false,
    val updateChecking: Boolean = false,
    val updateDismissed: Boolean = false,
    val updateMessage: String = ""
)

class DashboardViewModel(application: FrameForgeApp) : AndroidViewModel(application) {

    private val container = application.container
    private val mutableState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = mutableState.asStateFlow()
    val engineState: StateFlow<PrivilegedEngineState> = container.privilegedBridge.state
    private val mutableConsent = MutableStateFlow<String?>(null)
    val consentRequest: StateFlow<String?> = mutableConsent.asStateFlow()
    private var pendingGame: LibraryApp? = null
    private var firstFrameHandled = false
    private var lastUpdateCheckSucceededAt = 0L

    init {
        viewModelScope.launch {
            GameOverlayService.snapshot.collect { snapshot ->
                mutableState.value = mutableState.value.copy(
                    live = snapshot,
                    lsfgActiveSet = if (snapshot.lsfgSetCode in 1..4) snapshot.lsfgSetCode else mutableState.value.lsfgActiveSet
                )
            }
        }
        viewModelScope.launch {
            container.boosterManager.state.collect { booster ->
                mutableState.value = mutableState.value.copy(booster = booster)
            }
        }
        viewModelScope.launch {
            container.sessionHistory.sessions.collect { sessions ->
                mutableState.value = mutableState.value.copy(sessions = sessions)
            }
        }
        viewModelScope.launch {
            while (isActive) {
                if (!GameOverlayService.overlayRunning) {
                    val metrics = withContext(Dispatchers.IO) { container.boosterManager.readSystemMetrics() }
                    if (metrics != null) {
                        mutableState.value = mutableState.value.copy(
                            systemMetrics = BatteryTelemetry.merge(getApplication(), metrics)
                        )
                    }
                }
                container.boosterManager.refreshRunning()
                delay(1000)
            }
        }
        refreshSettings()
    }

    fun onFirstFrame() {
        if (firstFrameHandled) {
            return
        }
        firstFrameHandled = true
        refreshLibrary()
        container.boosterManager.refreshApps()
        container.boosterManager.refreshRunning()
        viewModelScope.launch(Dispatchers.IO) { container.sessionHistory.ensureLoaded() }
    }

    fun checkForUpdates(manual: Boolean = false) {
        val current = mutableState.value
        if (current.updateChecking) {
            return
        }
        val now = android.os.SystemClock.elapsedRealtime()
        if (!manual && lastUpdateCheckSucceededAt > 0L &&
            now - lastUpdateCheckSucceededAt < AUTO_UPDATE_CHECK_COOLDOWN_MS
        ) {
            return
        }
        mutableState.value = current.copy(updateChecking = true, updateMessage = "")
        viewModelScope.launch {
            val latest = withContext(Dispatchers.IO) { UpdateChecker.fetchLatest() }
            val installed = BuildConfig.VERSION_NAME
            if (latest == null) {
                mutableState.value = mutableState.value.copy(
                    updateChecking = false,
                    updateMessage = if (manual) "Couldn't reach GitHub. Check your connection and try again." else ""
                )
                return@launch
            }
            lastUpdateCheckSucceededAt = android.os.SystemClock.elapsedRealtime()
            val newer = UpdateChecker.isNewer(latest, installed, BuildConfig.VERSION_CODE)
            val versionChanged = latest.versionName != mutableState.value.updateLatest?.versionName
            android.util.Log.i(
                "GameZ",
                "update check installed=$installed latest=${latest.versionName} newer=$newer"
            )
            mutableState.value = mutableState.value.copy(
                updateChecking = false,
                updateLatest = latest,
                updateAvailable = newer,
                updateDismissed = if (newer && versionChanged) false else mutableState.value.updateDismissed,
                updateMessage = if (manual) {
                    if (newer) {
                        "Update v${latest.versionName} is ready on GitHub"
                    } else {
                        "GameZ v$installed is up to date"
                    }
                } else {
                    ""
                }
            )
        }
    }

    fun dismissUpdate() {
        mutableState.value = mutableState.value.copy(updateDismissed = true)
    }

    val pcAdbCommand: String
        get() = container.privilegedBridge.pcAdbCommand

    fun refreshLibrary() {
        viewModelScope.launch {
            val started = android.os.SystemClock.elapsedRealtime()
            val library = withContext(Dispatchers.IO) { runCatching { container.gameLibrary.library() }.getOrDefault(emptyList()) }
            val allApps = withContext(Dispatchers.IO) { runCatching { container.gameLibrary.allLaunchableApps() }.getOrDefault(emptyList()) }
            val profiles = withContext(Dispatchers.IO) { runCatching { container.gameProfiles.all() }.getOrDefault(emptyMap()) }
            mutableState.value = mutableState.value.copy(
                games = library,
                allApps = allApps,
                profiles = profiles,
                loading = false
            )
            android.util.Log.i(
                "GameZ",
                "library loaded ms=${android.os.SystemClock.elapsedRealtime() - started} games=${library.size} apps=${allApps.size}"
            )
        }
    }

    fun refreshSettings() {
        viewModelScope.launch { refreshSettingsSuspend() }
    }

    private suspend fun refreshSettingsSuspend() {
        val app = getApplication<FrameForgeApp>()
        val loaded = withContext(Dispatchers.IO) {
            val gpuTier = runCatching { GpuTier.resolve(app) }.getOrNull()
            runCatching { LsfgAssets.ensureSynced(app) }
            val manifest = File(LsfgAssets.targetDirectory(app), "manifest.txt")
            LoadedSettings(
                settings = container.overlayPreferences.snapshot(),
                metrics = container.overlayPreferences.metricsSnapshot(),
                crosshair = container.overlayPreferences.crosshairSnapshot(),
                beacon = container.overlayPreferences.beaconSnapshot(),
                focus = container.overlayPreferences.focusSnapshot(),
                refreshLock = container.overlayPreferences.refreshLockSnapshot(),
                anyAppOverlay = container.overlayPreferences.anyAppOverlay(),
                profiles = container.gameProfiles.all(),
                lsfg = parseLsfgStatus(manifest, gpuTier),
                overlayRunning = GameOverlayService.overlayRunning
            )
        }
        mutableState.value = mutableState.value.copy(
            settings = loaded.settings,
            metrics = loaded.metrics,
            crosshair = loaded.crosshair,
            beacon = loaded.beacon,
            focus = loaded.focus,
            refreshLock = loaded.refreshLock,
            anyAppOverlay = loaded.anyAppOverlay,
            profiles = loaded.profiles,
            lsfg = loaded.lsfg,
            overlayRunning = loaded.overlayRunning
        )
    }

    private data class LoadedSettings(
        val settings: EngineSettings,
        val metrics: MetricsSettings,
        val crosshair: CrosshairSettings,
        val beacon: BeaconSettings,
        val focus: FocusShieldSettings,
        val refreshLock: RefreshRateLock,
        val anyAppOverlay: Boolean,
        val profiles: Map<String, GameProfile>,
        val lsfg: LsfgStatus,
        val overlayRunning: Boolean
    )

    fun onForeground(context: Context) {
        container.privilegedBridge.onAppForeground()
        checkForUpdates(manual = false)
        refreshSettings()
        refreshLibrary()
        container.boosterManager.refreshRunning()
        viewModelScope.launch(Dispatchers.IO) {
            val service = container.privilegedBridge.service()
            if (service != null) {
                if (container.systemOverride.hasPending()) {
                    container.systemOverride.restoreIfPending(service)
                } else {
                    runCatching { service.captureSystemSnapshot() }.getOrNull()?.let { snapshot ->
                        container.systemOverride.saveResting(snapshot)
                    }
                }
            }
        }
        val state = engineState.value
        if (container.privilegedBridge.armed &&
            !GameOverlayService.overlayRunning &&
            state.connected &&
            Settings.canDrawOverlays(context)
        ) {
            startOverlay(context)
        }
    }

    fun refreshEngine() {
        container.shizukuManager.refresh()
        refreshSettings()
    }

    private fun parseLsfgStatus(manifest: File, gpuTier: GpuTier.Info?): LsfgStatus {
        val values = runCatching {
            manifest.readLines()
                .mapNotNull { line ->
                    val index = line.indexOf('=')
                    if (index <= 0) null else line.substring(0, index) to line.substring(index + 1)
                }
                .toMap()
        }.getOrDefault(emptyMap())
        val available = values["precision_sets"].orEmpty()
        val hwSupported = gpuTier?.frameGenSupported != false
        val gpuName = gpuTier?.deviceName.orEmpty()
        val vulkanApi = gpuTier?.vulkanApi.orEmpty()
        val engineMode = gpuTier?.engineMode ?: "vk13"
        val hasPerfPack = available.isNotBlank() && engineMode == "vk13"
        val effectiveMode = when {
            !hwSupported -> "none"
            hasPerfPack -> "vk13"
            else -> "vk11"
        }
        val ready = hwSupported
        val label = when {
            !hwSupported -> "Z FRAME GENERATOR · UNSUPPORTED GPU"
            effectiveMode == "vk11" -> "Z FRAME GENERATOR · VULKAN 1.1 FLOW READY"
            else -> values["summary"].orEmpty().ifBlank { "Z FRAME GENERATOR · READY" }
        }
        return LsfgStatus(
            ready = ready,
            label = label,
            defaultSet = if (hasPerfPack) values["default_precision"].orEmpty() else "vk11",
            fallbackSet = if (hasPerfPack) values["fallback_precision"].orEmpty() else "vk11",
            availableSets = if (hasPerfPack) available else if (hwSupported) "vk11" else "",
            hardwareSupported = hwSupported,
            gpuName = gpuName,
            vulkanApi = vulkanApi,
            engineMode = effectiveMode
        )
    }

    fun pairAndActivate(code: String) {
        container.privilegedBridge.pairAndActivate(code)
    }

    fun pairWithPort(port: Int, code: String) {
        container.privilegedBridge.pairWithManualPort(port, code)
    }

    fun startPairingNotification() {
        container.privilegedBridge.startPairingNotification()
    }

    fun autoConnectEngine() {
        container.privilegedBridge.autoConnect()
    }

    fun connectWithPort(portInput: String) {
        container.privilegedBridge.connectWithManualPort(portInput)
    }

    fun activateRootEngine() {
        container.privilegedBridge.activateRoot()
    }

    fun activateLocalAdbEngine() {
        container.privilegedBridge.activateLocalAdb()
    }

    fun startEngineDiscovery() {
        container.privilegedBridge.startDiscovery()
    }

    fun stopEngineDiscovery() {
        container.privilegedBridge.stopDiscovery()
    }

    private fun unsupportedFrameGenMessage(): String {
        val lsfg = mutableState.value.lsfg
        return if (!lsfg.hardwareSupported) {
            "${lsfg.gpuName.ifBlank { "This GPU" }} lacks required Vulkan 1.1 compute image support"
        } else {
            "Z Frame Generator not ready"
        }
    }

    fun setMultiplierPreset(value: Float) {
        val next = clampMultiplier(value)
        if (next > 1.001f && !mutableState.value.lsfg.ready) {
            mutableState.value = mutableState.value.copy(
                message = unsupportedFrameGenMessage()
            )
            return
        }
        val updated = mutableState.value.settings.copy(
            multiplier = next,
            customMultiplier = false
        )
        applySettings(updated)
    }

    fun selectCustomMultiplier() {
        if (!mutableState.value.lsfg.ready) {
            mutableState.value = mutableState.value.copy(
                message = unsupportedFrameGenMessage()
            )
            return
        }
        val current = mutableState.value.settings
        val base = if (
            current.multiplier in CustomMultiplierMin..MultiplierMax &&
            abs(current.multiplier - 2f) > 0.01f &&
            abs(current.multiplier - 3f) > 0.01f
        ) {
            current.multiplier
        } else {
            2.5f
        }
        applySettings(
            current.copy(
                multiplier = snapMultiplier(base),
                customMultiplier = true
            )
        )
    }

    fun previewMultiplier(value: Float) {
        if (!mutableState.value.lsfg.ready) {
            return
        }
        GameOverlayService.previewMultiplier(snapMultiplier(value))
    }

    fun commitCustomMultiplier(value: Float) {
        if (!mutableState.value.lsfg.ready) {
            mutableState.value = mutableState.value.copy(
                message = unsupportedFrameGenMessage()
            )
            return
        }
        val updated = mutableState.value.settings.copy(
            multiplier = snapMultiplier(value).coerceAtLeast(CustomMultiplierMin),
            customMultiplier = true
        )
        applySettings(updated)
    }

    fun previewSharpness(value: Float) {
        GameOverlayService.previewSharpness(value.coerceIn(0f, 1f))
    }

    fun setSharpness(value: Float) {
        val updated = mutableState.value.settings.copy(sharpness = value.coerceIn(0f, 1f))
        applySettings(updated)
    }

    fun setFlowScale(value: Float) {
        val updated = mutableState.value.settings.copy(flowScale = snapFlowScale(value))
        applySettings(updated)
    }

    fun setHdrEnabled(enabled: Boolean) {
        val updated = mutableState.value.settings.copy(hdrEnabled = enabled)
        applySettings(updated)
    }

    fun previewHdrVibrance(value: Float) {
        if (!mutableState.value.settings.hdrEnabled) {
            return
        }
        GameOverlayService.previewHdrVibrance(value.coerceIn(0f, 1f))
    }

    fun setHdrIntensity(value: Float) {
        val updated = mutableState.value.settings.copy(hdrIntensity = value.coerceIn(0f, 1f))
        applySettings(updated)
    }

    fun applyMetrics(settings: MetricsSettings) {
        mutableState.value = mutableState.value.copy(metrics = settings)
        GameOverlayService.applyMetrics(getApplication(), settings)
    }

    fun applyCrosshair(settings: CrosshairSettings) {
        mutableState.value = mutableState.value.copy(crosshair = settings)
        GameOverlayService.applyCrosshair(getApplication(), settings)
    }

    fun previewCrosshair(settings: CrosshairSettings) {
        mutableState.value = mutableState.value.copy(crosshair = settings)
    }

    fun applyFocus(settings: FocusShieldSettings) {
        mutableState.value = mutableState.value.copy(focus = settings)
        GameOverlayService.applyGlobalFocus(getApplication(), settings)
    }

    fun applyRefreshLock(lock: RefreshRateLock) {
        mutableState.value = mutableState.value.copy(refreshLock = lock)
        GameOverlayService.applyGlobalRefreshLock(getApplication(), lock)
    }

    fun applyBeacon(settings: BeaconSettings) {
        val clamped = settings.copy(opacity = settings.opacity.coerceIn(0.35f, 1f))
        mutableState.value = mutableState.value.copy(beacon = clamped)
        GameOverlayService.applyBeacon(getApplication(), clamped)
    }

    fun setEdge(edge: dev.obsidian.frameforge.overlay.OverlayEdge) {
        val updated = mutableState.value.settings.copy(edge = edge)
        applySettings(updated)
    }

    fun setAnyAppOverlay(enabled: Boolean) {
        mutableState.value = mutableState.value.copy(anyAppOverlay = enabled)
        GameOverlayService.applyAnyAppOverlay(getApplication(), enabled)
    }

    fun previewBeacon(settings: BeaconSettings) {
        val clamped = settings.copy(opacity = settings.opacity.coerceIn(0.35f, 1f))
        mutableState.value = mutableState.value.copy(beacon = clamped)
    }

    fun boosterSetEnabled(packageName: String, enabled: Boolean) {
        container.boosterManager.setEnabled(packageName, enabled)
    }

    fun boosterSelectAll() {
        container.boosterManager.selectAll()
    }

    fun boosterDeselectAll() {
        container.boosterManager.deselectAll()
    }

    fun boosterSetAutoBoost(enabled: Boolean) {
        container.boosterManager.setAutoBoost(enabled)
    }

    fun boosterBoostNow() {
        container.boosterManager.boostNow(excludePackage = "")
    }

    fun boosterRefresh() {
        container.boosterManager.refreshApps()
        container.boosterManager.refreshRunning()
    }

    private fun applySettings(settings: EngineSettings) {
        mutableState.value = mutableState.value.copy(settings = settings, message = "")
        GameOverlayService.applySettings(getApplication(), settings)
    }

    fun startOverlay(context: Context) {
        beginOverlay(context, null)
    }

    fun stopOverlay(context: Context) {
        GameOverlayService.stop(context)
        container.boosterManager.setTargetGame("")
        mutableState.value = mutableState.value.copy(overlayRunning = false)
    }

    fun launchGame(context: Context, game: LibraryApp) {
        mutableState.value = mutableState.value.copy(message = "")
        container.boosterManager.setTargetGame(game.packageName)
        val profile = container.gameProfiles.get(game.packageName)?.takeIf { !it.useGlobalDefaults }
        val autoBoost = if (profile != null) {
            profile.autoBoostOnLaunch
        } else {
            container.boosterManager.state.value.autoBoost
        }
        if (autoBoost) {
            container.boosterManager.boostNow(excludePackage = game.packageName) {
                viewModelScope.launch { launchHiddenAndStart(context, game) }
            }
        } else {
            viewModelScope.launch { launchHiddenAndStart(context, game) }
        }
    }

    private suspend fun launchHiddenAndStart(context: Context, game: LibraryApp) {
        container.systemOverride.beginLaunchGuard()
        withContext(Dispatchers.IO) {
            val service = container.privilegedBridge.service()
            if (service != null && !container.systemOverride.hasPending()) {
                runCatching { service.captureSystemSnapshot() }.getOrNull()?.let { snapshot ->
                    container.systemOverride.saveResting(snapshot, "vm-launch:${game.packageName}")
                }
            }
        }
        if (game.hidden) {
            withContext(Dispatchers.IO) {
                val service = container.privilegedBridge.service()
                if (service != null) {
                    runCatching { service.setPackageHidden(game.packageName, false) }
                }
            }
        }
        beginOverlay(context, game)
    }

    fun consumeConsentRequest() {
        mutableConsent.value = null
    }

    fun onCaptureConsent(context: Context, resultCode: Int, data: Intent?) {
        val game = pendingGame
        pendingGame = null
        if (resultCode != Activity.RESULT_OK || data == null) {
            mutableState.value = mutableState.value.copy(message = "Screen capture consent denied")
            return
        }
        GameOverlayService.start(context, game?.packageName.orEmpty(), resultCode, data)
        mutableState.value = mutableState.value.copy(overlayRunning = true, message = "")
        if (game != null) {
            launchPackageWithFallback(context, game.packageName, game.label)
        }
    }

    private fun beginOverlay(context: Context, game: LibraryApp?) {
        if (!Settings.canDrawOverlays(context)) {
            context.startActivity(
                Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:" + context.packageName)
                ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            )
            mutableState.value = mutableState.value.copy(
                message = "Allow drawing over other apps"
            )
            return
        }
        if (!engineState.value.connected) {
            mutableState.value = mutableState.value.copy(
                message = "Activate the engine before starting"
            )
            return
        }
        if (GameOverlayService.overlayRunning) {
            mutableState.value = mutableState.value.copy(overlayRunning = true, message = "")
            if (game != null) {
                GameOverlayService.start(context, game.packageName)
                launchPackageWithFallback(context, game.packageName, game.label)
            }
            return
        }
        pendingGame = game
        val preferConsent = container.overlayPreferences.preferConsentCapture()
        viewModelScope.launch {
            val granted = acquireSilentCapture()
            if (preferConsent && granted != null) {
                mutableConsent.value = game?.packageName.orEmpty()
            } else if (granted != null && granted.getBinder(KEY_PROJECTION) != null) {
                pendingGame = null
                container.pendingProjection = granted
                GameOverlayService.start(context, game?.packageName.orEmpty())
                mutableState.value = mutableState.value.copy(overlayRunning = true, message = "")
                if (game != null) {
                    launchPackageWithFallback(context, game.packageName, game.label)
                }
            } else if (granted != null) {
                mutableConsent.value = game?.packageName.orEmpty()
            } else {
                pendingGame = null
                mutableState.value = mutableState.value.copy(
                    message = "The privileged daemon could not grant screen capture"
                )
            }
        }
    }

    private suspend fun acquireSilentCapture(): android.os.Bundle? {
        val service = container.privilegedBridge.service() ?: return null
        val granted = withContext(Dispatchers.IO) {
            runCatching {
                service.grantSilentCapture(Process.myUid(), getApplication<FrameForgeApp>().packageName)
            }.getOrNull()
        } ?: return null
        return if (granted.getBoolean(KEY_OK, false)) granted else null
    }

    private fun resolveLaunchIntent(context: Context, packageName: String): Intent? {
        val pm = context.packageManager
        pm.getLaunchIntentForPackage(packageName)?.let { return it }
        val query = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setPackage(packageName)
        val activity = runCatching { pm.queryIntentActivities(query, 0).firstOrNull()?.activityInfo }.getOrNull()
        if (activity != null) {
            return Intent(Intent.ACTION_MAIN)
                .addCategory(Intent.CATEGORY_LAUNCHER)
                .setComponent(ComponentName(activity.packageName, activity.name))
        }
        return runCatching { pm.getLeanbackLaunchIntentForPackage(packageName) }.getOrNull()
    }

    private fun launchPackageWithFallback(context: Context, packageName: String, label: String) {
        viewModelScope.launch {
            var intent: Intent? = null
            for (attempt in 0 until 3) {
                intent = resolveLaunchIntent(context, packageName)
                if (intent != null) {
                    break
                }
                if (attempt < 2) {
                    delay(150L)
                }
            }
            if (intent != null) {
                val flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED
                val startedDirect = runCatching {
                    context.startActivity(Intent(intent).addFlags(flags))
                }.isSuccess
                if (startedDirect) {
                    return@launch
                }
            }
            val daemonOk = withContext(Dispatchers.IO) {
                val service = container.privilegedBridge.service() ?: return@withContext false
                val raw = runCatching { service.launchPackage(packageName) }.getOrNull() ?: return@withContext false
                PrivilegedPayload.parse(raw)["ok"] == "1"
            }
            if (!daemonOk) {
                mutableState.value = mutableState.value.copy(
                    message = "Could not open $label — launch it from your home screen and GameZ will attach automatically"
                )
            }
        }
    }

    fun addApp(packageName: String) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.gameLibrary.add(packageName) }
            refreshLibrary()
        }
    }

    fun removeApp(game: LibraryApp) {
        viewModelScope.launch {
            withContext(Dispatchers.IO) { container.gameLibrary.remove(game.packageName, game.isGame) }
            refreshLibrary()
        }
    }

    fun profileFor(packageName: String): GameProfile {
        val existing = container.gameProfiles.get(packageName)
        if (existing != null) {
            return existing
        }
        return globalSeedProfile(packageName)
    }

    fun globalSeedProfile(packageName: String): GameProfile {
        val engine = container.overlayPreferences.snapshot()
        val crosshair = container.overlayPreferences.crosshairSnapshot()
        return GameProfile(
            useGlobalDefaults = true,
            multiplier = engine.multiplier,
            customMultiplier = engine.customMultiplier,
            flowScale = engine.flowScale,
            sharpness = engine.sharpness,
            hdrEnabled = engine.hdrEnabled,
            hdrIntensity = engine.hdrIntensity,
            refreshRateLock = container.overlayPreferences.refreshLockSnapshot(),
            focus = container.overlayPreferences.focusSnapshot(),
            crosshairEnabled = crosshair.enabled,
            autoBoostOnLaunch = container.boosterManager.state.value.autoBoost,
            hideFromHome = packageName in container.gameLibrary.hiddenPackages()
        )
    }

    fun saveProfile(packageName: String, profile: GameProfile) {
        container.gameProfiles.put(packageName, profile)
        mutableState.value = mutableState.value.copy(
            profiles = mutableState.value.profiles + (packageName to profile)
        )
    }

    fun setHidden(packageName: String, hidden: Boolean) {
        viewModelScope.launch {
            val result = withContext(Dispatchers.IO) {
                val service = container.privilegedBridge.service()
                if (service == null) {
                    null
                } else {
                    runCatching { service.setPackageHidden(packageName, hidden) }.getOrNull()
                }
            }
            val parsed = result?.let { PrivilegedPayload.parse(it) }
            val ok = parsed?.get("ok") == "1"
            if (ok) {
                container.gameLibrary.setHidden(packageName, hidden)
                val existing = container.gameProfiles.get(packageName)
                if (existing != null) {
                    container.gameProfiles.put(packageName, existing.copy(hideFromHome = hidden))
                }
                mutableState.value = mutableState.value.copy(
                    message = if (hidden) "Hidden from Home & Drawer" else "Restored to Home & Drawer"
                )
            } else {
                val error = parsed?.get("error").orEmpty().ifBlank { "daemon_unavailable" }
                val detail = parsed?.get("message").orEmpty().replace('_', ' ')
                mutableState.value = mutableState.value.copy(
                    message = when {
                        error == "protected_package" -> "System apps cannot be hidden"
                        detail.isNotBlank() && detail != "protected package" -> detail
                        else -> "Hide failed · $error"
                    }
                )
            }
            refreshLibrary()
        }
    }

    fun restoreAllHidden() {
        viewModelScope.launch {
            val hidden = container.gameLibrary.hiddenPackages()
            if (hidden.isEmpty()) {
                return@launch
            }
            val restored = withContext(Dispatchers.IO) {
                var count = 0
                val service = container.privilegedBridge.service()
                if (service != null) {
                    hidden.forEach { pkg ->
                        val result = runCatching { service.setPackageHidden(pkg, false) }.getOrNull()
                        val ok = result != null && PrivilegedPayload.parse(result)["ok"] == "1"
                        if (ok) {
                            container.gameLibrary.setHidden(pkg, false)
                            count += 1
                        }
                    }
                }
                count
            }
            if (container.gameLibrary.hiddenPackages().isEmpty()) {
                container.gameLibrary.clearHidden()
            }
            mutableState.value = mutableState.value.copy(
                message = if (restored > 0) "Restored $restored hidden apps" else "Nothing restored"
            )
            refreshLibrary()
        }
    }

    class Factory(private val application: FrameForgeApp) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T =
            DashboardViewModel(application) as T
    }

    private companion object {
        const val KEY_OK = "ok"
        const val KEY_PROJECTION = "projection"
        const val AUTO_UPDATE_CHECK_COOLDOWN_MS = 600_000L
    }
}
