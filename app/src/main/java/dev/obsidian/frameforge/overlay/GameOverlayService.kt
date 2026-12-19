package dev.obsidian.frameforge.overlay

import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.content.res.Configuration
import android.graphics.PixelFormat
import android.hardware.HardwareBuffer
import android.hardware.SyncFence
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.PowerManager
import android.os.Process
import android.os.SystemClock
import android.provider.Settings
import android.util.DisplayMetrics
import android.util.Log
import android.view.Display
import android.view.Gravity
import android.view.Surface
import android.view.SurfaceControl
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import android.view.WindowManager
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dev.obsidian.frameforge.FrameForgeApp
import dev.obsidian.frameforge.R
import dev.obsidian.frameforge.booster.BoosterManager
import dev.obsidian.frameforge.data.FocusShieldSettings
import dev.obsidian.frameforge.data.GameLibraryStore
import dev.obsidian.frameforge.data.GameProfile
import dev.obsidian.frameforge.data.GameProfileStore
import dev.obsidian.frameforge.data.RefreshRateLock
import dev.obsidian.frameforge.nativebridge.GpuTier
import dev.obsidian.frameforge.nativebridge.NativeProbe
import dev.obsidian.frameforge.shizuku.BatteryTelemetry
import dev.obsidian.frameforge.shizuku.PrivilegedPayload
import dev.obsidian.frameforge.shizuku.SystemMetrics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File
import java.time.Duration
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

enum class OverlayState {
    ACTIVE_IN_GAME,
    PAUSED_SYSTEM_UI,
    PAUSED_BACKGROUND
}

class GameOverlayService : Service() {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var overlayContext: Context
    private lateinit var windowManager: WindowManager
    private lateinit var powerManager: PowerManager
    private lateinit var keyguardManager: KeyguardManager
    private lateinit var preferences: OverlayPreferences
    private var mainHandler: Handler? = null
    private var frameThread: HandlerThread? = null
    private var frameHandler: Handler? = null
    private var captureThread: HandlerThread? = null
    private var captureHandler: Handler? = null
    private var displayManager: DisplayManager? = null
    private var displayListener: DisplayManager.DisplayListener? = null
    private var screenReceiver: BroadcastReceiver? = null
    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var portraitReader: ImageReader? = null
    private var landscapeReader: ImageReader? = null
    private var activeReader: ImageReader? = null
    private var surfaceView: SurfaceView? = null
    private var overlayWindows: OverlayWindows? = null
    private var telemetryJob: Job? = null
    private var metricsJob: Job? = null
    private var fpsQueryJob: Job? = null
    private var settings = EngineSettings()
    @Volatile
    private var systemMetrics = SystemMetrics()
    private val fallbackFps = SurfaceFlingerFpsTracker()
    private val fallbackIntervals = ArrayDeque<Float>()
    private val cachedGamePackages = java.util.concurrent.ConcurrentHashMap<String, Boolean>()
    private val packageChecksInFlight = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    private val sessionTargetPackages = java.util.concurrent.ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var overrideStatus = ""
    private lateinit var gameProfiles: GameProfileStore
    private lateinit var gameLibrary: GameLibraryStore
    private lateinit var sessionStore: SessionHistoryStore
    private lateinit var sessionTracker: SessionTracker
    private lateinit var systemOverride: SystemOverrideManager
    @Volatile
    private var activeGamePackage = ""
    @Volatile
    private var activeGameLabel = ""
    @Volatile
    private var activeProfile: GameProfile? = null
    @Volatile
    private var activeProfileCustom = false
    @Volatile
    private var effectiveCrosshair = CrosshairSettings()
    private var pendingRehidePackage = ""
    private var pendingRehideRunnable: Runnable? = null
    private var lastRestingSnapshotAt = 0L
    private var targetPackage = ""
    private var homePackage = ""
    private var captureWidth = 0
    private var captureHeight = 0
    private var settling = true
    private var gateBase = -1f
    private var nativeFps = 0f
    private var effectiveMultiplier = 1.0f
    private var stopping = false
    private var reacquiring = false
    private var lastDiagnosticAt = 0L
    private var alphaFlips = 0
    @Volatile
    private var surfaceRevealed = false
    @Volatile
    private var overlayExclusionApplied = false
    @Volatile
    private var surfaceAttachedAtMs = 0L
    @Volatile
    private var blackAfterRevealSinceMs = 0L
    @Volatile
    private var blackScreenTripped = false
    @Volatile
    private var compositorFailureReason = ""
    @Volatile
    private var emptyFenceCount = 0L
    @Volatile
    private var fenceTimeoutCount = 0L
    @Volatile
    private var submittedFrameCount = 0L
    @Volatile
    private var imageAvailableCount = 0L
    @Volatile
    private var vdRetriedForZeroFrames = false
    @Volatile
    private var projectionPendingReacquire = false
    @Volatile
    private var projectionUsedConsent = false
    @Volatile
    private var projectionInstalledAtMs = 0L
    @Volatile
    private var projectionHadFrames = false
    @Volatile
    private var zeroFrameSilentStops = 0
    @Volatile
    private var quickExternalStops = 0
    private var lowRefreshStreak = 0
    private var lastRefreshReassertAtMs = 0L
    private var refreshReassertCount = 0
    @Volatile
    private var overloadBypassActive = false
    private var overloadStreakTicks = 0
    @Volatile
    private var refreshCapBypassActive = false
    private var refreshCapStreakTicks = 0
    @Volatile
    private var overlayState = OverlayState.PAUSED_BACKGROUND
    private var fallbackJob: Job? = null
    private var notificationPaused = false
    @Volatile
    private var lastForegroundPackage = ""
    private var lastSystemUiOverlay = false
    private val pendingImagesLock = Any()
    private val pendingImages = ArrayDeque<PendingImage>()
    private var nextCopyToken = 1L
    private class PendingImage(val token: Long, val image: Image)
    private val attachRetry = object : Runnable {
        override fun run() {
            if (!overlayRunning || stopping || overlayState != OverlayState.ACTIVE_IN_GAME) {
                return
            }
            if (!isCompositorNeeded(settings) || blackScreenTripped) {
                return
            }
            if (surfaceView != null) {
                return
            }
            if (!reattachSurface()) {
                mainHandler?.postDelayed(this, ATTACH_RETRY_MILLIS)
                return
            }
            if (overlayWindows == null) {
                prepareOverlayWindows()
            }
            overlayWindows?.setPaused(false)
        }
    }

    @Volatile
    private var compositor = 0L

    override fun onCreate() {
        super.onCreate()
        displayManager = getSystemService(DisplayManager::class.java)
        val defaultDisplay = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)
        overlayContext = if (defaultDisplay != null) {
            runCatching {
                createWindowContext(defaultDisplay, WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY, null)
            }.getOrDefault(this)
        } else {
            this
        }
        windowManager = overlayContext.getSystemService(WindowManager::class.java)
        powerManager = getSystemService(PowerManager::class.java)
        keyguardManager = getSystemService(KeyguardManager::class.java)
        preferences = (application as FrameForgeApp).container.overlayPreferences
        val appContainer = (application as FrameForgeApp).container
        gameProfiles = appContainer.gameProfiles
        gameLibrary = appContainer.gameLibrary
        sessionStore = appContainer.sessionHistory
        sessionTracker = appContainer.sessionTracker
        systemOverride = appContainer.systemOverride
        mainHandler = Handler(Looper.getMainLooper())
        val thread = HandlerThread("gamez-frames", Process.THREAD_PRIORITY_URGENT_AUDIO)
        thread.start()
        frameThread = thread
        frameHandler = Handler(thread.looper)
        val capture = HandlerThread("gamez-capture", Process.THREAD_PRIORITY_URGENT_DISPLAY)
        capture.start()
        captureThread = capture
        captureHandler = Handler(capture.looper)
        registerScreenOffReceiver()
        activeInstance = this
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopEngine("notification")
                return START_NOT_STICKY
            }
            ACTION_START -> {
                if (overlayRunning) {
                    val requested = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
                    if (requested.isNotBlank()) {
                        sessionTargetPackages.add(requested)
                    }
                    if (requested != targetPackage) {
                        targetPackage = requested
                        preferences.writeTargetPackage(requested)
                        (application as FrameForgeApp).container.boosterManager.setTargetGame(requested)
                    }
                    (application as FrameForgeApp).container.privilegedBridge.armEngine()
                    applySettings(preferences.snapshot())
                    evaluateActiveState()
                    return START_STICKY
                }
                targetPackage = intent.getStringExtra(EXTRA_PACKAGE).orEmpty()
                if (targetPackage.isNotBlank()) {
                    sessionTargetPackages.add(targetPackage)
                }
                preferences.writeTargetPackage(targetPackage)
                (application as FrameForgeApp).container.privilegedBridge.armEngine()
                settings = preferences.snapshot()
                startForegroundNotification(mediaProjection = false)
                scope.launch { begin(intent) }
                return START_STICKY
            }
            null -> {
                if (!overlayRunning) {
                    targetPackage = preferences.engineTargetPackage()
                    if (targetPackage.isNotBlank()) {
                        sessionTargetPackages.add(targetPackage)
                    }
                    settings = preferences.snapshot()
                    startForegroundNotification(mediaProjection = false)
                    scope.launch { begin(null) }
                }
            }
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private suspend fun begin(intent: Intent?) {
        homePackage = withContext(Dispatchers.IO) {
            runCatching {
                packageManager.resolveActivity(
                    Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME),
                    android.content.pm.PackageManager.MATCH_DEFAULT_ONLY
                )?.activityInfo?.packageName.orEmpty()
            }.getOrDefault("")
        }
        withContext(Dispatchers.IO) { LsfgAssets.ensureSynced(applicationContext) }
        startForegroundNotification(mediaProjection = false)
        val source = projectionSource(intent)
        if (source == null) {
            Log.e(TAG, "media projection unavailable")
            if (intent != null) {
                (application as FrameForgeApp).container.privilegedBridge.disarm()
            }
            stopSelf()
            return
        }
        startForegroundNotification(mediaProjection = true)
        if (!installProjection(source)) {
            Log.e(TAG, "media projection could not be started")
            if (intent != null) {
                (application as FrameForgeApp).container.privilegedBridge.disarm()
            }
            stopSelf()
            return
        }
        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "overlay permission unavailable")
            stopSelf()
            return
        }
        effectiveCrosshair = preferences.crosshairSnapshot()
        prepareOverlayWindows()
        attachDisplayListener()
        overlayRunning = true
        overlayState = OverlayState.PAUSED_BACKGROUND
        notificationPaused = false
        lastForegroundPackage = ""
        lastSystemUiOverlay = false
        startForegroundFallback()
        startTelemetry()
        startSystemMetrics()
        restoreSystemOverridesAsync()
        evaluateActiveState()
        captureRestingSnapshotIfSafe()
    }

    private fun installProjection(source: ProjectionSource): Boolean {
        val mediaProjection = createProjection(source) ?: return false
        projection = mediaProjection
        projectionUsedConsent = source.fromConsent
        projectionInstalledAtMs = SystemClock.elapsedRealtime()
        projectionHadFrames = false
        projectionPendingReacquire = false
        imageAvailableCount = 0L
        vdRetriedForZeroFrames = false
        val callback = object : MediaProjection.Callback() {
            override fun onStop() {
                val unexpected = !stopping
                Log.w(
                    TAG,
                    "MediaProjection.Callback.onStop reason=${if (unexpected) "external-stop" else "expected"} " +
                        "stopping=$stopping target=$targetPackage capture=${captureWidth}x${captureHeight} " +
                        "overlayRunning=$overlayRunning hadFrames=$projectionHadFrames usedConsent=$projectionUsedConsent"
                )
                if (unexpected) {
                    handleProjectionLost()
                }
            }
        }
        projectionCallback = callback
        mediaProjection.registerCallback(callback, mainHandler)
        createReaders()
        createVirtualDisplay()
        return true
    }

    private suspend fun queryActiveProjectionOwner(): String? {
        val service = (application as FrameForgeApp).container.privilegedBridge.service() ?: return null
        return withContext(Dispatchers.IO) {
            runCatching {
                PrivilegedPayload.parse(service.queryActiveProjectionPackage())["package"]
            }.getOrNull()
        }
    }

    private fun handleProjectionLost() {
        if (stopping || reacquiring) {
            return
        }
        reacquiring = true
        val hadFrames = projectionHadFrames
        val usedConsent = projectionUsedConsent
        val installedAt = projectionInstalledAtMs
        val elapsedMs = if (installedAt > 0L) SystemClock.elapsedRealtime() - installedAt else Long.MAX_VALUE
        releaseCapture()
        scope.launch {
            delay(PROJECTION_OWNER_SETTLE_MILLIS)
            if (stopping || !overlayRunning) {
                reacquiring = false
                return@launch
            }
            val owner = queryActiveProjectionOwner()
            val action = decideProjectionStopAction(
                stopping = stopping,
                overlayRunning = overlayRunning,
                state = overlayState,
                activeExternalOwner = owner,
                ownPackage = packageName,
                usedConsent = usedConsent,
                hadFrames = hadFrames,
                elapsedSinceInstallMs = elapsedMs,
                zeroFrameSilentStops = zeroFrameSilentStops,
                quickExternalStops = quickExternalStops
            )
            when (action) {
                ProjectionStopAction.IGNORE -> {
                    reacquiring = false
                    return@launch
                }
                ProjectionStopAction.YIELD_EXTERNAL_RECORDER -> {
                    reacquiring = false
                    Log.i(TAG, "yielding projection to external recorder owner=${owner.orEmpty()} quickStops=$quickExternalStops")
                    stopEngine("screen-recording-active")
                    return@launch
                }
                ProjectionStopAction.FALLBACK_CONSENT_CAPTURE -> {
                    reacquiring = false
                    preferences.writePreferConsentCapture(true)
                    Log.w(TAG, "silent capture rejected with 0 frames; switching to user consent")
                    stopEngine("consent-capture-required")
                    return@launch
                }
                ProjectionStopAction.STOP_CONSENT_REVOKED -> {
                    reacquiring = false
                    Log.w(TAG, "consent capture stopped with 0 frames")
                    stopEngine("consent-capture-revoked")
                    return@launch
                }
                ProjectionStopAction.DEFER_UNTIL_IN_GAME -> {
                    if (!usedConsent && !hadFrames) {
                        zeroFrameSilentStops += 1
                    }
                    if (elapsedMs < QUICK_EXTERNAL_STOP_WINDOW_MILLIS) {
                        quickExternalStops += 1
                    }
                    projectionPendingReacquire = true
                    reacquiring = false
                    Log.i(TAG, "projection stopped while paused; deferring reacquire state=$overlayState")
                    detachSurfaceForPause()
                    return@launch
                }
                ProjectionStopAction.REACQUIRE_SILENT -> {
                    if (!usedConsent && !hadFrames) {
                        zeroFrameSilentStops += 1
                    }
                    if (elapsedMs < QUICK_EXTERNAL_STOP_WINDOW_MILLIS) {
                        quickExternalStops += 1
                    }
                }
            }
            val delays = longArrayOf(
                PROJECTION_REACQUIRE_DELAY_MILLIS,
                800L,
                1500L,
                2500L
            )
            var reacquired = false
            for ((index, waitMs) in delays.withIndex()) {
                delay(waitMs)
                if (stopping || !overlayRunning) {
                    reacquiring = false
                    return@launch
                }
                val retryOwner = queryActiveProjectionOwner()
                if (!retryOwner.isNullOrBlank() && retryOwner != packageName) {
                    reacquiring = false
                    Log.i(TAG, "yielding projection during retry to owner=$retryOwner")
                    stopEngine("screen-recording-active")
                    return@launch
                }
                if (overlayState != OverlayState.ACTIVE_IN_GAME) {
                    projectionPendingReacquire = true
                    reacquiring = false
                    Log.i(TAG, "deferring projection retry while paused state=$overlayState")
                    return@launch
                }
                val source = projectionSource(null)
                if (source != null && installProjection(source)) {
                    reacquired = true
                    Log.i(TAG, "projection reacquired silently attempt=${index + 1}")
                    mainHandler?.post { handleOrientation() }
                    break
                }
                Log.w(TAG, "projection reacquire attempt=${index + 1} failed")
            }
            reacquiring = false
            if (!reacquired && !stopping && overlayRunning) {
                if (!usedConsent && !hadFrames) {
                    preferences.writePreferConsentCapture(true)
                    stopEngine("consent-capture-required")
                } else {
                    stopEngine("projection-external-stop")
                }
            }
        }
    }

    private fun reacquireDeferredProjectionIfNeeded() {
        if (!projectionPendingReacquire || projection != null || reacquiring || stopping || !overlayRunning) {
            return
        }
        reacquiring = true
        scope.launch {
            val owner = queryActiveProjectionOwner()
            if (!owner.isNullOrBlank() && owner != packageName) {
                reacquiring = false
                Log.i(TAG, "external recorder active on resume owner=$owner")
                stopEngine("screen-recording-active")
                return@launch
            }
            if (stopping || !overlayRunning || overlayState != OverlayState.ACTIVE_IN_GAME) {
                reacquiring = false
                return@launch
            }
            val source = projectionSource(null)
            val installed = source != null && installProjection(source)
            reacquiring = false
            if (installed) {
                Log.i(TAG, "deferred projection reacquired on return to game")
                mainHandler?.post {
                    if (!stopping && overlayRunning && overlayState == OverlayState.ACTIVE_IN_GAME) {
                        syncCaptureOrientation()
                        handleOrientation()
                        if (isCompositorNeeded(settings) && surfaceView == null && !blackScreenTripped && !reattachSurface()) {
                            mainHandler?.postDelayed(attachRetry, ATTACH_RETRY_MILLIS)
                        }
                    }
                }
            } else if (!stopping && overlayRunning) {
                if (zeroFrameSilentStops >= 1) {
                    preferences.writePreferConsentCapture(true)
                    stopEngine("consent-capture-required")
                } else {
                    stopEngine("projection-external-stop")
                }
            }
        }
    }

    private fun retryAttachIfNeeded() {
        if (!overlayRunning || stopping || overlayState != OverlayState.ACTIVE_IN_GAME) {
            return
        }
        if (surfaceView != null || !Settings.canDrawOverlays(this)) {
            return
        }
        if (!reattachSurface()) {
            mainHandler?.removeCallbacks(attachRetry)
            mainHandler?.postDelayed(attachRetry, ATTACH_RETRY_MILLIS)
        }
    }

    private fun buildNotification(paused: Boolean): android.app.Notification {
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, GameOverlayService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_gamez_logo)
            .setContentTitle(
                if (paused) "GameZ · Paused" else getString(R.string.overlay_notification_title)
            )
            .setContentText(
                if (paused) "Returns automatically in game"
                else getString(R.string.overlay_notification_text)
            )
            .setOngoing(true)
            .addAction(0, getString(R.string.overlay_notification_stop), stopIntent)
            .build()
    }

    private fun updateNotification(paused: Boolean) {
        if (notificationPaused == paused) {
            return
        }
        notificationPaused = paused
        runCatching {
            val manager = getSystemService(NotificationManager::class.java)
            manager.notify(NOTIFICATION_ID, buildNotification(paused))
        }
    }

    private fun startForegroundNotification(mediaProjection: Boolean) {
        val manager = getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(
            NotificationChannel(
                CHANNEL_ID,
                getString(R.string.overlay_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
        )
        val notification = buildNotification(false)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            runCatching {
                startForeground(NOTIFICATION_ID, notification, foregroundType(mediaProjection))
            }.onFailure { error ->
                Log.e(TAG, "foreground type rejected", error)
                startForeground(NOTIFICATION_ID, notification)
            }
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun foregroundType(mediaProjection: Boolean): Int {
        var type = 0
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
        }
        if (mediaProjection) {
            type = type or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
        }
        return type
    }

    private fun projectionSource(intent: Intent?): ProjectionSource? {
        if (intent != null) {
            val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            val resultData = intent.getParcelableExtra<Intent>(EXTRA_RESULT_DATA)
            if (resultCode == Activity.RESULT_OK && resultData != null) {
                return ProjectionSource(resultCode, resultData, fromConsent = true)
            }
        }
        val container = (application as FrameForgeApp).container
        val cached = container.pendingProjection
        container.pendingProjection = null
        if (cached != null && cached.getBoolean(KEY_OK, false)) {
            val cachedBinder = cached.getBinder(KEY_PROJECTION)
            if (cachedBinder != null) {
                return ProjectionSource(Activity.RESULT_OK, projectionIntent(cachedBinder), fromConsent = false)
            }
        }
        val service = container.privilegedBridge.service()
        if (service == null) {
            Log.e(TAG, "silent capture requires the privileged daemon")
            return null
        }
        val granted = runCatching {
            service.grantSilentCapture(Process.myUid(), packageName)
        }.onFailure { error ->
            Log.e(TAG, "silent capture binder failed", error)
        }.getOrNull() ?: return null
        if (!granted.getBoolean(KEY_OK, false)) {
            Log.e(TAG, "silent capture denied ${granted.getString(KEY_ERROR, "")}")
            return null
        }
        val binder = granted.getBinder(KEY_PROJECTION) ?: return null
        return ProjectionSource(Activity.RESULT_OK, projectionIntent(binder), fromConsent = false)
    }

    private fun projectionIntent(binder: android.os.IBinder): Intent {
        val extras = Bundle()
        extras.putBinder(EXTRA_MEDIA_PROJECTION, binder)
        return Intent().putExtras(extras)
    }

    private fun createProjection(source: ProjectionSource): MediaProjection? {
        val manager = getSystemService(MediaProjectionManager::class.java)
        return runCatching { manager.getMediaProjection(source.resultCode, source.resultData) }
            .onFailure { error -> Log.e(TAG, "projection rejected", error) }
            .getOrNull()
    }

    private data class ProjectionSource(
        val resultCode: Int,
        val resultData: Intent,
        val fromConsent: Boolean
    )

    private fun createReaders(extraUsage: Long = 0L) {
        val (width, height) = physicalScreenSize()
        val longEdge = max(width, height)
        val shortEdge = min(width, height)
        portraitReader = createReader(shortEdge, longEdge, extraUsage)
        landscapeReader = createReader(longEdge, shortEdge, extraUsage)
    }

    private fun createReader(width: Int, height: Int, extraUsage: Long = 0L): ImageReader {
        val reader = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ImageReader.newInstance(
                width,
                height,
                PixelFormat.RGBA_8888,
                READER_IMAGES,
                HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or extraUsage
            )
        } else {
            ImageReader.newInstance(width, height, PixelFormat.RGBA_8888, READER_IMAGES)
        }
        reader.setOnImageAvailableListener({ source -> submitFrame(source) }, captureHandler)
        return reader
    }

    private fun swapCaptureReaders(extraUsage: Long) {
        val (width, height) = physicalScreenSize()
        val longEdge = max(width, height)
        val shortEdge = min(width, height)
        val oldPortrait = portraitReader
        val oldLandscape = landscapeReader
        val newPortrait = createReader(shortEdge, longEdge, extraUsage)
        val newLandscape = createReader(longEdge, shortEdge, extraUsage)
        val targetReader = if (width >= height) newLandscape else newPortrait
        portraitReader = newPortrait
        landscapeReader = newLandscape
        activeReader = targetReader
        captureWidth = width
        captureHeight = height
        val existingDisplay = virtualDisplay
        if (existingDisplay != null) {
            runCatching {
                existingDisplay.surface = null
                existingDisplay.resize(width, height, resources.displayMetrics.densityDpi)
                existingDisplay.surface = targetReader.surface
            }.onFailure { error -> Log.e(TAG, "virtual display reader swap failed", error) }
        } else {
            createVirtualDisplay()
        }
        oldPortrait?.setOnImageAvailableListener(null, null)
        oldLandscape?.setOnImageAvailableListener(null, null)
        runCatching { oldPortrait?.close() }
        runCatching { oldLandscape?.close() }
    }

    private fun recreateCaptureForZeroFrames() {
        if (projection == null) {
            return
        }
        swapCaptureReaders(HardwareBuffer.USAGE_GPU_COLOR_OUTPUT)
        Log.w(TAG, "recreated capture readers with GPU color output usage ${captureWidth}x${captureHeight} vd=${virtualDisplay != null}")
    }

    private fun drainPendingImages(handle: Long) {
        val done = if (handle == 0L) {
            Long.MAX_VALUE
        } else {
            runCatching { NativeProbe.nativeCompletedCopyToken(handle) }.getOrDefault(0L)
        }
        val drained = ArrayList<Image>()
        synchronized(pendingImagesLock) {
            while (pendingImages.isNotEmpty() && pendingImages.first().token <= done) {
                drained.add(pendingImages.removeFirst().image)
            }
        }
        for (image in drained) {
            runCatching { image.close() }
        }
    }

    private fun closeAllPendingImages() {
        val drained = ArrayList<Image>()
        synchronized(pendingImagesLock) {
            while (pendingImages.isNotEmpty()) {
                drained.add(pendingImages.removeFirst().image)
            }
        }
        for (image in drained) {
            runCatching { image.close() }
        }
    }

    private fun submitFrame(source: ImageReader) {
        val image = runCatching { source.acquireLatestImage() }.getOrNull() ?: return
        imageAvailableCount += 1
        val handle = compositor
        drainPendingImages(handle)
        if (handle == 0L || overlayState != OverlayState.ACTIVE_IN_GAME ||
            Build.VERSION.SDK_INT < Build.VERSION_CODES.P
        ) {
            runCatching { image.close() }
            return
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val fence = runCatching { image.fence }.getOrNull()
            if (fence != null) {
                val valid = runCatching { fence.isValid }.getOrDefault(false)
                if (!valid) {
                    emptyFenceCount += 1
                }
                val signaled = isProducerFenceReady(valid) {
                    runCatching { fence.await(Duration.ofMillis(PRODUCER_FENCE_TIMEOUT_MILLIS)) }
                        .getOrDefault(false)
                }
                runCatching { fence.close() }
                if (!signaled) {
                    fenceTimeoutCount += 1
                    runCatching { image.close() }
                    return
                }
            }
        }
        var handedOff = false
        var entry: PendingImage? = null
        try {
            val buffer = image.hardwareBuffer
            if (buffer != null) {
                val created = synchronized(pendingImagesLock) {
                    if (pendingImages.size < MAX_IN_FLIGHT_COPIES) {
                        val item = PendingImage(nextCopyToken++, image)
                        pendingImages.addLast(item)
                        item
                    } else {
                        null
                    }
                }
                if (created != null) {
                    entry = created
                    NativeProbe.nativeSubmitHardwareBuffer(handle, buffer, image.timestamp, created.token)
                    submittedFrameCount += 1
                    projectionHadFrames = true
                    zeroFrameSilentStops = 0
                    quickExternalStops = 0
                    handedOff = true
                }
                buffer.close()
            }
        } catch (error: Throwable) {
            Log.e(TAG, "frame submit failed", error)
        } finally {
            if (!handedOff) {
                val created = entry
                if (created != null) {
                    synchronized(pendingImagesLock) {
                        if (pendingImages.remove(created)) {
                            created.image.close()
                        }
                    }
                } else {
                    runCatching { image.close() }
                }
            }
        }
    }

    private fun createVirtualDisplay() {
        val (width, height) = physicalScreenSize()
        val initialReader = readerFor(width, height) ?: portraitReader ?: return
        activeReader = initialReader
        captureWidth = width
        captureHeight = height
        virtualDisplay = runCatching {
            projection?.createVirtualDisplay(
                VIRTUAL_DISPLAY_NAME,
                width,
                height,
                resources.displayMetrics.densityDpi,
                DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
                initialReader.surface,
                null,
                frameHandler
            )
        }.onFailure { error -> Log.e(TAG, "virtual display failed", error) }.getOrNull()
        Log.i(TAG, "capture ${width}x${height}")
    }

    private fun readerFor(width: Int, height: Int): ImageReader? =
        if (width >= height) landscapeReader else portraitReader

    private fun physicalScreenSize(): Pair<Int, Int> {
        val raw = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = windowManager.maximumWindowMetrics.bounds
            bounds.width() to bounds.height()
        } else {
            val metrics = DisplayMetrics()
            @Suppress("DEPRECATION")
            windowManager.defaultDisplay.getRealMetrics(metrics)
            metrics.widthPixels to metrics.heightPixels
        }
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY) ?: return raw
        val mode = runCatching { display.mode }.getOrNull()
        val rotation = runCatching { display.rotation }.getOrDefault(Surface.ROTATION_0)
        return resolveOrientedSize(
            raw.first,
            raw.second,
            mode?.physicalWidth ?: 0,
            mode?.physicalHeight ?: 0,
            rotation
        )
    }

    private fun isCompositorNeeded(current: EngineSettings): Boolean {
        val fgSupported = runCatching { GpuTier.resolve(applicationContext).frameGenSupported }.getOrDefault(true)
        return (current.multiplier > 1.001f && fgSupported) ||
            current.sharpness > 0.0001f ||
            (current.hdrEnabled && current.hdrIntensity > 0.0001f)
    }

    private fun targetOverlayRefreshHz(): Float {
        val profile = activeProfile
        val custom = activeProfileCustom && profile != null
        val lockHz = if (custom) {
            profile?.refreshRateLock?.hz ?: 0
        } else {
            preferences.refreshLockSnapshot().hz
        }
        val fgSupported = runCatching { GpuTier.resolve(applicationContext).frameGenSupported }.getOrDefault(true)
        return when {
            lockHz > 0 -> lockHz.toFloat()
            settings.multiplier > 1.001f && fgSupported -> maxDisplayRefreshHz().toFloat()
            else -> 0f
        }
    }

    private fun preferredDisplayModeIdFor(targetHz: Float): Int {
        if (targetHz <= 1f) {
            return 0
        }
        val display = displayManager?.getDisplay(Display.DEFAULT_DISPLAY) ?: return 0
        val active = runCatching { display.mode }.getOrNull() ?: return 0
        val modes = runCatching { display.supportedModes }.getOrNull().orEmpty()
        val sameRes = modes.filter {
            it.physicalWidth == active.physicalWidth && it.physicalHeight == active.physicalHeight
        }
        if (sameRes.isEmpty()) {
            return 0
        }
        val maxHz = sameRes.maxOfOrNull { it.refreshRate } ?: 0f
        if (targetHz >= maxHz - 1f) {
            return sameRes.maxByOrNull { it.refreshRate }?.modeId ?: 0
        }
        val closest = sameRes.minByOrNull { abs(it.refreshRate - targetHz) } ?: return 0
        return if (abs(closest.refreshRate - targetHz) <= 2.5f) closest.modeId else 0
    }

    private fun applySurfaceFrameRate(surface: Surface?, view: SurfaceView? = surfaceView) {
        if (surface == null || !surface.isValid) {
            return
        }
        val hz = targetOverlayRefreshHz()
        val compatibility = if (hz > 1f) {
            Surface.FRAME_RATE_COMPATIBILITY_FIXED_SOURCE
        } else {
            Surface.FRAME_RATE_COMPATIBILITY_DEFAULT
        }
        runCatching {
            surface.setFrameRate(
                hz,
                compatibility,
                Surface.CHANGE_FRAME_RATE_ALWAYS
            )
        }
        runCatching {
            val control = view?.surfaceControl
            if (control != null && control.isValid) {
                SurfaceControl.Transaction()
                    .setFrameRate(control, hz, compatibility, Surface.CHANGE_FRAME_RATE_ALWAYS)
                    .apply()
            }
        }
    }

    private fun appOverlaySurfaceParams(width: Int, height: Int, alpha: Float): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_LAYOUT_NO_LIMITS or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            this.alpha = alpha.coerceIn(0f, 1f)
            gravity = Gravity.TOP or Gravity.START
            val hz = targetOverlayRefreshHz()
            if (hz > 1f) {
                preferredRefreshRate = hz
                val modeId = preferredDisplayModeIdFor(hz)
                if (modeId != 0) {
                    preferredDisplayModeId = modeId
                }
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                fitInsetsTypes = 0
                fitInsetsSides = 0
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }

    private fun removeOverlaySurface(view: SurfaceView) {
        runCatching { windowManager.removeViewImmediate(view) }
    }

    private fun applySurfaceControlAlpha(view: SurfaceView, alpha: Float) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return
        }
        runCatching {
            val control = view.surfaceControl
            if (control != null && control.isValid) {
                SurfaceControl.Transaction()
                    .setAlpha(control, alpha.coerceIn(0f, 1f))
                    .apply()
            }
        }
    }

    private fun setCompositorAlpha(view: SurfaceView, alpha: Float) {
        val clamped = alpha.coerceIn(0f, 1f)
        view.alpha = clamped
        applySurfaceControlAlpha(view, clamped)
        val (width, height) = physicalScreenSize()
        runCatching { windowManager.updateViewLayout(view, appOverlaySurfaceParams(width, height, clamped)) }
        surfaceRevealed = clamped >= 0.99f
        if (clamped >= 0.99f) {
            applyOverlayExclusion(view, forceOpaque = true)
            view.post {
                if (surfaceView === view && surfaceRevealed) {
                    applyOverlayExclusion(view, forceOpaque = true)
                }
            }
        }
    }

    private fun reattachSurface(): Boolean {
        if (!Settings.canDrawOverlays(this)) {
            Log.e(TAG, "overlay permission unavailable")
            return false
        }
        val previous = surfaceView
        if (previous != null) {
            surfaceView = null
            removeOverlaySurface(previous)
        }
        surfaceRevealed = false
        overlayExclusionApplied = false
        blackAfterRevealSinceMs = 0L
        blackScreenTripped = false
        compositorFailureReason = ""
        surfaceAttachedAtMs = SystemClock.elapsedRealtime()
        imageAvailableCount = 0L
        vdRetriedForZeroFrames = false
        val view = SurfaceView(overlayContext).apply {
            holder.setFormat(PixelFormat.OPAQUE)
        }
        view.alpha = 0f
        surfaceView = view
        view.holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(holder: SurfaceHolder) {
                if (surfaceView !== view) {
                    return
                }
                if (!surfaceRevealed) {
                    applySurfaceControlAlpha(view, 0f)
                }
                overlayExclusionApplied = applyOverlayExclusion(view)
                applySurfaceFrameRate(holder.surface)
                val (physW, physH) = physicalScreenSize()
                val surfaceW = view.width.takeIf { it > 0 } ?: physW
                val surfaceH = view.height.takeIf { it > 0 } ?: physH
                frameHandler?.post {
                    if (surfaceView !== view) {
                        return@post
                    }
                    val handle = compositor
                    if (handle != 0L) {
                        val resumed = runCatching {
                            NativeProbe.nativeResumeSurface(handle, holder.surface, surfaceW, surfaceH)
                        }.getOrDefault(false)
                        if (!resumed) {
                            Log.w(TAG, "surface resume failed; recreating compositor")
                            destroyCompositor()
                            createCompositor(holder.surface, surfaceW, surfaceH)
                        }
                    } else {
                        createCompositor(holder.surface, surfaceW, surfaceH)
                    }
                }
            }

            override fun surfaceChanged(holder: SurfaceHolder, format: Int, width: Int, height: Int) {
                if (surfaceView !== view || width <= 0 || height <= 0) {
                    return
                }
                if (!surfaceRevealed) {
                    applySurfaceControlAlpha(view, 0f)
                }
                overlayExclusionApplied = applyOverlayExclusion(view)
                applySurfaceFrameRate(holder.surface)
                frameHandler?.post {
                    if (surfaceView === view) {
                        resizeOrCreate(holder.surface, width, height)
                    }
                }
            }

            override fun surfaceDestroyed(holder: SurfaceHolder) {
                if (surfaceView === view) {
                    frameHandler?.post {
                        if (surfaceView === view) {
                            destroyCompositor()
                        }
                    }
                }
            }
        })
        val (width, height) = physicalScreenSize()
        runCatching { view.holder.setSizeFromLayout() }
        runCatching {
            windowManager.addView(view, appOverlaySurfaceParams(width, height, alpha = 0f))
        }.onFailure { error -> Log.e(TAG, "surface window failed", error) }
        Log.i(TAG, "surface attach requested ${width}x${height} host=app_overlay")
        return true
    }

    private fun detachSurfaceForPause() {
        val view = surfaceView
        surfaceView = null
        surfaceRevealed = false
        overlayExclusionApplied = false
        blackAfterRevealSinceMs = 0L
        surfaceAttachedAtMs = 0L
        val remove = if (view != null) Runnable { removeOverlaySurface(view) } else null
        val handler = frameHandler
        if (handler == null) {
            val handle = compositor
            if (handle != 0L) {
                runCatching { NativeProbe.nativePauseSurface(handle) }
                drainPendingImages(handle)
            }
            if (remove != null) {
                mainHandler?.post(remove) ?: remove.run()
            }
            return
        }
        handler.post {
            val handle = compositor
            if (handle != 0L) {
                runCatching { NativeProbe.nativePauseSurface(handle) }
                drainPendingImages(handle)
            }
            if (remove != null) {
                mainHandler?.post(remove) ?: remove.run()
            }
        }
    }

    private fun applyOverlayExclusion(view: SurfaceView, forceOpaque: Boolean = false): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return true
        }
        val service = (application as FrameForgeApp).container.privilegedBridge.service()
        if (service == null) {
            Log.e(TAG, "overlay exclusion requires the privileged daemon")
            return false
        }
        val controls = ArrayList<SurfaceControl>(2)
        val svControl = runCatching { view.surfaceControl }.getOrNull()
        if (svControl != null && svControl.isValid) {
            controls += svControl
        }
        val rootControl = extractViewRootSurfaceControl(view)
        if (rootControl != null && rootControl.isValid && controls.none { it === rootControl }) {
            controls += rootControl
        }
        if (controls.isEmpty()) {
            return false
        }
        val extras = Bundle().apply {
            putParcelableArrayList(KEY_SURFACE_CONTROLS, controls)
            putBoolean(KEY_HIGH_FRAME_RATE, targetOverlayRefreshHz() >= 85f)
            putBoolean(KEY_FORCE_OPAQUE_ALPHA, forceOpaque)
        }
        val applied = runCatching { service.applySkipScreenshot(extras) }
            .onFailure { error -> Log.e(TAG, "overlay exclusion binder failed", error) }
            .getOrDefault(false)
        Log.i(TAG, "overlay exclusion applied=$applied layers=${controls.size} opaque=$forceOpaque")
        return applied
    }

    private fun applyWindowExclusion(view: View) {
        applyWindowExclusionInternal(view, retry = true)
    }

    private fun applyWindowExclusionInternal(view: View, retry: Boolean) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
            return
        }
        val service = (application as FrameForgeApp).container.privilegedBridge.service() ?: return
        val control = extractSurfaceControl(view)
        if (control == null || !control.isValid) {
            if (retry) {
                view.post { applyWindowExclusionInternal(view, retry = false) }
            }
            return
        }
        val controls = ArrayList<SurfaceControl>(1).apply { add(control) }
        val extras = Bundle().apply { putParcelableArrayList(KEY_SURFACE_CONTROLS, controls) }
        runCatching { service.applySkipScreenshot(extras) }
            .onFailure { error -> Log.e(TAG, "hud exclusion failed", error) }
    }

    private fun extractSurfaceControl(view: View): SurfaceControl? {
        if (view is SurfaceView) {
            return runCatching { view.surfaceControl }.getOrNull()
        }
        return extractViewRootSurfaceControl(view)
    }

    private fun extractViewRootSurfaceControl(view: View): SurfaceControl? = runCatching {
        val viewRoot = view.javaClass.getMethod("getViewRootImpl").invoke(view) ?: return@runCatching null
        viewRoot.javaClass.getMethod("getSurfaceControl").invoke(viewRoot) as? SurfaceControl
    }.getOrNull()

    private fun createCompositor(surface: Surface, width: Int, height: Int) {
        if (compositor != 0L || !surface.isValid) {
            return
        }
        runCatching { LsfgAssets.ensureSynced(applicationContext) }
        val handle = runCatching {
            NativeProbe.nativeCreateCompositor(
                surface,
                width,
                height,
                LsfgAssets.targetDirectory(applicationContext).absolutePath,
                File(filesDir, "pipeline_cache").absolutePath
            )
        }.getOrDefault(0L)
        if (handle == 0L) {
            compositorFailureReason = "compositor_init_failed"
            blackScreenTripped = true
            persistLastDiagnostics()
            Log.e(TAG, "compositor init failed")
            mainHandler?.post {
                if (compositor == 0L && surfaceView != null) {
                    detachSurfaceForPause()
                }
            }
            return
        }
        compositor = handle
        persistLastDiagnostics()
        pushConfig()
        Log.i(TAG, "compositor ready ${width}x${height}")
    }

    private fun resizeOrCreate(surface: Surface, width: Int, height: Int) {
        val handle = compositor
        if (handle == 0L) {
            createCompositor(surface, width, height)
            return
        }
        val resized = runCatching {
            NativeProbe.nativeResizeCompositor(handle, surface, width, height)
        }.getOrDefault(false)
        if (!resized) {
            destroyCompositor()
            createCompositor(surface, width, height)
        }
    }

    private fun destroyCompositor() {
        val handle = compositor
        compositor = 0L
        if (handle != 0L) {
            runCatching { NativeProbe.nativeDestroyCompositor(handle) }
        }
        closeAllPendingImages()
    }

    private fun pushConfig() {
        val handle = compositor
        if (handle == 0L) {
            return
        }
        val current = settings
        val multiplier = clampMultiplier(current.multiplier)
        val sharpness = current.sharpness
        val flowScale = current.flowScale
        val hdrIntensity = current.hdrLiveIntensity
        val hdrEnabled = current.hdrEnabled
        val handler = frameHandler
        if (handler == null) {
            runCatching {
                NativeProbe.nativeUpdateLiveConfig(handle, multiplier, sharpness, flowScale, hdrIntensity)
                NativeProbe.nativeSetHdrVibrance(handle, hdrEnabled, current.hdrIntensity)
            }
            return
        }
        handler.post {
            runCatching {
                NativeProbe.nativeUpdateLiveConfig(handle, multiplier, sharpness, flowScale, hdrIntensity)
                NativeProbe.nativeSetHdrVibrance(handle, hdrEnabled, current.hdrIntensity)
            }
        }
    }

    private fun currentFrameIntervals(): List<Float> {
        val handle = compositor
        if (handle != 0L) {
            val native = runCatching { NativeProbe.nativeGetFrameIntervals(handle, 1000) }.getOrNull()
            if (native != null && native.isNotEmpty()) {
                return native.toList()
            }
        }
        return fallbackIntervals.toList()
    }

    private fun prepareOverlayWindows() {
        val windowType = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        val windows = OverlayWindows(
            overlayContext,
            windowManager,
            preferences,
            { currentFrameIntervals() },
            object : OverlayWindows.Callbacks {
                override fun onSettingsChanged(settings: EngineSettings) {
                    val generatingBefore = this@GameOverlayService.settings.multiplier > 1.001f
                    applySettings(settings)
                    if ((settings.multiplier > 1.001f) != generatingBefore && activeGamePackage.isNotBlank()) {
                        applySystemOverridesForActive()
                    }
                }

                override fun onSharpnessPreview(value: Float) {
                    previewSharpness(value)
                }

                override fun onHdrPreview(value: Float) {
                    previewHdrVibrance(value)
                }

                override fun onMultiplierPreview(value: Float) {
                    previewMultiplier(value)
                }

                override fun onQuickBoost() {
                    quickBoost()
                }

                override fun onStopEngine() {
                    stopEngine("drawer-stop")
                }

                override fun onWindowAttached(view: View) {
                    applyWindowExclusion(view)
                }

                override fun onRefreshLockChanged(lock: RefreshRateLock) {
                    updateRefreshLock(lock)
                }

                override fun onQuickFocusToggle() {
                    toggleFocusShield()
                }

                override fun onCrosshairChanged(settings: CrosshairSettings) {
                    applyCrosshairFromDock(settings)
                }
            },
            windowType
        )
        windows.setPaused(true)
        windows.show(settings, preferences.metricsSnapshot(), effectiveCrosshair)
        overlayWindows = windows
    }

    private fun quickBoost() {
        val booster = (application as FrameForgeApp).container.boosterManager
        val exclude = if (overlayState == OverlayState.ACTIVE_IN_GAME) lastForegroundPackage else ""
        Log.i(TAG, "quick boost exclude=$exclude state=$overlayState foreground=$lastForegroundPackage target=$targetPackage")
        booster.boostNow(excludePackage = exclude)
    }

    private fun attachDisplayListener() {
        if (displayListener != null) {
            return
        }
        val listener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) = Unit
            override fun onDisplayRemoved(displayId: Int) = Unit
            override fun onDisplayChanged(displayId: Int) {
                if (displayId == Display.DEFAULT_DISPLAY) {
                    handleOrientation()
                }
            }
        }
        displayListener = listener
        displayManager?.registerDisplayListener(listener, mainHandler)
    }

    override fun onConfigurationChanged(newConfig: Configuration) {
        super.onConfigurationChanged(newConfig)
        handleOrientation()
    }

    private fun syncCaptureOrientation() {
        val (width, height) = physicalScreenSize()
        if (width == captureWidth && height == captureHeight) {
            return
        }
        captureWidth = width
        captureHeight = height
        val reader = readerFor(width, height)
        if (reader != null && reader !== activeReader) {
            runCatching {
                virtualDisplay?.surface = null
                virtualDisplay?.resize(width, height, resources.displayMetrics.densityDpi)
                virtualDisplay?.surface = reader.surface
            }.onFailure { error -> Log.e(TAG, "capture orientation swap failed", error) }
            activeReader = reader
        }
        Log.i(TAG, "capture orientation synced ${width}x${height}")
    }

    private fun handleOrientation() {
        if (stopping) {
            return
        }
        val (width, height) = physicalScreenSize()
        val viewMatches = surfaceView == null || (surfaceView?.width == width && surfaceView?.height == height)
        if (width == captureWidth && height == captureHeight && viewMatches) {
            return
        }
        captureWidth = width
        captureHeight = height
        settling = true
        gateBase = -1f
        val view = surfaceView
        if (view != null) {
            surfaceRevealed = false
            view.alpha = 0f
            surfaceAttachedAtMs = SystemClock.elapsedRealtime()
            runCatching { windowManager.updateViewLayout(view, appOverlaySurfaceParams(width, height, 0f)) }
        }
        val reader = readerFor(width, height)
        if (reader != null && reader !== activeReader) {
            runCatching {
                virtualDisplay?.surface = null
                virtualDisplay?.resize(width, height, resources.displayMetrics.densityDpi)
                virtualDisplay?.surface = reader.surface
            }.onFailure { error -> Log.e(TAG, "capture orientation swap failed", error) }
            activeReader = reader
        }
        if (view != null) {
            overlayExclusionApplied = applyOverlayExclusion(view)
            val surface = view.holder.surface
            if (surface != null && surface.isValid) {
                val targetW = view.width.takeIf { it > 0 } ?: width
                val targetH = view.height.takeIf { it > 0 } ?: height
                frameHandler?.post { resizeOrCreate(surface, targetW, targetH) }
            }
        }
        overlayWindows?.onOrientationChanged()
        Log.i(TAG, "orientation ${width}x${height}")
    }

    private fun startTelemetry() {
        telemetryJob?.cancel()
        telemetryJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val handle = compositor
                if (handle != 0L) {
                    drainPendingImages(handle)
                }
                val values = if (handle != 0L) {
                    runCatching { NativeProbe.nativeGetTelemetry(handle) }
                        .getOrDefault(FloatArray(TELEMETRY_SIZE))
                } else {
                    FloatArray(TELEMETRY_SIZE)
                }
                val current = settings
                effectiveMultiplier = (values.getOrNull(15) ?: 1f).let { raw ->
                    if (raw.isFinite()) raw.coerceIn(1f, 3f) else 1f
                }
                val compositorActive = handle != 0L && (values.getOrNull(7) ?: 0f) > 0.5f
                val nativeCurrent = values.getOrNull(18) ?: 0f
                val nativeAvg = values.getOrNull(19) ?: 0f
                val nativeLow1 = values.getOrNull(20) ?: 0f
                val fallbackStats = fallbackFps.snapshot()
                val currentFps: Int
                val avgFps: Int
                val low1Fps: Int
                if (nativeCurrent > 0.5f) {
                    currentFps = nativeCurrent.roundToInt()
                    avgFps = nativeAvg.roundToInt()
                    low1Fps = nativeLow1.roundToInt()
                } else {
                    currentFps = fallbackStats.first
                    avgFps = fallbackStats.second
                    low1Fps = fallbackStats.third
                }
                val metrics = resolvedMetrics(values)
                val boosterState = (application as FrameForgeApp).container.boosterManager.state.value
                val nativeIntervals = if (handle != 0L) {
                    runCatching { NativeProbe.nativeGetFrameIntervals(handle, 1000) }.getOrDefault(FloatArray(0))
                } else {
                    FloatArray(0)
                }
                val intervals: List<Float> = if (nativeIntervals.isNotEmpty()) {
                    nativeIntervals.toList()
                } else {
                    fallbackIntervals.toList()
                }
                val profile = activeProfile
                val customProfile = activeProfileCustom && profile != null
                val refreshHz = if (customProfile) {
                    profile?.refreshRateLock?.hz ?: 0
                } else {
                    preferences.refreshLockSnapshot().hz
                }
                val focus = if (customProfile) {
                    profile?.focus ?: FocusShieldSettings()
                } else {
                    preferences.focusSnapshot()
                }
                val profileLabel = when {
                    activeGamePackage.isBlank() -> ""
                    activeProfileCustom -> "CUSTOM: ${activeGameLabel.ifBlank { activeGamePackage }}"
                    else -> "AUTO: ${activeGameLabel.ifBlank { activeGamePackage }}"
                }
                val measuredRefreshMsNow = values.getOrNull(21) ?: 0f
                val displayRefreshHz = if (measuredRefreshMsNow in 4f..40f) {
                    (1000f / measuredRefreshMsNow).roundToInt()
                } else {
                    maxDisplayRefreshHz()
                }
                val snapshot = EngineLiveSnapshot(
                    running = overlayRunning && !stopping,
                    compositorActive = compositorActive,
                    baseFps = (values.getOrNull(0) ?: 0f).roundToInt(),
                    outFps = (values.getOrNull(1) ?: 0f).roundToInt(),
                    nativeFps = nativeFps.roundToInt(),
                    currentFps = currentFps,
                    avgFps = avgFps,
                    low1Fps = low1Fps,
                    cpuPct = metrics.cpuPct,
                    ramPct = metrics.ramPct,
                    ramUsedMb = metrics.ramUsedMb,
                    ramTotalMb = metrics.ramTotalMb,
                    gpuPct = metrics.gpuPct,
                    gpuNode = metrics.gpuNode,
                    tempC = metrics.tempC,
                    tempNode = metrics.tempNode,
                    powerW = metrics.powerW,
                    powerNode = metrics.powerNode,
                    frameIntervalsMs = intervals,
                    crosshair = effectiveCrosshair,
                    profileLabel = profileLabel,
                    refreshLockHz = refreshHz,
                    displayRefreshHz = displayRefreshHz,
                    focusShieldOn = focus.anyEnabled,
                    gpuMs = values.getOrNull(2) ?: 0f,
                    flowMs = values.getOrNull(10) ?: 0f,
                    genMs = values.getOrNull(11) ?: 0f,
                    sharpenMs = values.getOrNull(24) ?: 0f,
                    lsfgReady = (values.getOrNull(28) ?: 0f) > 0.5f,
                    lsfgSetCode = (values.getOrNull(29) ?: 0f).roundToInt(),
                    lsfgInitMs = values.getOrNull(30) ?: 0f,
                    lsfgCacheLoaded = (values.getOrNull(31) ?: 0f) > 0.5f,
                    fpsSource = if (current.multiplier > 1.001f) "compositor" else "surfaceflinger",
                    paused = overlayState != OverlayState.ACTIVE_IN_GAME,
                    boostRunning = boosterState.boosting,
                    boostFreedMb = boosterState.lastResult?.ramFreedMb?.toInt() ?: 0,
                    boostStopped = boosterState.lastResult?.appsStopped ?: 0,
                    boostCacheFreedMb = boosterState.lastResult?.cacheFreedMb?.toInt() ?: 0,
                    boostDurationMs = boosterState.lastResult?.durationMs ?: 0L,
                    overrideStatus = overrideStatus
                )
                runCatching { sessionTracker.accumulate(snapshot) }
                if (shouldRecordActiveSnapshot(overlayState, settling, surfaceRevealed, snapshot.outFps)) {
                    lastActiveSnapshot = snapshot
                    if (NativeProbe.loaded) {
                        val currentReport = runCatching { NativeProbe.nativeGetDeviceReport() }.getOrDefault("")
                        if (currentReport.isNotBlank()) {
                            lastActiveVulkanReport = currentReport
                        }
                    }
                }
                withContext(Dispatchers.Main.immediate) {
                    updateGate(values)
                    val activeView = surfaceView
                    val now = SystemClock.elapsedRealtime()
                    val measuredRefreshMs = values.getOrNull(21) ?: 0f
                    val targetHz = targetOverlayRefreshHz()
                    if (shouldReassertRefreshLock(
                            state = overlayState,
                            settling = settling,
                            revealed = surfaceRevealed,
                            multiplier = current.multiplier,
                            targetHz = targetHz,
                            measuredRefreshMs = measuredRefreshMs
                        )
                    ) {
                        lowRefreshStreak += 1
                        if (lowRefreshStreak >= REFRESH_WATCHDOG_STREAK_TICKS &&
                            refreshReassertCount < MAX_REFRESH_REASSERTS &&
                            now - lastRefreshReassertAtMs >= REFRESH_REASSERT_COOLDOWN_MS
                        ) {
                            lowRefreshStreak = 0
                            lastRefreshReassertAtMs = now
                            refreshReassertCount += 1
                            Log.w(
                                TAG,
                                "refresh watchdog detected refresh drop refreshMs=$measuredRefreshMs targetHz=$targetHz attempt=$refreshReassertCount"
                            )
                            activeView?.let { active ->
                                overlayExclusionApplied = applyOverlayExclusion(active)
                                applySurfaceFrameRate(active.holder.surface, active)
                                val (w, h) = physicalScreenSize()
                                runCatching {
                                    windowManager.updateViewLayout(
                                        active,
                                        appOverlaySurfaceParams(w, h, if (surfaceRevealed) 1f else 0f)
                                    )
                                }
                            }
                            applySystemOverridesForActive()
                        }
                    } else {
                        lowRefreshStreak = 0
                    }
                    val schedulerState = (values.getOrNull(8) ?: 0f).roundToInt()
                    val postOff = current.sharpness <= 0.001f && !current.hdrEnabled
                    if (overlayState == OverlayState.ACTIVE_IN_GAME &&
                        activeView != null &&
                        surfaceRevealed &&
                        current.multiplier > 1.001f
                    ) {
                        if (schedulerState == 2) {
                            overloadStreakTicks += 1
                            refreshCapStreakTicks = 0
                            if (overloadStreakTicks >= 16 && postOff) {
                                overloadBypassActive = true
                                overloadStreakTicks = 0
                                compositorFailureReason = "overload_auto_bypass"
                                overrideStatus = "GPU overloaded · auto-bypassed (try 25% flow + 0% sharpness)"
                                Log.w(TAG, "overload auto-bypass detached compositor")
                                detachSurfaceForPause()
                            }
                        } else {
                            overloadStreakTicks = 0
                            if (schedulerState == 1) {
                                overrideStatus = "Panel capped at ${displayRefreshHz}Hz — cap game to 30 FPS or unlock high Hz"
                                refreshCapStreakTicks += 1
                                if ((maxDisplayRefreshHz() <= 65 || refreshReassertCount >= 6) &&
                                    refreshCapStreakTicks >= 24 &&
                                    postOff
                                ) {
                                    refreshCapBypassActive = true
                                    refreshCapStreakTicks = 0
                                    compositorFailureReason = "refresh_cap_auto_bypass"
                                    Log.w(TAG, "refresh-cap auto-bypass detached compositor hz=$displayRefreshHz")
                                    detachSurfaceForPause()
                                }
                            } else {
                                refreshCapStreakTicks = 0
                                if (overrideStatus.startsWith("Panel capped") ||
                                    overrideStatus.startsWith("GPU overloaded")
                                ) {
                                    overrideStatus = ""
                                }
                            }
                        }
                    } else if (overlayState == OverlayState.ACTIVE_IN_GAME &&
                        activeView == null &&
                        refreshCapBypassActive
                    ) {
                        val liveHz = displayManager?.getDisplay(Display.DEFAULT_DISPLAY)?.mode?.refreshRate ?: 0f
                        if (liveHz >= 85f) {
                            refreshCapBypassActive = false
                            compositorFailureReason = ""
                            overrideStatus = ""
                            settling = true
                            gateBase = -1f
                            reattachSurface()
                        }
                    } else {
                        overloadStreakTicks = 0
                        refreshCapStreakTicks = 0
                    }
                    if (overlayState == OverlayState.ACTIVE_IN_GAME && activeView != null && surfaceRevealed) {
                        if (compositorActive) {
                            blackAfterRevealSinceMs = 0L
                        } else if (blackAfterRevealSinceMs == 0L) {
                            blackAfterRevealSinceMs = now
                        } else if (now - blackAfterRevealSinceMs >= POST_REVEAL_BLACK_MS) {
                            setCompositorAlpha(activeView, 0f)
                            settling = true
                            gateBase = -1f
                            surfaceAttachedAtMs = now
                            compositorFailureReason = "black_after_reveal"
                            blackAfterRevealSinceMs = 0L
                            Log.w(
                                TAG,
                                "post-reveal black-screen watchdog hid compositor submitted=$submittedFrameCount emptyFence=$emptyFenceCount droppedFence=$fenceTimeoutCount"
                            )
                            lastOverlayDiagnostics = buildOverlayDiagnostics()
                            persistLastDiagnostics()
                        }
                    } else {
                        blackAfterRevealSinceMs = 0L
                    }
                    val hardFailure = compositor == 0L || !overlayExclusionApplied
                    val watchdogLimitMs = if (hardFailure || submittedFrameCount == 0L) {
                        BLACK_SCREEN_WATCHDOG_MS
                    } else {
                        DARK_SPLASH_WATCHDOG_MS
                    }
                    if (overlayState == OverlayState.ACTIVE_IN_GAME &&
                        activeView != null &&
                        settling &&
                        surfaceAttachedAtMs > 0L &&
                        !compositorActive &&
                        submittedFrameCount == 0L &&
                        imageAvailableCount == 0L &&
                        !vdRetriedForZeroFrames &&
                        projection != null &&
                        now - surfaceAttachedAtMs >= ZERO_FRAME_VD_RETRY_MS
                    ) {
                        vdRetriedForZeroFrames = true
                        recreateCaptureForZeroFrames()
                    }
                    if (overlayState == OverlayState.ACTIVE_IN_GAME &&
                        activeView != null &&
                        settling &&
                        surfaceAttachedAtMs > 0L &&
                        !compositorActive &&
                        now - surfaceAttachedAtMs >= watchdogLimitMs
                    ) {
                        setCompositorAlpha(activeView, 0f)
                        val reason = when {
                            compositor == 0L -> "compositor_init_failed"
                            !overlayExclusionApplied -> "exclusion_failed"
                            else -> "no_valid_frames"
                        }
                        compositorFailureReason = reason
                        blackScreenTripped = true
                        Log.w(
                            TAG,
                            "black-screen watchdog detached compositor reason=$reason submitted=$submittedFrameCount emptyFence=$emptyFenceCount droppedFence=$fenceTimeoutCount"
                        )
                        lastOverlayDiagnostics = buildOverlayDiagnostics()
                        persistLastDiagnostics()
                        if (reason == "no_valid_frames" && submittedFrameCount == 0L && !projectionUsedConsent) {
                            preferences.writePreferConsentCapture(true)
                            stopEngine("consent-capture-required")
                        } else {
                            detachSurfaceForPause()
                        }
                    }
                    lastOverlayDiagnostics = buildOverlayDiagnostics()
                    _snapshot.value = snapshot
                    if (!ScrubController.scrubbing) {
                        overlayWindows?.updateStats(snapshot, current)
                    } else {
                        overlayWindows?.updateHud(snapshot)
                    }
                    updateVisibility()
                }
                if (!isCompositorNeeded(current) || handle == 0L || surfaceView == null || !compositorActive) {
                    refreshNativeFps()
                }
                logDiagnostics(values, handle)
                delay(250)
            }
        }
    }

    private fun startSystemMetrics() {
        metricsJob?.cancel()
        metricsJob = scope.launch(Dispatchers.Default) {
            while (isActive) {
                val service = (application as FrameForgeApp).container.privilegedBridge.service()
                if (service != null) {
                    val parsed = withContext(Dispatchers.IO) {
                        runCatching { SystemMetrics.parse(service.readSystemMetrics()) }.getOrNull()
                    }
                    if (parsed != null) {
                        systemMetrics = BatteryTelemetry.merge(applicationContext, parsed)
                    }
                }
                delay(SYSTEM_METRICS_POLL_MILLIS)
            }
        }
    }

    private fun resolvedMetrics(values: FloatArray): SystemMetrics {
        val base = systemMetrics
        val outFpsRaw = values.getOrNull(1) ?: 0f
        val totalGpu = values.getOrNull(25) ?: 0f
        val passGpu = if (outFpsRaw > 1f && totalGpu > 0f) {
            ((totalGpu / (1000f / outFpsRaw)) * 100f).coerceIn(1f, 99f)
        } else {
            -1f
        }
        val gpu = if (base.gpuPct >= 0f) base.gpuPct else passGpu
        val node = when {
            base.gpuPct >= 0f -> base.gpuNode
            passGpu >= 0f -> "gpu_pass"
            else -> "--"
        }
        val sensorPower = base.powerW
        val estimatedPower = (
            1.05f + 0.036f * base.cpuPct.coerceIn(0f, 100f) + 0.055f * gpu.coerceIn(0f, 100f)
            ).coerceIn(1.6f, 9.5f)
        val power = if (sensorPower >= 0.25f) sensorPower else estimatedPower
        val powerNode = if (sensorPower >= 0.25f) base.powerNode else "load_estimate"
        return base.copy(gpuPct = gpu, gpuNode = node, powerW = power, powerNode = powerNode)
    }

    private fun logDiagnostics(values: FloatArray, handle: Long) {
        val now = SystemClock.elapsedRealtime()
        if (now - lastDiagnosticAt < 1000L) {
            return
        }
        lastDiagnosticAt = now
        val resolved = resolvedMetrics(values)
        val battery = BatteryTelemetry.lastReading
        Log.i(
            TAG,
            "diag handle=$handle base=${values.getOrNull(0)?.toInt()} out=${values.getOrNull(1)?.toInt()} " +
                "totalGpuMs=${values.getOrNull(25)} flowMs=${values.getOrNull(10)} gdMs=${values.getOrNull(23)} genMs=${values.getOrNull(11)} " +
                "sharpenMs=${values.getOrNull(24)} latMidMs=${values.getOrNull(26)} latRealMs=${values.getOrNull(27)} " +
                "in=${values.getOrNull(3)?.toInt()}x${values.getOrNull(4)?.toInt()} " +
                "out=${values.getOrNull(5)?.toInt()}x${values.getOrNull(6)?.toInt()} " +
                "luma=${values.getOrNull(7)} presented=${values.getOrNull(12)?.toInt()} " +
                "ahbHits=${values.getOrNull(13)?.toInt()} ahbMisses=${values.getOrNull(14)?.toInt()} " +
                "signature=${values.getOrNull(9)} factor=${"%.2f".format(values.getOrNull(15) ?: 0f)} " +
                "lsfgReady=${values.getOrNull(28)?.toInt()} lsfgSet=${values.getOrNull(29)?.toInt()} " +
                "lsfgInitMs=${values.getOrNull(30)} lsfgCacheLoaded=${values.getOrNull(31)?.toInt()} " +
                "state=$overlayState sharpSets=${values.getOrNull(17)?.toInt()} " +
                "pushes=${values.getOrNull(16)?.toInt()} " +
                "fps500=${values.getOrNull(18)} avg30s=${values.getOrNull(19)} low1=${values.getOrNull(20)} " +
                "cpu=${resolved.cpuPct} ramPct=${resolved.ramPct} ramUsedMb=${resolved.ramUsedMb} " +
                "gpu=${resolved.gpuPct} gpuNode=${resolved.gpuNode} gpuRaw=${systemMetrics.gpuPct} " +
                "tempC=${resolved.tempC} tempNode=${resolved.tempNode} powerW=${resolved.powerW} powerNode=${resolved.powerNode} " +
                "rawCurUa=${battery.rawCurrent} rawVoltMv=${battery.rawVoltage} charging=${battery.charging} batteryW=${battery.powerW} " +
                "profile=$activeGamePackage:${if (activeProfileCustom) "custom" else "auto"} " +
                "crosshair=${effectiveCrosshair.enabled} " +
                "settling=$settling alpha=${surfaceView?.alpha} alphaFlips=$alphaFlips vis=${surfaceView?.visibility}"
        )
    }

    private fun refreshNativeFps() {
        if (fpsQueryJob?.isActive == true) {
            return
        }
        val queriedPackage = if (overlayState == OverlayState.ACTIVE_IN_GAME && lastForegroundPackage.isNotBlank()) {
            lastForegroundPackage
        } else {
            targetPackage
        }
        if (queriedPackage.isBlank()) {
            return
        }
        fpsQueryJob = scope.launch {
            val service = (application as FrameForgeApp).container.privilegedBridge.service()
                ?: return@launch
            val queried = withContext(Dispatchers.IO) {
                runCatching {
                    PrivilegedPayload.parse(service.querySurfaceFlingerFps(queriedPackage))
                        .get("fps")?.toFloatOrNull() ?: 0f
                }.getOrDefault(0f)
            }
            if (queried > 0f) {
                nativeFps = queried
                fallbackFps.addSample(queried)
                fallbackIntervals.addLast(1000f / queried)
                while (fallbackIntervals.size > 1000) {
                    fallbackIntervals.removeFirst()
                }
            }
        }
    }

    private fun updateGate(values: FloatArray) {
        if (!settling) {
            return
        }
        val inputWidth = values.getOrNull(3) ?: 0f
        val inputHeight = values.getOrNull(4) ?: 0f
        val outputWidth = values.getOrNull(5) ?: 0f
        val outputHeight = values.getOrNull(6) ?: 0f
        val presented = values.getOrNull(12) ?: 0f
        val lumaValid = (values.getOrNull(7) ?: 0f) > 0.5f
        if (inputWidth <= 0f || outputWidth <= 0f) {
            return
        }
        val orientationMatches = (inputWidth > inputHeight) == (outputWidth > outputHeight)
        if (!orientationMatches || !lumaValid) {
            gateBase = presented
            return
        }
        if (gateBase < 0f || presented < gateBase) {
            gateBase = presented
            return
        }
        if (presented - gateBase >= GATE_FRAMES) {
            settling = false
            gateBase = -1f
            updateVisibility()
        }
    }

    private fun updateVisibility() {
        val view = surfaceView ?: return
        if (overlayState != OverlayState.ACTIVE_IN_GAME) {
            return
        }
        val bypass = !isCompositorNeeded(settings)
        val desired = if (bypass) View.GONE else View.VISIBLE
        if (bypass) {
            if (surfaceRevealed) {
                setCompositorAlpha(view, 0f)
            }
            if (view.visibility != desired) {
                view.visibility = desired
                alphaFlips += 1
            }
            return
        }
        if (view.visibility != desired) {
            view.visibility = desired
            alphaFlips += 1
            settling = true
            gateBase = -1f
            setCompositorAlpha(view, 0f)
        }
        if (!settling && compositor != 0L) {
            if (!overlayExclusionApplied) {
                overlayExclusionApplied = applyOverlayExclusion(view)
            }
            if (overlayExclusionApplied && !surfaceRevealed) {
                setCompositorAlpha(view, 1f)
                alphaFlips += 1
            }
        } else if (settling && surfaceRevealed) {
            setCompositorAlpha(view, 0f)
        }
    }

    private fun applySettings(updated: EngineSettings) {
        val previous = settings
        settings = updated
        val profile = activeProfile
        if (activeProfileCustom && profile != null) {
            val updatedProfile = profile.copy(
                multiplier = updated.multiplier,
                customMultiplier = updated.customMultiplier,
                flowScale = updated.flowScale,
                sharpness = updated.sharpness,
                hdrEnabled = updated.hdrEnabled,
                hdrIntensity = updated.hdrIntensity
            )
            activeProfile = updatedProfile
            gameProfiles.put(activeGamePackage, updatedProfile)
        } else {
            preferences.write(updated)
        }
        pushConfig()
        overlayWindows?.applySettings(updated)
        if (overlayState == OverlayState.ACTIVE_IN_GAME) {
            val needCompositor = isCompositorNeeded(updated)
            val userChangedPipeline = updated.multiplier != previous.multiplier ||
                updated.sharpness != previous.sharpness ||
                updated.hdrEnabled != previous.hdrEnabled
            if (needCompositor && surfaceView == null && userChangedPipeline) {
                blackScreenTripped = false
                overloadBypassActive = false
                refreshCapBypassActive = false
                overloadStreakTicks = 0
                refreshCapStreakTicks = 0
                if (overrideStatus.startsWith("Panel capped") || overrideStatus.startsWith("GPU overloaded")) {
                    overrideStatus = ""
                }
            }
            if (needCompositor && surfaceView == null && !blackScreenTripped) {
                settling = true
                gateBase = -1f
                if (!reattachSurface()) {
                    mainHandler?.postDelayed(attachRetry, ATTACH_RETRY_MILLIS)
                }
            } else if (!needCompositor && surfaceView != null) {
                detachSurfaceForPause()
            }
        }
        updateVisibility()
        surfaceView?.let { active ->
            applySurfaceFrameRate(active.holder.surface)
            val (w, h) = physicalScreenSize()
            runCatching {
                windowManager.updateViewLayout(
                    active,
                    appOverlaySurfaceParams(w, h, if (surfaceRevealed) 1f else 0f)
                )
            }
        }
        if (sessionTracker.isActive) {
            sessionTracker.updateConfig(updated.multiplier, engineModeLabel(updated))
        }
    }

    private fun applyMetrics(updated: MetricsSettings) {
        overlayWindows?.applyMetrics(updated)
    }

    private fun applyBeacon(updated: BeaconSettings) {
        overlayWindows?.applyBeacon(updated)
    }

    private fun applyGlobalCrosshair(updated: CrosshairSettings) {
        updateEffectiveCrosshair()
    }

    private fun onGlobalOverridesChanged() {
        if (activeGamePackage.isNotBlank() && !activeProfileCustom) {
            applySystemOverridesForActive()
        }
    }

    private fun applyCrosshairFromDock(updated: CrosshairSettings) {
        val global = preferences.crosshairSnapshot()
        val profile = activeProfile
        if (activeProfileCustom && profile != null) {
            val updatedProfile = profile.copy(crosshairEnabled = updated.enabled)
            activeProfile = updatedProfile
            gameProfiles.put(activeGamePackage, updatedProfile)
        }
        val storedGlobal = global.copy(
            shape = updated.shape,
            colorArgb = updated.colorArgb,
            sizeDp = updated.sizeDp.coerceIn(4f, 32f),
            gapDp = updated.gapDp.coerceIn(0f, 14f),
            thicknessDp = updated.thicknessDp.coerceIn(1f, 4f),
            opacity = updated.opacity.coerceIn(0.25f, 1f),
            outline = updated.outline,
            offsetX = updated.offsetX.coerceIn(-30, 30),
            offsetY = updated.offsetY.coerceIn(-30, 30),
            enabled = if (activeProfileCustom) global.enabled else updated.enabled
        )
        preferences.writeCrosshair(storedGlobal)
        updateEffectiveCrosshair()
        Log.i(TAG, "crosshair changed enabled=${effectiveCrosshair.enabled} shape=${storedGlobal.shape} color=${Integer.toHexString(storedGlobal.colorArgb)} size=${storedGlobal.sizeDp} opacity=${storedGlobal.opacity} offset=${storedGlobal.offsetX},${storedGlobal.offsetY}")
    }

    private fun updateEffectiveCrosshair() {
        val global = preferences.crosshairSnapshot()
        val profile = activeProfile
        val effective = if (activeProfileCustom && profile != null) {
            global.copy(enabled = profile.crosshairEnabled)
        } else {
            global
        }
        effectiveCrosshair = effective
        overlayWindows?.applyCrosshair(effective)
    }

    private fun updateRefreshLock(lock: RefreshRateLock) {
        val profile = activeProfile
        if (activeProfileCustom && profile != null) {
            val updatedProfile = profile.copy(refreshRateLock = lock)
            activeProfile = updatedProfile
            gameProfiles.put(activeGamePackage, updatedProfile)
        } else {
            preferences.writeRefreshLock(lock)
        }
        Log.i(TAG, "refresh lock changed hz=${lock.label} profileCustom=$activeProfileCustom")
        surfaceView?.let { active ->
            applySurfaceFrameRate(active.holder.surface)
            val (w, h) = physicalScreenSize()
            runCatching {
                windowManager.updateViewLayout(
                    active,
                    appOverlaySurfaceParams(w, h, if (surfaceRevealed) 1f else 0f)
                )
            }
        }
        applySystemOverridesForActive()
    }

    private fun toggleFocusShield() {
        val profile = activeProfile
        if (activeProfileCustom && profile != null) {
            val enable = !profile.focus.anyEnabled
            val focus = FocusShieldSettings(enable, enable, enable)
            val updatedProfile = profile.copy(focus = focus)
            activeProfile = updatedProfile
            gameProfiles.put(activeGamePackage, updatedProfile)
        } else {
            val enable = !preferences.focusSnapshot().anyEnabled
            preferences.writeFocus(FocusShieldSettings(enable, enable, enable))
        }
        Log.i(TAG, "focus shield toggled profileCustom=$activeProfileCustom")
        applySystemOverridesForActive()
    }

    private fun maxDisplayRefreshHz(): Int {
        val display = getSystemService(DisplayManager::class.java)?.getDisplay(Display.DEFAULT_DISPLAY) ?: return 0
        val modes = runCatching { display.supportedModes }.getOrNull().orEmpty()
        val peak = modes.maxOfOrNull { it.refreshRate } ?: 0f
        return if (peak > 1f) peak.roundToInt() else 0
    }

    private fun applySystemOverridesForActive() {
        val profile = activeProfile
        val custom = activeProfileCustom && profile != null
        val lock = if (custom) profile?.refreshRateLock ?: RefreshRateLock.AUTO else preferences.refreshLockSnapshot()
        val focus = if (custom) profile?.focus ?: FocusShieldSettings() else preferences.focusSnapshot()
        overlayWindows?.setMistouchGuard(focus.mistouchGuard)
        val fgSupported = runCatching { GpuTier.resolve(applicationContext).frameGenSupported }.getOrDefault(true)
        val autoRefreshHz = if (lock.hz == 0 && settings.multiplier > 1.001f && fgSupported) maxDisplayRefreshHz() else 0
        val refreshHz = if (lock.hz > 0) lock.hz else autoRefreshHz
        val needSystem = refreshHz > 0 || focus.silenceNotifications || focus.autoBrightnessLock
        val gamePackage = activeGamePackage
        systemScope.launch {
            systemMutex.withLock {
                val service = (application as FrameForgeApp).container.privilegedBridge.service() ?: return@withLock
                if (systemOverride.hasPending()) {
                    systemOverride.restoreIfPending(service)
                }
                if (!needSystem) {
                    return@withLock
                }
                val snapshot = systemOverride.readResting()
                    ?: runCatching { service.captureSystemSnapshot() }.getOrNull()
                    ?: return@withLock
                systemOverride.savePending(snapshot, gamePackage)
                val rate = if (refreshHz > 0) refreshHz.toString() else "KEEP"
                val result = runCatching {
                    service.applySystemOverrides(
                        rate,
                        rate,
                        if (focus.silenceNotifications) 1 else 0,
                        if (focus.silenceNotifications) 1 else 0,
                        if (focus.autoBrightnessLock) 1 else 0
                    )
                }.getOrNull()
                val parsed = result?.let { PrivilegedPayload.parse(it) }
                val warning = parsed?.get("message").orEmpty()
                overrideStatus = if (warning.isBlank()) "" else warning.replace('_', ' ')
                Log.i(
                    TAG,
                    "system overrides apply game=$gamePackage hz=${if (refreshHz > 0) refreshHz else lock.label} dnd=${focus.silenceNotifications} " +
                        "brightness=${focus.autoBrightnessLock} mistouch=${focus.mistouchGuard} snapshot=$snapshot result=$result"
                )
            }
        }
    }

    private fun restoreSystemOverridesAsync() {
        systemScope.launch {
            systemMutex.withLock {
                val service = (application as FrameForgeApp).container.privilegedBridge.service()
                if (service != null && systemOverride.hasPending()) {
                    val restored = systemOverride.restoreIfPending(service)
                    Log.i(TAG, "system overrides restore pending=${systemOverride.hasPending()} ok=$restored")
                    if (restored && activeGamePackage.isBlank() && isSafeForeground(lastForegroundPackage) && !systemOverride.isLaunchGuarded()) {
                        val snapshot = runCatching { service.captureSystemSnapshot() }.getOrNull()
                        if (snapshot != null && activeGamePackage.isBlank() && isSafeForeground(lastForegroundPackage) && !systemOverride.isLaunchGuarded()) {
                            systemOverride.saveResting(snapshot, "restore")
                        }
                    }
                }
            }
        }
    }

    private fun isSafeForeground(foreground: String): Boolean =
        foreground.isBlank() ||
            foreground == packageName ||
            foreground == homePackage ||
            foreground == "com.android.systemui" ||
            foreground.endsWith("permissioncontroller")

    private fun captureRestingSnapshotIfSafe() {
        if (systemOverride.hasPending() || activeGamePackage.isNotBlank()) {
            return
        }
        if (overlayState == OverlayState.ACTIVE_IN_GAME) {
            return
        }
        if (systemOverride.isLaunchGuarded()) {
            return
        }
        if (!isSafeForeground(lastForegroundPackage)) {
            return
        }
        val now = SystemClock.elapsedRealtime()
        if (now - lastRestingSnapshotAt < RESTING_SNAPSHOT_INTERVAL_MILLIS) {
            return
        }
        lastRestingSnapshotAt = now
        systemScope.launch {
            systemMutex.withLock {
                val service = (application as FrameForgeApp).container.privilegedBridge.service() ?: return@withLock
                if (systemOverride.hasPending() || activeGamePackage.isNotBlank() || systemOverride.isLaunchGuarded()) {
                    return@withLock
                }
                val snapshot = runCatching { service.captureSystemSnapshot() }.getOrNull() ?: return@withLock
                if (activeGamePackage.isNotBlank() ||
                    systemOverride.hasPending() ||
                    systemOverride.isLaunchGuarded() ||
                    !isSafeForeground(lastForegroundPackage) ||
                    overlayState == OverlayState.ACTIVE_IN_GAME
                ) {
                    Log.i(TAG, "resting snapshot discarded foreground=$lastForegroundPackage guarded=${systemOverride.isLaunchGuarded()}")
                    return@withLock
                }
                systemOverride.saveResting(snapshot, "safe:${lastForegroundPackage.ifBlank { "none" }}")
            }
        }
    }

    private fun enterGameSession(pkg: String) {
        if (pkg.isBlank()) {
            return
        }
        cancelPendingRehide()
        systemOverride.endLaunchGuard()
        val profile = gameProfiles.get(pkg)?.takeIf { !it.useGlobalDefaults }
        activeGamePackage = pkg
        activeProfile = profile
        activeProfileCustom = profile != null
        lowRefreshStreak = 0
        lastRefreshReassertAtMs = 0L
        refreshReassertCount = 0
        overloadBypassActive = false
        overloadStreakTicks = 0
        refreshCapBypassActive = false
        refreshCapStreakTicks = 0
        val label = gameLibrary.labelOf(pkg) ?: pkg
        activeGameLabel = label
        val globalEngine = preferences.snapshot()
        val effectiveEngine = if (profile != null) {
            EngineSettings(
                multiplier = profile.multiplier,
                customMultiplier = profile.customMultiplier,
                sharpness = profile.sharpness,
                flowScale = profile.flowScale,
                hdrEnabled = profile.hdrEnabled,
                hdrIntensity = profile.hdrIntensity,
                edge = globalEngine.edge
            )
        } else {
            globalEngine
        }
        settings = effectiveEngine
        pushConfig()
        overlayWindows?.applySettings(effectiveEngine)
        updateVisibility()
        updateEffectiveCrosshair()
        applySystemOverridesForActive()
        sessionTracker.start(pkg, label, effectiveEngine.multiplier, engineModeLabel(effectiveEngine))
        Log.i(
            TAG,
            "game session enter package=$pkg label=$label profile=${if (profile != null) "custom" else "auto"} " +
                "multiplier=${effectiveEngine.multiplier} hdr=${effectiveEngine.hdrEnabled} crosshair=${effectiveCrosshair.enabled}"
        )
    }

    private fun exitGameSession(allowRehide: Boolean = true) {
        val pkg = activeGamePackage
        if (pkg.isNotBlank()) {
            val record = runCatching { sessionTracker.finish() }.getOrNull()
            if (record != null) {
                Log.i(
                    TAG,
                    "session saved pkg=${record.packageName} label=${record.gameLabel} durationMs=${record.durationMs} " +
                        "avgFps=${record.avgFps} low1Fps=${record.low1Fps} peakTempC=${record.peakTempC} " +
                        "avgPowerW=${record.avgPowerW} peakPowerW=${record.peakPowerW} batteryUsedPct=${record.batteryUsedPct} " +
                        "mode=${record.modeLabel}"
                )
            }
        }
        restoreSystemOverridesAsync()
        val hadPackage = pkg
        activeProfile = null
        activeProfileCustom = false
        activeGamePackage = ""
        activeGameLabel = ""
        lowRefreshStreak = 0
        lastRefreshReassertAtMs = 0L
        refreshReassertCount = 0
        overloadBypassActive = false
        overloadStreakTicks = 0
        refreshCapBypassActive = false
        refreshCapStreakTicks = 0
        if (targetPackage.isNotBlank()) {
            targetPackage = ""
            preferences.writeTargetPackage("")
        }
        (application as FrameForgeApp).container.boosterManager.setTargetGame("")
        overlayWindows?.setMistouchGuard(false)
        val global = preferences.snapshot()
        if (settings != global) {
            settings = global
            pushConfig()
            overlayWindows?.applySettings(global)
            updateVisibility()
        }
        updateEffectiveCrosshair()
        if (allowRehide && hadPackage.isNotBlank()) {
            scheduleRehideIfHidden(hadPackage)
        }
    }

    private fun scheduleRehideIfHidden(pkg: String) {
        if (stopping || pkg == packageName || pkg == homePackage) {
            return
        }
        if (pkg !in gameLibrary.hiddenPackages()) {
            return
        }
        val task = Runnable {
            if (stopping || overlayState != OverlayState.PAUSED_BACKGROUND) {
                return@Runnable
            }
            if (lastForegroundPackage == pkg) {
                return@Runnable
            }
            systemScope.launch {
                val service = (application as FrameForgeApp).container.privilegedBridge.service() ?: return@launch
                val result = runCatching { service.setPackageHidden(pkg, true) }.getOrNull()
                Log.i(TAG, "auto rehide package=$pkg result=$result")
            }
        }
        pendingRehidePackage = pkg
        pendingRehideRunnable = task
        mainHandler?.postDelayed(task, REHIDE_GRACE_MILLIS)
        Log.i(TAG, "rehide scheduled package=$pkg delayMs=$REHIDE_GRACE_MILLIS")
    }

    private fun cancelPendingRehide() {
        pendingRehideRunnable?.let { mainHandler?.removeCallbacks(it) }
        pendingRehideRunnable = null
        pendingRehidePackage = ""
    }

    private fun engineModeLabel(settings: EngineSettings): String = when {
        settings.multiplier <= 1.001f -> "OFF"
        settings.customMultiplier -> formatMultiplier(settings.multiplier)
        abs(settings.multiplier - 2f) <= 0.01f -> "2.0×"
        abs(settings.multiplier - 3f) <= 0.01f -> "3.0×"
        else -> formatMultiplier(settings.multiplier)
    }

    private fun previewSharpness(value: Float) {
        val handle = compositor
        if (handle != 0L) {
            runCatching {
                NativeProbe.nativeSetSharpness(handle, value.coerceIn(0f, 1f))
            }
        }
    }

    private fun previewHdrVibrance(value: Float) {
        val handle = compositor
        if (handle != 0L) {
            runCatching {
                NativeProbe.nativeSetHdrVibrance(handle, true, value.coerceIn(0f, 1f))
            }
        }
    }

    private fun previewMultiplier(value: Float) {
        val handle = compositor
        if (handle != 0L) {
            val current = settings
            runCatching {
                NativeProbe.nativeUpdateLiveConfig(
                    handle,
                    snapMultiplier(value),
                    current.sharpness,
                    current.flowScale,
                    current.hdrLiveIntensity
                )
            }
        }
    }

    private fun startForegroundFallback() {
        fallbackJob?.cancel()
        fallbackJob = scope.launch {
            while (isActive && overlayRunning && !stopping) {
                val service = (application as FrameForgeApp).container.privilegedBridge.service()
                if (service != null) {
                    val payload = withContext(Dispatchers.IO) {
                        runCatching {
                            PrivilegedPayload.parse(service.queryForegroundPackage())
                        }.getOrNull()
                    }
                    if (payload != null) {
                        val pkg = payload["package"].orEmpty()
                        val shade = payload["shade"] == "1"
                        withContext(Dispatchers.Main.immediate) {
                            if (pkg.isNotBlank() || shade) {
                                handleForegroundEvent(pkg, shade)
                            } else {
                                lastForegroundPackage = ""
                                lastSystemUiOverlay = false
                                evaluateActiveState()
                            }
                        }
                    }
                }
                delay(FALLBACK_POLL_MILLIS)
            }
        }
    }

    private fun handleForegroundEvent(foregroundPackage: String, systemUiOverlay: Boolean) {
        if (!overlayRunning || stopping) {
            return
        }
        if (foregroundPackage.isBlank() && !systemUiOverlay) {
            return
        }
        val changed = foregroundPackage != lastForegroundPackage || systemUiOverlay != lastSystemUiOverlay
        lastForegroundPackage = foregroundPackage
        lastSystemUiOverlay = systemUiOverlay
        if (!changed) {
            return
        }
        evaluateActiveState()
        captureRestingSnapshotIfSafe()
    }

    private fun evaluateActiveState() {
        if (!overlayRunning || stopping) {
            return
        }
        val interactive = powerManager.isInteractive
        val unlocked = !keyguardManager.isKeyguardLocked
        val own = packageName
        val candidate = lastForegroundPackage.isNotBlank() &&
            lastForegroundPackage != own &&
            lastForegroundPackage != homePackage &&
            lastForegroundPackage != "android" &&
            lastForegroundPackage != "com.android.systemui" &&
            !lastForegroundPackage.endsWith("permissioncontroller")
        val targetActive = interactive && unlocked && !lastSystemUiOverlay && candidate &&
            if (targetPackage.isNotBlank()) {
                lastForegroundPackage == targetPackage
            } else if (preferences.anyAppOverlay()) {
                true
            } else {
                isGamePackage(lastForegroundPackage)
            }
        val next = when {
            targetActive -> OverlayState.ACTIVE_IN_GAME
            lastSystemUiOverlay || !interactive || !unlocked -> OverlayState.PAUSED_SYSTEM_UI
            else -> OverlayState.PAUSED_BACKGROUND
        }
        transitionOverlayState(next)
    }

    private fun isGamePackage(pkg: String): Boolean {
        if (pkg.isBlank()) {
            return false
        }
        val addedLibrary = gameLibrary.addedPackages()
        val removedLibrary = gameLibrary.removedPackages()
        val hasProfile = gameProfiles.get(pkg) != null
        if (pkg in sessionTargetPackages || pkg in addedLibrary || hasProfile) {
            return true
        }
        if (pkg in removedLibrary) {
            return false
        }
        cachedGamePackages[pkg]?.let { manifestIsGame ->
            return isTrackedGamePackage(
                pkg = pkg,
                sessionTargets = sessionTargetPackages,
                addedLibrary = addedLibrary,
                removedLibrary = removedLibrary,
                hasProfile = hasProfile,
                manifestIsGame = manifestIsGame
            )
        }
        if (packageChecksInFlight.add(pkg)) {
            scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        val info = packageManager.getApplicationInfo(pkg, 0)
                        (info.flags and android.content.pm.ApplicationInfo.FLAG_IS_GAME) != 0 ||
                            info.category == android.content.pm.ApplicationInfo.CATEGORY_GAME
                    }.getOrDefault(false)
                }
                cachedGamePackages[pkg] = result
                packageChecksInFlight.remove(pkg)
                withContext(Dispatchers.Main.immediate) { evaluateActiveState() }
            }
        }
        return false
    }

    private fun transitionOverlayState(next: OverlayState) {
        if (next == overlayState) {
            return
        }
        val previous = overlayState
        overlayState = next
        Log.i(
            TAG,
            "state ${previous.name} -> ${next.name} target=$targetPackage " +
                "foreground=$lastForegroundPackage shade=$lastSystemUiOverlay"
        )
        val booster = (application as FrameForgeApp).container.boosterManager
        if (next == OverlayState.ACTIVE_IN_GAME) {
            booster.setTargetGame(if (lastForegroundPackage.isNotBlank()) lastForegroundPackage else targetPackage)
            val gamePackage = lastForegroundPackage.ifBlank { targetPackage }
            cancelPendingRehide()
            if (activeGamePackage != gamePackage || !sessionTracker.isActive) {
                if (activeGamePackage.isNotBlank() && activeGamePackage != gamePackage) {
                    exitGameSession(allowRehide = false)
                }
                enterGameSession(gamePackage)
            }
            resumeFromPause()
        } else {
            if (next == OverlayState.PAUSED_BACKGROUND) {
                exitGameSession(allowRehide = true)
            }
            pauseForState(next)
        }
        lastOverlayDiagnostics = buildOverlayDiagnostics()
        persistLastDiagnostics()
    }

    private fun pauseForState(state: OverlayState) {
        mainHandler?.removeCallbacks(attachRetry)
        overlayWindows?.setPaused(true)
        detachSurfaceForPause()
        updateNotification(true)
    }

    private fun resumeFromPause() {
        mainHandler?.removeCallbacks(attachRetry)
        syncCaptureOrientation()
        overlayWindows?.setPaused(false)
        settling = true
        gateBase = -1f
        if (projectionPendingReacquire && projection == null) {
            reacquireDeferredProjectionIfNeeded()
        } else if (isCompositorNeeded(settings) && !reattachSurface()) {
            mainHandler?.postDelayed(attachRetry, ATTACH_RETRY_MILLIS)
        }
        updateNotification(false)
    }

    private fun registerScreenOffReceiver() {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context?, intent: Intent?) {
                val action = intent?.action ?: return
                if (action == Intent.ACTION_SCREEN_OFF ||
                    action == Intent.ACTION_SCREEN_ON ||
                    action == Intent.ACTION_USER_PRESENT
                ) {
                    mainHandler?.post { evaluateActiveState() }
                }
            }
        }
        screenReceiver = receiver
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
            addAction(Intent.ACTION_USER_PRESENT)
        }
        ContextCompat.registerReceiver(
            this,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
    }

    private fun buildOverlayDiagnostics(): String =
        "host=app_overlay state=${overlayState.name} fg=${lastForegroundPackage.ifBlank { "none" }} " +
            "target=${targetPackage.ifBlank { "none" }} exclusion=$overlayExclusionApplied revealed=$surfaceRevealed " +
            "reason=${compositorFailureReason.ifBlank { "none" }} stop=${_lastStopReason.value.ifBlank { "none" }} " +
            "submitted=$submittedFrameCount emptyFence=$emptyFenceCount droppedFence=$fenceTimeoutCount " +
            "view=${surfaceView?.width ?: 0}x${surfaceView?.height ?: 0} cap=${captureWidth}x${captureHeight} " +
            "consent=$projectionUsedConsent vd=${virtualDisplay != null} imgAvail=$imageAvailableCount"

    private fun persistLastDiagnostics() {
        runCatching {
            val vulkan = if (NativeProbe.loaded) NativeProbe.nativeGetDeviceReport() else ""
            val overlay = lastOverlayDiagnostics
            val editor = getSharedPreferences(DIAG_PREFS_NAME, MODE_PRIVATE).edit()
            if (overlay.isNotBlank()) {
                editor.putString(DIAG_KEY_OVERLAY, overlay)
            }
            if (vulkan.isNotBlank()) {
                editor.putString(DIAG_KEY_VULKAN, vulkan)
            }
            editor.apply()
        }
    }

    private fun stopEngine(reason: String) {
        if (stopping) {
            return
        }
        stopping = true
        overlayRunning = false
        _lastStopReason.value = reason
        Log.i(TAG, "engine stop reason=$reason")
        lastOverlayDiagnostics = buildOverlayDiagnostics()
        persistLastDiagnostics()
        cancelPendingRehide()
        exitGameSession(allowRehide = false)
        val container = (application as FrameForgeApp).container
        container.privilegedBridge.disarm()
        container.boosterManager.setTargetGame("")
        preferences.writeTargetPackage("")
        telemetryJob?.cancel()
        metricsJob?.cancel()
        fpsQueryJob?.cancel()
        metricsJob = null
        fallbackJob?.cancel()
        fallbackJob = null
        fallbackFps.reset()
        overlayState = OverlayState.PAUSED_BACKGROUND
        runCatching { overlayWindows?.destroy() }
        overlayWindows = null
        surfaceView?.let { view ->
            removeOverlaySurface(view)
        }
        surfaceView = null
        val handler = frameHandler
        if (handler == null) {
            destroyCompositor()
            releaseCapture()
            stopSelf()
            return
        }
        handler.post {
            destroyCompositor()
            releaseCapture()
            handler.post { stopSelf() }
        }
    }

    private fun releaseCapture() {
        closeAllPendingImages()
        portraitReader?.setOnImageAvailableListener(null, null)
        landscapeReader?.setOnImageAvailableListener(null, null)
        runCatching { portraitReader?.close() }
        runCatching { landscapeReader?.close() }
        portraitReader = null
        landscapeReader = null
        activeReader = null
        runCatching { virtualDisplay?.release() }
        virtualDisplay = null
        projectionCallback?.let { callback ->
            runCatching { projection?.unregisterCallback(callback) }
        }
        projectionCallback = null
        runCatching { projection?.stop() }
        projection = null
    }

    override fun onDestroy() {
        if (activeGamePackage.isNotBlank()) {
            stopping = true
            exitGameSession(allowRehide = false)
        }
        cancelPendingRehide()
        stopping = true
        overlayRunning = false
        _snapshot.value = EngineLiveSnapshot()
        telemetryJob?.cancel()
        metricsJob?.cancel()
        fpsQueryJob?.cancel()
        metricsJob = null
        fallbackJob?.cancel()
        fallbackJob = null
        fallbackFps.reset()
        displayListener?.let { listener ->
            runCatching { displayManager?.unregisterDisplayListener(listener) }
        }
        displayListener = null
        screenReceiver?.let { receiver -> runCatching { unregisterReceiver(receiver) } }
        screenReceiver = null
        runCatching { overlayWindows?.destroy() }
        overlayWindows = null
        surfaceView?.let { view ->
            removeOverlaySurface(view)
        }
        surfaceView = null
        val thread = frameThread
        val handler = frameHandler
        val capture = captureThread
        frameThread = null
        frameHandler = null
        captureThread = null
        captureHandler = null
        if (handler != null) {
            handler.post {
                destroyCompositor()
                releaseCapture()
                thread?.quitSafely()
                capture?.quitSafely()
            }
        }
        scope.cancel()
        activeInstance = null
        super.onDestroy()
    }

    companion object {
        private const val TAG = "GameZOverlay"
        private const val CHANNEL_ID = "gamez_overlay"
        private const val NOTIFICATION_ID = 7301
        private const val VIRTUAL_DISPLAY_NAME = "GameZ"
        private const val READER_IMAGES = 6
        private const val MAX_IN_FLIGHT_COPIES = 2
        private const val PRODUCER_FENCE_TIMEOUT_MILLIS = 16L
        private const val INITIAL_ORIENTATION_DELAY_MILLIS = 500L
        private const val FALLBACK_POLL_MILLIS = 200L
        private const val SYSTEM_METRICS_POLL_MILLIS = 1000L
        private const val REHIDE_GRACE_MILLIS = 2500L
        private const val RESTING_SNAPSHOT_INTERVAL_MILLIS = 2000L
        private const val PROJECTION_REACQUIRE_DELAY_MILLIS = 350L
        private const val PROJECTION_OWNER_SETTLE_MILLIS = 300L
        private const val ZERO_FRAME_FALLBACK_WINDOW_MILLIS = 8_000L
        private const val QUICK_EXTERNAL_STOP_WINDOW_MILLIS = 5_000L
        private const val REFRESH_WATCHDOG_STREAK_TICKS = 8
        private const val MAX_REFRESH_REASSERTS = 24
        private const val REFRESH_REASSERT_COOLDOWN_MS = 6_000L
        private const val ZERO_FRAME_VD_RETRY_MS = 3000L
        private const val ATTACH_RETRY_MILLIS = 200L
        private const val BLACK_SCREEN_WATCHDOG_MS = 6000L
        private const val DARK_SPLASH_WATCHDOG_MS = 15000L
        private const val POST_REVEAL_BLACK_MS = 4500L
        private const val DIAG_PREFS_NAME = "gamez_last_diag"
        private const val DIAG_KEY_OVERLAY = "last_overlay"
        private const val DIAG_KEY_VULKAN = "last_vulkan"
        private const val TELEMETRY_SIZE = 32
        private const val GATE_FRAMES = 3f
        private const val KEY_SURFACE_CONTROLS = "surface_controls"
        private const val KEY_HIGH_FRAME_RATE = "high_frame_rate"
        private const val KEY_FORCE_OPAQUE_ALPHA = "force_opaque_alpha"
        private const val KEY_PROJECTION = "projection"
        private const val KEY_OK = "ok"
        private const val KEY_ERROR = "error"
        private const val EXTRA_MEDIA_PROJECTION =
            "android.media.projection.extra.EXTRA_MEDIA_PROJECTION"
        const val ACTION_START = "dev.obsidian.frameforge.overlay.START"
        const val ACTION_STOP = "dev.obsidian.frameforge.overlay.STOP"
        private const val EXTRA_PACKAGE = "package_name"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_RESULT_DATA = "result_data"
        private val _snapshot = MutableStateFlow(EngineLiveSnapshot())
        val snapshot: StateFlow<EngineLiveSnapshot> = _snapshot.asStateFlow()
        private val _lastStopReason = MutableStateFlow("")
        val lastStopReason: StateFlow<String> = _lastStopReason.asStateFlow()
        @Volatile
        var lastActiveSnapshot: EngineLiveSnapshot = EngineLiveSnapshot()
            private set

        @Volatile
        var lastActiveVulkanReport: String = ""
            private set

        @Volatile
        var lastOverlayDiagnostics: String = ""
            private set

        internal fun shouldRecordActiveSnapshot(
            state: OverlayState,
            settling: Boolean,
            revealed: Boolean,
            outFps: Int
        ): Boolean = state == OverlayState.ACTIVE_IN_GAME && !settling && revealed && outFps >= 10

        internal fun shouldReassertRefreshLock(
            state: OverlayState,
            settling: Boolean,
            revealed: Boolean,
            multiplier: Float,
            targetHz: Float,
            measuredRefreshMs: Float
        ): Boolean {
            if (state != OverlayState.ACTIVE_IN_GAME || settling || !revealed || multiplier <= 1.001f || targetHz < 85f) {
                return false
            }
            val expectedMs = 1000f / targetHz
            val dropThresholdMs = max(expectedMs * 1.22f, expectedMs + 1.8f)
            return measuredRefreshMs in dropThresholdMs..40f
        }

        internal enum class ProjectionStopAction {
            IGNORE,
            YIELD_EXTERNAL_RECORDER,
            FALLBACK_CONSENT_CAPTURE,
            STOP_CONSENT_REVOKED,
            DEFER_UNTIL_IN_GAME,
            REACQUIRE_SILENT
        }

        internal fun decideProjectionStopAction(
            stopping: Boolean,
            overlayRunning: Boolean,
            state: OverlayState,
            activeExternalOwner: String?,
            ownPackage: String,
            usedConsent: Boolean,
            hadFrames: Boolean,
            elapsedSinceInstallMs: Long,
            zeroFrameSilentStops: Int,
            quickExternalStops: Int
        ): ProjectionStopAction = when {
            stopping || !overlayRunning -> ProjectionStopAction.IGNORE
            !activeExternalOwner.isNullOrBlank() && activeExternalOwner != ownPackage ->
                ProjectionStopAction.YIELD_EXTERNAL_RECORDER
            usedConsent && !hadFrames ->
                ProjectionStopAction.STOP_CONSENT_REVOKED
            !usedConsent && !hadFrames && (zeroFrameSilentStops >= 1 || state == OverlayState.ACTIVE_IN_GAME) ->
                ProjectionStopAction.FALLBACK_CONSENT_CAPTURE
            quickExternalStops >= 2 ->
                ProjectionStopAction.YIELD_EXTERNAL_RECORDER
            state != OverlayState.ACTIVE_IN_GAME ->
                ProjectionStopAction.DEFER_UNTIL_IN_GAME
            else ->
                ProjectionStopAction.REACQUIRE_SILENT
        }

        fun persistedVulkanReport(context: Context): String = runCatching {
            context.getSharedPreferences(DIAG_PREFS_NAME, MODE_PRIVATE)
                .getString(DIAG_KEY_VULKAN, "")
                .orEmpty()
        }.getOrDefault("")

        fun persistedOverlayDiagnostics(context: Context): String = runCatching {
            context.getSharedPreferences(DIAG_PREFS_NAME, MODE_PRIVATE)
                .getString(DIAG_KEY_OVERLAY, "")
                .orEmpty()
        }.getOrDefault("")

        internal fun isTrackedGamePackage(
            pkg: String,
            sessionTargets: Set<String>,
            addedLibrary: Set<String>,
            removedLibrary: Set<String>,
            hasProfile: Boolean,
            manifestIsGame: Boolean
        ): Boolean {
            if (pkg.isBlank()) {
                return false
            }
            if (pkg in sessionTargets || pkg in addedLibrary || hasProfile) {
                return true
            }
            if (pkg in removedLibrary) {
                return false
            }
            return manifestIsGame
        }

        internal fun isProducerFenceReady(valid: Boolean, awaitSignaled: () -> Boolean): Boolean =
            if (!valid) true else awaitSignaled()

        internal fun resolveOrientedSize(
            boundsWidth: Int,
            boundsHeight: Int,
            nativeWidth: Int,
            nativeHeight: Int,
            rotation: Int
        ): Pair<Int, Int> {
            val bw = boundsWidth.coerceAtLeast(1)
            val bh = boundsHeight.coerceAtLeast(1)
            if (nativeWidth <= 0 || nativeHeight <= 0) {
                return bw to bh
            }
            val rotated = rotation == Surface.ROTATION_90 || rotation == Surface.ROTATION_270
            val expectedLandscape = if (nativeWidth >= nativeHeight) !rotated else rotated
            val longEdge = max(bw, bh)
            val shortEdge = min(bw, bh)
            return if (expectedLandscape) longEdge to shortEdge else shortEdge to longEdge
        }

        @Volatile
        private var activeInstance: GameOverlayService? = null

        @Volatile
        var overlayRunning: Boolean = false
            private set

        fun start(context: Context, packageName: String) {
            _lastStopReason.value = ""
            val intent = Intent(context, GameOverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PACKAGE, packageName)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun start(context: Context, packageName: String, resultCode: Int, resultData: Intent) {
            _lastStopReason.value = ""
            val intent = Intent(context, GameOverlayService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PACKAGE, packageName)
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_RESULT_DATA, resultData)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            _lastStopReason.value = "overlay-stop"
            runCatching {
                ContextCompat.startForegroundService(
                    context,
                    Intent(context, GameOverlayService::class.java).setAction(ACTION_STOP)
                )
            }
        }

        fun applySettings(context: Context, settings: EngineSettings) {
            (context.applicationContext as FrameForgeApp).container.overlayPreferences.write(settings)
            activeInstance?.applySettings(settings)
        }

        fun applyMetrics(context: Context, settings: MetricsSettings) {
            (context.applicationContext as FrameForgeApp).container.overlayPreferences.writeMetrics(settings)
            activeInstance?.applyMetrics(settings)
        }

        fun applyBeacon(context: Context, settings: BeaconSettings) {
            (context.applicationContext as FrameForgeApp).container.overlayPreferences.writeBeacon(settings)
            activeInstance?.applyBeacon(settings)
        }

        fun applyCrosshair(context: Context, settings: CrosshairSettings) {
            (context.applicationContext as FrameForgeApp).container.overlayPreferences.writeCrosshair(settings)
            activeInstance?.applyGlobalCrosshair(settings)
        }

        fun applyGlobalFocus(context: Context, focus: FocusShieldSettings) {
            (context.applicationContext as FrameForgeApp).container.overlayPreferences.writeFocus(focus)
            activeInstance?.onGlobalOverridesChanged()
        }

        fun applyGlobalRefreshLock(context: Context, lock: RefreshRateLock) {
            (context.applicationContext as FrameForgeApp).container.overlayPreferences.writeRefreshLock(lock)
            activeInstance?.onGlobalOverridesChanged()
        }

        fun applyAnyAppOverlay(context: Context, enabled: Boolean) {
            (context.applicationContext as FrameForgeApp).container.overlayPreferences.writeAnyAppOverlay(enabled)
            activeInstance?.evaluateActiveState()
        }

        private val systemScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
        private val systemMutex = Mutex()

        fun previewSharpness(value: Float) {
            activeInstance?.previewSharpness(value)
        }

        fun previewHdrVibrance(value: Float) {
            activeInstance?.previewHdrVibrance(value)
        }

        fun previewMultiplier(value: Float) {
            activeInstance?.previewMultiplier(value)
        }


        fun openDrawer(): Boolean {
            val instance = activeInstance ?: return false
            instance.overlayWindows?.openDrawer()
            return true
        }
    }
}
