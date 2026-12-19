package dev.obsidian.frameforge.overlay

import android.content.Context
import android.graphics.BlurMaskFilter
import android.graphics.Color as PlatformColor
import android.graphics.Paint as PlatformPaint
import android.graphics.Path as PlatformPath
import android.graphics.PixelFormat
import android.graphics.PorterDuff as PlatformPorterDuff
import android.graphics.RectF as PlatformRectF
import android.graphics.Typeface as PlatformTypeface
import android.os.Build
import android.os.SystemClock
import android.view.Gravity
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.View
import android.view.ViewConfiguration
import android.view.WindowManager
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.ViewCompositionStrategy
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.ViewModelStore
import androidx.lifecycle.ViewModelStoreOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.lifecycle.setViewTreeViewModelStoreOwner
import androidx.savedstate.SavedStateRegistry
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import dev.obsidian.frameforge.FrameForgeApp
import dev.obsidian.frameforge.booster.BoostResult
import dev.obsidian.frameforge.booster.BoosterState
import dev.obsidian.frameforge.data.RefreshRateLock
import dev.obsidian.frameforge.ui.components.CircleSwatch
import dev.obsidian.frameforge.ui.components.GlassSwitch
import dev.obsidian.frameforge.ui.components.KineticSegmentedBar
import dev.obsidian.frameforge.ui.components.primaryPill
import dev.obsidian.frameforge.ui.components.secondarySurface
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentCore
import dev.obsidian.frameforge.ui.theme.AccentInk
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.CrispWhite
import dev.obsidian.frameforge.ui.theme.GameZTheme
import dev.obsidian.frameforge.ui.theme.GlassRimLight
import dev.obsidian.frameforge.ui.theme.GlassRimMid
import dev.obsidian.frameforge.ui.theme.GlassRimSoft
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.GlassTrack
import dev.obsidian.frameforge.ui.theme.GlassWell
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.ObsidianVoid
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import dev.obsidian.frameforge.ui.theme.PureBlack
import dev.obsidian.frameforge.ui.theme.StatusLive
import dev.obsidian.frameforge.ui.theme.StatusPeak
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

class OverlayWindows(
    private val context: Context,
    private val windowManager: WindowManager,
    private val preferences: OverlayPreferences,
    private val intervalProvider: () -> List<Float>,
    private val callbacks: Callbacks,
    private val windowType: Int = WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
) {

    interface Callbacks {
        fun onSettingsChanged(settings: EngineSettings)
        fun onSharpnessPreview(value: Float)
        fun onHdrPreview(value: Float)
        fun onMultiplierPreview(value: Float)
        fun onQuickBoost()
        fun onStopEngine()
        fun onWindowAttached(view: View)
        fun onRefreshLockChanged(lock: RefreshRateLock)
        fun onQuickFocusToggle()
        fun onCrosshairChanged(settings: CrosshairSettings)
    }

    private val lifecycleOwner = OverlayLifecycleOwner()
    private val settings = mutableStateOf(EngineSettings())
    private val metrics = mutableStateOf(MetricsSettings())
    private val crosshair = mutableStateOf(CrosshairSettings())
    private val beacon = mutableStateOf(BeaconSettings())
    private val stats = mutableStateOf(EngineLiveSnapshot())
    private var handleView: EdgeBeaconView? = null
    private var handleParams: WindowManager.LayoutParams? = null
    private var hudView: HudSurfaceView? = null
    private var hudParams: WindowManager.LayoutParams? = null
    private var crosshairView: CrosshairSurfaceView? = null
    private var crosshairParams: WindowManager.LayoutParams? = null
    private var drawerView: View? = null
    private var drawerOpen = false
    private var active = false
    private var paused = false
    private var mistouchGuard = false

    fun show(
        initial: EngineSettings,
        initialMetrics: MetricsSettings,
        initialCrosshair: CrosshairSettings
    ) {
        active = true
        settings.value = initial
        metrics.value = initialMetrics
        crosshair.value = initialCrosshair
        beacon.value = preferences.beaconSnapshot()
        lifecycleOwner.attach()
        if (!paused) {
            attachHandle()
            attachHud()
            refreshCrosshair()
        }
    }

    fun setPaused(value: Boolean) {
        if (paused == value) {
            return
        }
        paused = value
        if (value) {
            closeDrawer()
            detachHandle()
            detachHud()
            detachCrosshair()
        } else if (active) {
            beacon.value = preferences.beaconSnapshot()
            attachHandle()
            attachHud()
            refreshCrosshair()
        }
    }

    fun updateStats(snapshot: EngineLiveSnapshot, current: EngineSettings) {
        stats.value = snapshot
        if (settings.value != current) {
            settings.value = current
        }
        if (active && !paused) {
            if (handleView == null) {
                attachHandle()
            }
            if (hudView == null && !drawerOpen && metrics.value.hudVisible) {
                attachHud()
            }
        }
        hudView?.apply(snapshot, metrics.value)
    }

    fun updateHud(snapshot: EngineLiveSnapshot) {
        hudView?.apply(snapshot, metrics.value)
    }

    fun applySettings(updated: EngineSettings) {
        val previous = settings.value
        val edgeChanged = previous.edge != updated.edge
        settings.value = updated
        if (!paused) {
            if (edgeChanged) {
                attachHandle()
            }
            if (drawerOpen && edgeChanged) {
                closeDrawer()
                openDrawer()
            }
        }
    }

    fun applyMetrics(updated: MetricsSettings) {
        val previous = metrics.value
        metrics.value = updated
        if (drawerOpen) {
            return
        }
        if (!paused) {
            if (previous.hudVisible != updated.hudVisible ||
                previous.locked != updated.locked ||
                previous.layout != updated.layout ||
                previous.scale != updated.scale ||
                previous.accentArgb != updated.accentArgb ||
                previous.backgroundAlpha != updated.backgroundAlpha ||
                previous.showFps != updated.showFps ||
                previous.showAvg != updated.showAvg ||
                previous.showLow1 != updated.showLow1 ||
                previous.showCpu != updated.showCpu ||
                previous.showRam != updated.showRam ||
                previous.showGpu != updated.showGpu ||
                previous.showTemp != updated.showTemp ||
                previous.showPower != updated.showPower ||
                previous.showGraph != updated.showGraph
            ) {
                attachHud()
            } else if (previous.portraitX != updated.portraitX ||
                previous.portraitY != updated.portraitY ||
                previous.landscapeX != updated.landscapeX ||
                previous.landscapeY != updated.landscapeY
            ) {
                positionHud()
            }
        }
    }

    fun previewMetrics(updated: MetricsSettings) {
        metrics.value = updated
        if (paused || drawerOpen) {
            return
        }
        if (!updated.hudVisible) {
            detachHud()
            return
        }
        val view = hudView
        if (view == null) {
            attachHud()
        } else {
            view.apply(stats.value, updated)
        }
    }

    fun applyCrosshair(updated: CrosshairSettings) {
        crosshair.value = updated
        if (paused) {
            return
        }
        if (!updated.enabled) {
            detachCrosshair()
            return
        }
        val view = crosshairView
        if (view == null) {
            attachCrosshair()
        } else {
            view.apply(updated)
            positionCrosshair(view, updated)
        }
    }

    fun applyBeacon(updated: BeaconSettings) {
        beacon.value = updated
        preferences.writeBeacon(updated)
        handleView?.setAppearance(settings.value.edge, updated.opacity)
    }

    fun previewBeacon(updated: BeaconSettings) {
        beacon.value = updated
        handleView?.setAppearance(settings.value.edge, updated.opacity)
    }

    fun setMistouchGuard(enabled: Boolean) {
        if (mistouchGuard == enabled) {
            return
        }
        mistouchGuard = enabled
        handleView?.setMistouchGuard(enabled)
    }

    fun onOrientationChanged() {
        if (!paused) {
            if (handleView == null) {
                attachHandle()
            } else {
                positionHandle()
            }
            if (hudView == null && !drawerOpen && metrics.value.hudVisible) {
                attachHud()
            } else {
                positionHud()
            }
            crosshairView?.let { view -> positionCrosshair(view, crosshair.value) }
        }
    }

    fun openDrawer() {
        if (drawerOpen || paused) {
            return
        }
        detachHud()
        val params = overlayParams(
            WindowManager.LayoutParams.MATCH_PARENT,
            WindowManager.LayoutParams.MATCH_PARENT
        ).apply {
            gravity = Gravity.TOP or Gravity.START
        }
        val currentEdge = settings.value.edge
        val density = context.resources.displayMetrics.density
        val (_, screenHeightPx) = screenSize()
        val maxHeightDp = (screenHeightPx / density * 0.88f).dp
        val settingsState = settings
        val statsState = stats
        val metricsState = metrics
        val crosshairState = crosshair
        val beaconState = beacon
        val applyCrosshairLocal: (CrosshairSettings) -> Unit = { updated ->
            crosshair.value = updated
            if (!paused) {
                if (!updated.enabled) {
                    detachCrosshair()
                } else {
                    val view = crosshairView
                    if (view == null) {
                        attachCrosshair()
                    } else {
                        view.apply(updated)
                        positionCrosshair(view, updated)
                    }
                }
            }
        }
        val commitCrosshair: (CrosshairSettings) -> Unit = { updated ->
            applyCrosshairLocal(updated)
            callbacks.onCrosshairChanged(updated)
        }
        val view = composeView {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { closeDrawer() },
                contentAlignment = if (currentEdge == OverlayEdge.RIGHT) Alignment.CenterEnd else Alignment.CenterStart
            ) {
            ControlDock(
                edge = currentEdge,
                maxHeightDp = maxHeightDp,
                settingsState = settingsState,
                statsState = statsState,
                metricsState = metricsState,
                crosshairState = crosshairState,
                beaconState = beaconState,
                onSettings = { updated -> callbacks.onSettingsChanged(updated) },
                onMetrics = { updated -> updateMetrics(updated) },
                onMetricsPreview = { updated -> previewMetrics(updated) },
                onSharpnessPreview = { value -> callbacks.onSharpnessPreview(value.coerceIn(0f, 1f)) },
                onHdrPreview = { value -> callbacks.onHdrPreview(value.coerceIn(0f, 1f)) },
                onMultiplierPreview = { value -> callbacks.onMultiplierPreview(snapMultiplier(value)) },
                onQuickBoost = { callbacks.onQuickBoost() },
                onRefreshLock = { lock -> callbacks.onRefreshLockChanged(lock) },
                onQuickFocus = { callbacks.onQuickFocusToggle() },
                onBeaconPreview = { updated -> previewBeacon(updated) },
                onBeaconCommit = { updated -> applyBeacon(updated) },
                onCrosshairPreview = applyCrosshairLocal,
                onCrosshairCommit = commitCrosshair,
                onClose = { closeDrawer() },
                onStop = { callbacks.onStopEngine() }
            )
            }
        }
        runCatching { windowManager.addView(view, params) }
        drawerView = view
        drawerOpen = true
        callbacks.onWindowAttached(view)
    }

    fun closeDrawer() {
        drawerView?.let { view -> runCatching { windowManager.removeViewImmediate(view) } }
        drawerView = null
        drawerOpen = false
        if (!paused && active && hudView == null) {
            attachHud()
        }
    }

    fun destroy() {
        active = false
        closeDrawer()
        detachHandle()
        detachHud()
        detachCrosshair()
        lifecycleOwner.destroy()
    }

    private fun updateMetrics(updated: MetricsSettings) {
        metrics.value = updated
        preferences.writeMetrics(updated)
        if (!paused && !drawerOpen) {
            if (!updated.hudVisible) {
                detachHud()
            } else {
                attachHud()
            }
        }
    }

    private fun attachHandle() {
        detachHandle()
        val params = overlayParams(BEACON_TOUCH_WIDTH_DP.dp(), BEACON_TOUCH_HEIGHT_DP.dp()).apply {
            gravity = edgeGravity(settings.value.edge) or Gravity.CENTER_VERTICAL
        }
        val density = context.resources.displayMetrics.density
        val currentBeacon = beacon.value
        val (screenWidthPx, screenHeightPx) = screenSize()
        val portrait = screenHeightPx >= screenWidthPx
        val fraction = if (portrait) currentBeacon.yPortrait else currentBeacon.yLandscape
        val windowHeightPx = BEACON_TOUCH_HEIGHT_DP.dp().coerceAtLeast(1)
        params.y = ((fraction - 0.5f) * max(0, screenHeightPx - windowHeightPx)).roundToInt()
        val view = EdgeBeaconView(
            context,
            density,
            settings.value.edge,
            currentBeacon.opacity,
            { openDrawer() },
            { dy -> dragHandle(dy) },
            { persistHandlePosition() },
            { callbacks.onWindowAttached(it) }
        )
        view.setMistouchGuard(mistouchGuard)
        handleParams = params
        runCatching { windowManager.addView(view, params) }
        handleView = view
        callbacks.onWindowAttached(view)
    }

    private fun dragHandle(dy: Float) {
        val view = handleView ?: return
        val params = handleParams ?: return
        val (_, screenHeightPx) = screenSize()
        val halfTravel = max(0, screenHeightPx - params.height) / 2
        params.y = (params.y + dy.roundToInt()).coerceIn(-halfTravel, halfTravel)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun persistHandlePosition() {
        val params = handleParams ?: return
        val (screenWidthPx, screenHeightPx) = screenSize()
        val travel = max(1, screenHeightPx - params.height)
        val fraction = (params.y.toFloat() / travel + 0.5f).coerceIn(0f, 1f)
        val portrait = screenHeightPx >= screenWidthPx
        val current = beacon.value
        val updated = if (portrait) {
            current.copy(yPortrait = fraction)
        } else {
            current.copy(yLandscape = fraction)
        }
        beacon.value = updated
        preferences.writeBeacon(updated)
    }

    private fun positionHandle() {
        val view = handleView ?: return
        val params = handleParams ?: return
        val (screenWidthPx, screenHeightPx) = screenSize()
        val portrait = screenHeightPx >= screenWidthPx
        val current = beacon.value
        val fraction = if (portrait) current.yPortrait else current.yLandscape
        params.y = ((fraction - 0.5f) * max(0, screenHeightPx - params.height)).roundToInt()
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun detachHandle() {
        handleView?.let { view -> runCatching { windowManager.removeViewImmediate(view) } }
        handleView = null
        handleParams = null
    }

    private fun attachHud() {
        detachHud()
        val current = metrics.value
        if (!current.hudVisible) {
            return
        }
        val density = context.resources.displayMetrics.density
        val (width, height) = HudSurfaceView.measureSize(context, current)
        val params = overlayParams(width, height).apply {
            gravity = Gravity.TOP or Gravity.START
            if (current.locked) {
                flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
            }
        }
        val view = HudSurfaceView(
            context,
            density,
            current,
            stats.value,
            intervalProvider,
            { dx, dy -> moveHud(dx, dy) },
            { persistHudPosition() },
            { callbacks.onWindowAttached(it) }
        )
        hudParams = params
        positionHud(params, view, width, height)
        runCatching { windowManager.addView(view, params) }
        hudView = view
        callbacks.onWindowAttached(view)
    }

    private fun moveHud(dx: Float, dy: Float) {
        val view = hudView ?: return
        val params = hudParams ?: return
        val (screenWidth, screenHeight) = screenSize()
        val maxX = max(0, screenWidth - params.width)
        val maxY = max(0, screenHeight - params.height)
        params.x = (params.x + dx.roundToInt()).coerceIn(0, maxX)
        params.y = (params.y + dy.roundToInt()).coerceIn(0, maxY)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun persistHudPosition() {
        val params = hudParams ?: return
        val (screenWidth, screenHeight) = screenSize()
        val maxX = max(1, screenWidth - params.width)
        val maxY = max(1, screenHeight - params.height)
        val xFrac = (params.x.toFloat() / maxX).coerceIn(0f, 1f)
        val yFrac = (params.y.toFloat() / maxY).coerceIn(0f, 1f)
        val current = metrics.value
        val updated = if (screenWidth >= screenHeight) {
            current.copy(landscapeX = xFrac, landscapeY = yFrac)
        } else {
            current.copy(portraitX = xFrac, portraitY = yFrac)
        }
        metrics.value = updated
        preferences.writeMetrics(updated)
    }

    private fun positionHud() {
        val view = hudView ?: return
        val params = hudParams ?: return
        positionHud(params, view, params.width, params.height)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun positionHud(
        params: WindowManager.LayoutParams,
        view: View,
        width: Int,
        height: Int
    ) {
        val (screenWidth, screenHeight) = screenSize()
        val portrait = screenHeight >= screenWidth
        val current = metrics.value
        val xFrac = if (portrait) current.portraitX else current.landscapeX
        val yFrac = if (portrait) current.portraitY else current.landscapeY
        params.x = (xFrac * max(0, screenWidth - width)).roundToInt()
        params.y = (yFrac * max(0, screenHeight - height)).roundToInt()
    }

    private fun detachHud() {
        hudView?.let { view -> runCatching { windowManager.removeViewImmediate(view) } }
        hudView = null
        hudParams = null
    }

    private fun refreshCrosshair() {
        detachCrosshair()
        if (!paused && crosshair.value.enabled) {
            attachCrosshair()
        }
    }

    private fun attachCrosshair() {
        detachCrosshair()
        val current = crosshair.value
        if (!current.enabled) {
            return
        }
        val density = context.resources.displayMetrics.density
        val size = CrosshairPainter.windowPixels(density)
        val params = overlayParams(size, size).apply {
            gravity = Gravity.TOP or Gravity.START
            flags = flags or WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE
        }
        val view = CrosshairSurfaceView(context, density, current) { callbacks.onWindowAttached(it) }
        crosshairParams = params
        positionCrosshairParams(params, size, current)
        runCatching { windowManager.addView(view, params) }
        crosshairView = view
    }

    private fun positionCrosshair(view: CrosshairSurfaceView, settings: CrosshairSettings) {
        val params = crosshairParams ?: return
        positionCrosshairParams(params, params.width, settings)
        runCatching { windowManager.updateViewLayout(view, params) }
    }

    private fun positionCrosshairParams(
        params: WindowManager.LayoutParams,
        size: Int,
        settings: CrosshairSettings
    ) {
        val (screenWidth, screenHeight) = screenSize()
        params.x = (screenWidth - size) / 2 + settings.offsetX
        params.y = (screenHeight - size) / 2 + settings.offsetY
    }

    private fun detachCrosshair() {
        crosshairView?.let { view -> runCatching { windowManager.removeViewImmediate(view) } }
        crosshairView = null
        crosshairParams = null
    }

    private fun screenSize(): Pair<Int, Int> {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val bounds = runCatching { windowManager.currentWindowMetrics.bounds }.getOrNull()
            if (bounds != null && bounds.width() > 0 && bounds.height() > 0) {
                return bounds.width() to bounds.height()
            }
        }
        val displayMetrics = context.resources.displayMetrics
        return displayMetrics.widthPixels to displayMetrics.heightPixels
    }

    private fun overlayParams(width: Int, height: Int): WindowManager.LayoutParams =
        WindowManager.LayoutParams(
            width,
            height,
            windowType,
            WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN or
                WindowManager.LayoutParams.FLAG_HARDWARE_ACCELERATED,
            PixelFormat.TRANSLUCENT
        ).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                layoutInDisplayCutoutMode =
                    WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_ALWAYS
            }
        }

    private fun edgeGravity(edge: OverlayEdge): Int = when (edge) {
        OverlayEdge.LEFT -> Gravity.START
        OverlayEdge.RIGHT -> Gravity.END
    }

    private fun composeView(content: @Composable () -> Unit): ComposeView {
        val view = ComposeView(context)
        view.setViewTreeLifecycleOwner(lifecycleOwner)
        view.setViewTreeSavedStateRegistryOwner(lifecycleOwner)
        view.setViewTreeViewModelStoreOwner(lifecycleOwner)
        view.setViewCompositionStrategy(ViewCompositionStrategy.DisposeOnDetachedFromWindow)
        view.setContent {
            GameZTheme {
                content()
            }
        }
        return view
    }

    private fun Int.dp(): Int = (this * context.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val BEACON_TOUCH_WIDTH_DP = 30
        const val BEACON_TOUCH_HEIGHT_DP = 92
        const val DOCK_WIDTH_DP = 268
    }
}

private class HudPainter(
    private val density: Float,
    settings: MetricsSettings
) {
    private val textSize = 11f * density * settings.scale.factor
    private val padH = 10f * density
    private val padV = 5f * density
    private val tokenGap = 9f * density
    private val valueGap = 4f * density
    private val lineGap = 2f * density
    private val radiusPx = 10f * density
    private val borderWidth = 0.75f * density
    private val metrics = settings
    private val graphMinWidth = 132f * density * settings.scale.factor
    private val graphHeight = 22f * density * settings.scale.factor

    val labelPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        textSize = this@HudPainter.textSize
        typeface = PlatformTypeface.create(PlatformTypeface.MONOSPACE, PlatformTypeface.NORMAL)
        fontFeatureSettings = "tnum"
        color = PlatformColor.argb(170, 245, 245, 247)
    }

    val valuePaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        textSize = this@HudPainter.textSize
        typeface = PlatformTypeface.create(PlatformTypeface.MONOSPACE, PlatformTypeface.BOLD)
        fontFeatureSettings = "tnum"
        color = metrics.accentArgb or 0xFF000000.toInt()
    }

    private val strokePaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        textSize = this@HudPainter.textSize
        style = PlatformPaint.Style.STROKE
        strokeJoin = PlatformPaint.Join.ROUND
        strokeWidth = max(1.5f, this@HudPainter.textSize * 0.10f)
        color = PlatformColor.argb(200, 0, 0, 0)
    }

    private val fillPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        color = PlatformColor.BLACK
    }

    private val borderPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        style = PlatformPaint.Style.STROKE
        strokeWidth = borderWidth
        color = PlatformColor.argb(56, 255, 255, 255)
    }

    data class Metrics(val width: Int, val height: Int)

    fun measure(stats: EngineLiveSnapshot): Metrics {
        val rows = HudModel.rows(HudModel.segments(stats, metrics), metrics.layout)
        val lineHeight = valuePaint.descent() - valuePaint.ascent()
        var widest = 0f
        for (row in rows) {
            var width = 0f
            row.forEachIndexed { index, segment ->
                if (index > 0) {
                    width += tokenGap
                }
                width += labelPaint.measureText(segment.label) + valueGap + valuePaint.measureText(segment.value)
            }
            widest = max(widest, width)
        }
        val hasGraph = metrics.showGraph
        val hasRows = rows.isNotEmpty()
        val contentWidth = when {
            hasGraph -> max(widest, graphMinWidth)
            hasRows -> widest
            else -> valuePaint.measureText("000")
        }
        val textHeight = if (hasRows) lineHeight * rows.size + lineGap * (rows.size - 1) else 0f
        val graphGap = if (hasGraph && hasRows) lineGap * 2f else 0f
        val contentHeight = when {
            hasGraph -> textHeight + graphGap + graphHeight
            hasRows -> textHeight
            else -> lineHeight
        }
        return Metrics(
            ceil(contentWidth + padH * 2f + borderWidth).toInt().coerceAtLeast(1),
            ceil(contentHeight + padV * 2f + borderWidth).toInt().coerceAtLeast(1)
        )
    }

    fun draw(canvas: android.graphics.Canvas, stats: EngineLiveSnapshot) {
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        if (width <= 0f || height <= 0f) {
            return
        }
        val inset = borderWidth / 2f
        val radius = if (metrics.layout == HudLayout.PILL && !metrics.showGraph) {
            height / 2f
        } else {
            minOf(radiusPx, height / 2f)
        }
        val backgroundAlpha = metrics.backgroundAlpha.coerceIn(0f, 1f)
        if (backgroundAlpha > 0.01f) {
            fillPaint.color = PlatformColor.argb((backgroundAlpha * 255f).roundToInt(), 8, 8, 10)
            canvas.drawRoundRect(PlatformRectF(inset, inset, width - inset, height - inset), radius, radius, fillPaint)
            borderPaint.color = PlatformColor.argb((40f + backgroundAlpha * 40f).roundToInt(), 255, 255, 255)
            canvas.drawRoundRect(PlatformRectF(inset, inset, width - inset, height - inset), radius, radius, borderPaint)
        }
        val rows = HudModel.rows(HudModel.segments(stats, metrics), metrics.layout)
        val accent = metrics.accentArgb or 0xFF000000.toInt()
        valuePaint.color = accent
        val fontMetrics = valuePaint.fontMetrics
        val lineHeight = fontMetrics.descent - fontMetrics.ascent
        var baseline = padV + borderWidth - fontMetrics.ascent
        var textHeight = 0f
        if (rows.isNotEmpty()) {
            for (row in rows) {
                var x = padH + inset
                for (segment in row) {
                    drawOutlined(canvas, segment.label, x, baseline, labelPaint)
                    x += labelPaint.measureText(segment.label) + valueGap
                    drawOutlined(canvas, segment.value, x, baseline, valuePaint)
                    x += valuePaint.measureText(segment.value) + tokenGap
                }
                baseline += lineHeight + lineGap
            }
            textHeight = lineHeight * rows.size + lineGap * (rows.size - 1)
        }
        if (metrics.showGraph) {
            val left = padH + inset
            val graphTop = padV + borderWidth + textHeight + if (rows.isNotEmpty()) lineGap * 2f else 0f
            val graphWidth = width - left * 2f
            drawGraph(canvas, stats, accent, left, graphTop, graphWidth, graphHeight)
        }
    }

    private fun drawGraph(
        canvas: android.graphics.Canvas,
        stats: EngineLiveSnapshot,
        accent: Int,
        left: Float,
        top: Float,
        width: Float,
        height: Float
    ) {
        if (graphWidthInvalid(width, height)) {
            return
        }
        val red = PlatformColor.red(accent)
        val green = PlatformColor.green(accent)
        val blue = PlatformColor.blue(accent)
        val guidePaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
            style = PlatformPaint.Style.STROKE
            strokeWidth = max(1f, 0.5f * density)
            color = PlatformColor.argb(70, red, green, blue)
        }
        listOf(8.3f, 16.7f).forEach { ms ->
            val y = top + height * (1f - ms / HudModel.GRAPH_MAX_MS)
            canvas.drawLine(left, y, left + width, y, guidePaint)
        }
        val points = HudModel.graphSeries(stats.frameIntervalsMs)
        if (points.isEmpty()) {
            return
        }
        val linePaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
            style = PlatformPaint.Style.STROKE
            strokeWidth = max(1.5f, 1.0f * density * 0.7f)
            strokeJoin = PlatformPaint.Join.ROUND
            strokeCap = PlatformPaint.Cap.ROUND
            color = PlatformColor.argb(235, red, green, blue)
        }
        val count = points.size
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        for (index in 0 until count) {
            val point = points[index]
            xs[index] = left + width * point.position
            val clamped = point.ms.coerceIn(0f, HudModel.GRAPH_MAX_MS)
            ys[index] = top + height * (1f - clamped / HudModel.GRAPH_MAX_MS)
        }
        if (count == 1) {
            canvas.drawCircle(xs[0], ys[0], max(2f, 1.2f * density), linePaint)
            return
        }
        val path = PlatformPath()
        path.moveTo(xs[0], ys[0])
        if (count == 2) {
            path.lineTo(xs[1], ys[1])
        } else {
            for (index in 1 until count - 1) {
                val midX = (xs[index] + xs[index + 1]) * 0.5f
                val midY = (ys[index] + ys[index + 1]) * 0.5f
                path.quadTo(xs[index], ys[index], midX, midY)
            }
            path.lineTo(xs[count - 1], ys[count - 1])
        }
        canvas.drawPath(path, linePaint)
    }

    private fun graphWidthInvalid(width: Float, height: Float): Boolean = width <= 1f || height <= 1f

    private fun drawOutlined(
        canvas: android.graphics.Canvas,
        text: String,
        x: Float,
        baseline: Float,
        paint: PlatformPaint
    ) {
        canvas.drawText(text, x, baseline, paint)
    }

    fun matches(settings: MetricsSettings): Boolean = settings == metrics
}

private class HudSurfaceView(
    context: Context,
    private val density: Float,
    settings: MetricsSettings,
    initialStats: EngineLiveSnapshot,
    private val intervalProvider: () -> List<Float>,
    private val onDrag: (Float, Float) -> Unit,
    private val onDragEnd: () -> Unit,
    private val onSurfaceReady: (View) -> Unit
) : android.view.SurfaceView(context) {
    private var currentMetrics = settings
    private var painter = HudPainter(density, settings)
    private var snapshot = initialStats
    private var surfaceReady = false
    private var attached = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private val refreshTicker = object : Runnable {
        override fun run() {
            if (!attached) {
                return
            }
            if (currentMetrics.showGraph && surfaceReady) {
                val intervals = runCatching { intervalProvider() }.getOrDefault(emptyList())
                if (intervals.isNotEmpty() && intervals != snapshot.frameIntervalsMs) {
                    snapshot = snapshot.copy(frameIntervalsMs = intervals)
                }
                redraw()
                postDelayed(this, GRAPH_REFRESH_MILLIS)
            } else {
                postDelayed(this, IDLE_REFRESH_MILLIS)
            }
        }
    }

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) {
                surfaceReady = true
                onSurfaceReady(this@HudSurfaceView)
                redraw()
            }

            override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) {
                redraw()
            }

            override fun surfaceDestroyed(h: SurfaceHolder) {
                surfaceReady = false
            }
        })
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        removeCallbacks(refreshTicker)
        postDelayed(refreshTicker, GRAPH_REFRESH_MILLIS)
    }

    override fun onDetachedFromWindow() {
        attached = false
        removeCallbacks(refreshTicker)
        super.onDetachedFromWindow()
    }

    fun apply(snapshot: EngineLiveSnapshot, settings: MetricsSettings) {
        this.snapshot = snapshot
        currentMetrics = settings
        if (!painter.matches(settings)) {
            painter = HudPainter(density, settings)
            startTickerIfNeeded()
        }
        redraw()
    }

    private fun startTickerIfNeeded() {
        if (!attached) {
            return
        }
        removeCallbacks(refreshTicker)
        postDelayed(refreshTicker, GRAPH_REFRESH_MILLIS)
    }

    private fun redraw() {
        if (!surfaceReady) {
            return
        }
        val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
        try {
            canvas.drawColor(PlatformColor.TRANSPARENT, PlatformPorterDuff.Mode.CLEAR)
            painter.draw(canvas, snapshot)
        } finally {
            runCatching { holder.unlockCanvasAndPost(canvas) }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                lastX = event.rawX
                lastY = event.rawY
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                val dx = event.rawX - lastX
                val dy = event.rawY - lastY
                val armed = dragging || event.eventTime - event.downTime >= DRAG_ARM_MILLIS
                if (!armed) {
                    lastX = event.rawX
                    lastY = event.rawY
                } else if (dragging || abs(dx) + abs(dy) > touchSlop) {
                    dragging = true
                    onDrag(dx, dy)
                    lastX = event.rawX
                    lastY = event.rawY
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragging) {
                    dragging = false
                    onDragEnd()
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                if (dragging) {
                    dragging = false
                    onDragEnd()
                }
                return true
            }
        }
        return true
    }

    companion object {
        private const val GRAPH_REFRESH_MILLIS = 20L
        private const val IDLE_REFRESH_MILLIS = 500L
        private const val DRAG_ARM_MILLIS = 350L

        fun measureSize(context: Context, settings: MetricsSettings): Pair<Int, Int> {
            val density = context.resources.displayMetrics.density
            val painter = HudPainter(density, settings)
            val metrics = painter.measure(sampleSnapshot())
            return metrics.width to metrics.height
        }

        private fun sampleSnapshot(): EngineLiveSnapshot = EngineLiveSnapshot(
            currentFps = 120,
            avgFps = 118,
            low1Fps = 96,
            cpuPct = 38f,
            ramPct = 54f,
            ramUsedMb = 6554,
            ramTotalMb = 12288,
            gpuPct = 41f,
            tempC = 41f,
            powerW = 4.8f,
            frameIntervalsMs = List(60) { 8.35f }
        )
    }
}

private class EdgeBeaconView(
    context: Context,
    private val density: Float,
    private var edge: OverlayEdge,
    private var opacity: Float,
    private val onOpen: () -> Unit,
    private val onDragDelta: (Float) -> Unit,
    private val onDragEnd: () -> Unit,
    private val onSurfaceReady: (View) -> Unit
) : android.view.SurfaceView(context) {
    private var surfaceReady = false
    private var attached = false
    private var mistouchGuard = false
    private var downRawX = 0f
    private val keepAlive = object : Runnable {
        override fun run() {
            if (!attached) {
                return
            }
            redraw()
            postDelayed(this, 900L)
        }
    }

    override fun onAttachedToWindow() {
        super.onAttachedToWindow()
        attached = true
        removeCallbacks(keepAlive)
        postDelayed(keepAlive, 900L)
    }

    override fun onDetachedFromWindow() {
        attached = false
        removeCallbacks(keepAlive)
        super.onDetachedFromWindow()
    }

    override fun onWindowVisibilityChanged(visibility: Int) {
        super.onWindowVisibilityChanged(visibility)
        if (visibility == VISIBLE) {
            redraw()
        }
    }
    private var downRawY = 0f
    private var lastRawY = 0f
    private var downTime = 0L
    private var dragging = false
    private var swipeOpened = false
    private val touchSlop = ViewConfiguration.get(context).scaledTouchSlop
    private val swipeThreshold = 10f * density
    private val longPressRunnable = Runnable {
        if (!dragging && !swipeOpened) {
            dragging = true
            runCatching { performHapticFeedback(android.view.HapticFeedbackConstants.CLOCK_TICK) }
        }
    }
    private val glowPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        style = PlatformPaint.Style.STROKE
        strokeCap = PlatformPaint.Cap.ROUND
        maskFilter = BlurMaskFilter(7f * density, BlurMaskFilter.Blur.NORMAL)
    }
    private val corePaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        style = PlatformPaint.Style.STROKE
        strokeCap = PlatformPaint.Cap.ROUND
    }
    private val bodyPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        style = PlatformPaint.Style.FILL
    }
    private val borderPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        style = PlatformPaint.Style.STROKE
    }
    private val chevronPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        style = PlatformPaint.Style.STROKE
        strokeCap = PlatformPaint.Cap.ROUND
        strokeJoin = PlatformPaint.Join.ROUND
    }
    private val chevronShade = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
        style = PlatformPaint.Style.STROKE
        strokeCap = PlatformPaint.Cap.ROUND
        strokeJoin = PlatformPaint.Join.ROUND
    }
    private val bodyPath = PlatformPath()

    fun setMistouchGuard(enabled: Boolean) {
        mistouchGuard = enabled
    }

    fun setAppearance(edge: OverlayEdge, opacity: Float) {
        val changed = this.edge != edge || this.opacity != opacity
        this.edge = edge
        this.opacity = opacity.coerceIn(0.35f, 1f)
        if (changed) {
            redraw()
        }
    }

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) {
                surfaceReady = true
                onSurfaceReady(this@EdgeBeaconView)
                redraw()
            }

            override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) {
                redraw()
            }

            override fun surfaceDestroyed(h: SurfaceHolder) {
                surfaceReady = false
            }
        })
    }

    private fun redraw() {
        if (!surfaceReady) {
            return
        }
        val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
        try {
            canvas.drawColor(PlatformColor.TRANSPARENT, PlatformPorterDuff.Mode.CLEAR)
            val w = canvas.width.toFloat()
            val h = canvas.height.toFloat()
            val visibleW = 13f * density
            val visibleH = 66f * density
            val radius = 9.5f * density
            val bodyLeft = if (edge == OverlayEdge.RIGHT) w - visibleW else 0f
            val bodyTop = (h - visibleH) / 2f
            val bodyRect = PlatformRectF(bodyLeft, bodyTop, bodyLeft + visibleW, bodyTop + visibleH)
            val radii = if (edge == OverlayEdge.RIGHT) {
                floatArrayOf(radius, radius, 0f, 0f, 0f, 0f, radius, radius)
            } else {
                floatArrayOf(0f, 0f, radius, radius, radius, radius, 0f, 0f)
            }
            bodyPath.reset()
            bodyPath.addRoundRect(bodyRect, radii, PlatformPath.Direction.CW)
            val save = canvas.saveLayerAlpha(0f, 0f, w, h, (opacity.coerceIn(0.35f, 1f) * 255f).roundToInt())
            bodyPaint.color = PlatformColor.argb(240, 12, 13, 18)
            canvas.drawPath(bodyPath, bodyPaint)
            borderPaint.strokeWidth = 0.75f * density
            borderPaint.color = PlatformColor.argb(96, 255, 255, 255)
            canvas.drawPath(bodyPath, borderPaint)
            val stripX = if (edge == OverlayEdge.RIGHT) w - 1.2f * density else 1.2f * density
            corePaint.strokeWidth = 2.4f * density
            corePaint.color = PlatformColor.argb(255, 158, 27, 59)
            canvas.drawLine(stripX, bodyTop + radius * 0.85f, stripX, bodyTop + visibleH - radius * 0.85f, corePaint)
            val cx = bodyLeft + visibleW * 0.58f
            val cy = bodyTop + visibleH / 2f
            val arm = 3.1f * density
            val dir = if (edge == OverlayEdge.RIGHT) -1f else 1f
            val tipX = cx + dir * arm
            chevronPaint.strokeWidth = 1.8f * density
            chevronPaint.color = PlatformColor.argb(255, 245, 246, 248)
            canvas.drawLine(tipX, cy - arm, cx - dir * arm * 0.35f, cy, chevronPaint)
            canvas.drawLine(tipX, cy + arm, cx - dir * arm * 0.35f, cy, chevronPaint)
            canvas.restoreToCount(save)
        } finally {
            runCatching { holder.unlockCanvasAndPost(canvas) }
        }
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downRawX = event.rawX
                downRawY = event.rawY
                lastRawY = event.rawY
                downTime = event.eventTime
                dragging = false
                swipeOpened = false
                removeCallbacks(longPressRunnable)
                postDelayed(longPressRunnable, LONG_PRESS_MILLIS)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                lastRawY = event.rawY
                val dx = event.rawX - downRawX
                val dy = event.rawY - downRawY
                if (!dragging && !swipeOpened) {
                    val inward = if (edge == OverlayEdge.RIGHT) -dx else dx
                    if (inward > swipeThreshold && abs(dy) < abs(inward) * 1.2f) {
                        swipeOpened = true
                        removeCallbacks(longPressRunnable)
                        val held = event.eventTime - downTime
                        if (!mistouchGuard || held >= MISTOUCH_HOLD_MILLIS) {
                            onOpen()
                        }
                        return true
                    }
                    if (abs(dy) > touchSlop && abs(dy) >= abs(dx)) {
                        dragging = true
                        removeCallbacks(longPressRunnable)
                        lastRawY = event.rawY
                        return true
                    }
                }
                if (dragging) {
                    val deltaY = event.rawY - lastRawY
                    lastRawY = event.rawY
                    if (deltaY != 0f) {
                        onDragDelta(deltaY)
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                removeCallbacks(longPressRunnable)
                if (swipeOpened) {
                    return true
                }
                if (dragging) {
                    dragging = false
                    onDragEnd()
                } else {
                    val held = event.eventTime - downTime
                    if (!mistouchGuard || held >= MISTOUCH_HOLD_MILLIS) {
                        onOpen()
                    }
                }
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                removeCallbacks(longPressRunnable)
                if (dragging) {
                    dragging = false
                    onDragEnd()
                }
                return true
            }
        }
        return super.onTouchEvent(event)
    }

    private companion object {
        const val MISTOUCH_HOLD_MILLIS = 140L
        const val LONG_PRESS_MILLIS = 320L
    }
}

class OverlayLifecycleOwner : LifecycleOwner, SavedStateRegistryOwner, ViewModelStoreOwner {

    private val registry = LifecycleRegistry(this)
    private val savedStateController = SavedStateRegistryController.create(this)

    override val lifecycle: Lifecycle
        get() = registry

    override val savedStateRegistry: SavedStateRegistry
        get() = savedStateController.savedStateRegistry

    override val viewModelStore: ViewModelStore = ViewModelStore()

    fun attach() {
        savedStateController.performRestore(null)
        registry.currentState = Lifecycle.State.RESUMED
    }

    fun destroy() {
        registry.currentState = Lifecycle.State.DESTROYED
        viewModelStore.clear()
    }
}

private fun Modifier.dockSurface(): Modifier = drawWithCache {
    val stroke = 0.75.dp.toPx()
    val r = 18.dp.toPx()
    val sheen = Brush.verticalGradient(
        colors = listOf(Color(0x0FFFFFFF), Color.Transparent),
        startY = 0f,
        endY = 96.dp.toPx()
    )
    onDrawWithContent {
        val w = this.size.width
        val h = this.size.height
        val cr = CornerRadius(r, r)
        drawRoundRect(color = Color(0xF20A0B0E), size = this.size, cornerRadius = cr)
        drawRoundRect(brush = sheen, size = this.size, cornerRadius = cr)
        drawContent()
        val inset = stroke / 2f
        drawRoundRect(
            color = Color(0xFF2A2A2E),
            topLeft = Offset(inset, inset),
            size = Size(max(0f, w - stroke), max(0f, h - stroke)),
            cornerRadius = CornerRadius(max(0f, r - inset), max(0f, r - inset)),
            style = Stroke(stroke)
        )
    }
}

@Composable
private fun dockLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text.uppercase(),
        color = PearlSecondary,
        style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
        maxLines = 1,
        modifier = modifier
    )
}

private enum class DockTab(val label: String) {
    ZFG("Z-FG"),
    METRICS("METRICS"),
    BOOST("BOOST"),
    AIM("AIM")
}

@Composable
private fun DockTabIcon(tab: DockTab, color: Color, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val sw = max(1.4f, w * 0.12f)
        when (tab) {
            DockTab.ZFG -> {
                val path = Path().apply {
                    moveTo(w * 0.62f, h * 0.08f)
                    lineTo(w * 0.22f, h * 0.55f)
                    lineTo(w * 0.47f, h * 0.55f)
                    lineTo(w * 0.36f, h * 0.92f)
                    lineTo(w * 0.78f, h * 0.44f)
                    lineTo(w * 0.53f, h * 0.44f)
                    close()
                }
                drawPath(path, color)
            }
            DockTab.METRICS -> {
                val baseY = h * 0.82f
                drawLine(color, Offset(w * 0.12f, baseY), Offset(w * 0.88f, baseY), strokeWidth = sw, cap = StrokeCap.Round)
                val barWidth = w * 0.13f
                val heights = listOf(0.28f, 0.5f, 0.38f)
                heights.forEachIndexed { index, fraction ->
                    val left = w * 0.2f + index * w * 0.24f
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, baseY - h * fraction),
                        size = Size(barWidth, h * fraction),
                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f)
                    )
                }
            }
            DockTab.BOOST -> {
                val rect = Size(w * 0.78f, h * 0.78f)
                drawArc(
                    color = color,
                    startAngle = 155f,
                    sweepAngle = 230f,
                    useCenter = false,
                    topLeft = Offset((w - rect.width) / 2f, h * 0.14f),
                    size = rect,
                    style = Stroke(width = sw, cap = StrokeCap.Round)
                )
                drawLine(
                    color = color,
                    start = Offset(w * 0.5f, h * 0.58f),
                    end = Offset(w * 0.7f, h * 0.3f),
                    strokeWidth = sw,
                    cap = StrokeCap.Round
                )
                drawCircle(color = color, radius = w * 0.07f, center = Offset(w * 0.5f, h * 0.58f))
            }
            DockTab.AIM -> {
                val center = Offset(w / 2f, h / 2f)
                val radius = w * 0.28f
                drawCircle(color = color, radius = radius, center = center, style = Stroke(width = sw))
                drawCircle(color = color, radius = w * 0.05f, center = center)
                val inner = radius * 0.35f
                val outer = radius * 1.12f
                drawLine(color, Offset(center.x, center.y - outer), Offset(center.x, center.y - inner), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(center.x, center.y + inner), Offset(center.x, center.y + outer), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(center.x - outer, center.y), Offset(center.x - inner, center.y), strokeWidth = sw, cap = StrokeCap.Round)
                drawLine(color, Offset(center.x + inner, center.y), Offset(center.x + outer, center.y), strokeWidth = sw, cap = StrokeCap.Round)
            }
        }
    }
}

@Composable
private fun ControlDock(
    edge: OverlayEdge,
    maxHeightDp: Dp,
    modifier: Modifier = Modifier,
    settingsState: State<EngineSettings>,
    statsState: State<EngineLiveSnapshot>,
    metricsState: State<MetricsSettings>,
    crosshairState: State<CrosshairSettings>,
    beaconState: State<BeaconSettings>,
    onSettings: (EngineSettings) -> Unit,
    onMetrics: (MetricsSettings) -> Unit,
    onMetricsPreview: (MetricsSettings) -> Unit,
    onSharpnessPreview: (Float) -> Unit,
    onHdrPreview: (Float) -> Unit,
    onMultiplierPreview: (Float) -> Unit,
    onQuickBoost: () -> Unit,
    onRefreshLock: (RefreshRateLock) -> Unit,
    onQuickFocus: () -> Unit,
    onBeaconPreview: (BeaconSettings) -> Unit,
    onBeaconCommit: (BeaconSettings) -> Unit,
    onCrosshairPreview: (CrosshairSettings) -> Unit,
    onCrosshairCommit: (CrosshairSettings) -> Unit,
    onClose: () -> Unit,
    onStop: () -> Unit
) {
    val settings = settingsState.value
    val stats = statsState.value
    val metrics = metricsState.value
    val crosshair = crosshairState.value
    val beacon = beaconState.value
    val context = LocalContext.current
    val booster by (context.applicationContext as FrameForgeApp)
        .container.boosterManager.state.collectAsStateWithLifecycle()
    var tab by remember { mutableStateOf(DockTab.ZFG) }
    val scrollState = rememberScrollState()
    val slide = remember { Animatable(0f) }
    val fade = remember { Animatable(0f) }
    var closing by remember { mutableStateOf(false) }
    LaunchedEffect(tab) { scrollState.scrollTo(0) }
    LaunchedEffect(Unit) {
        coroutineScope {
            launch {
                slide.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = 460f)
                )
            }
            launch {
                fade.animateTo(1f, tween(durationMillis = 180))
            }
        }
    }
    LaunchedEffect(closing) {
        if (!closing) {
            return@LaunchedEffect
        }
        coroutineScope {
            launch { fade.animateTo(0f, tween(durationMillis = 120)) }
            launch { slide.animateTo(0f, tween(durationMillis = 150)) }
        }
        onClose()
    }
    val dir = if (edge == OverlayEdge.RIGHT) 1f else -1f
    val density = LocalDensity.current
    val shiftPx = with(density) { 64.dp.toPx() }
    Column(
        modifier = modifier
            .width(282.dp)
            .heightIn(max = maxHeightDp)
            .graphicsLayer {
                translationX = dir * (1f - slide.value) * shiftPx
                alpha = fade.value
            }
            .clip(RoundedCornerShape(18.dp))
            .dockSurface()
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) { }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        DockHeader(stats = stats, onCloseRequest = { closing = true })
        DockTabs(selected = tab, onSelect = { tab = it })
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(scrollState),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            when (tab) {
                DockTab.ZFG -> ZfgTab(
                    settings = settings,
                    stats = stats,
                    onSettings = onSettings,
                    onSharpnessPreview = onSharpnessPreview,
                    onHdrPreview = onHdrPreview,
                    onMultiplierPreview = onMultiplierPreview
                )
                DockTab.METRICS -> DockMetricsTab(
                    metrics = metrics,
                    onMetrics = onMetrics,
                    onMetricsPreview = onMetricsPreview
                )
                DockTab.BOOST -> DockBoostTab(
                    settings = settings,
                    stats = stats,
                    beacon = beacon,
                    booster = booster,
                    onSettings = onSettings,
                    onQuickBoost = onQuickBoost,
                    onRefreshLock = onRefreshLock,
                    onQuickFocus = onQuickFocus,
                    onBeaconPreview = onBeaconPreview,
                    onBeaconCommit = onBeaconCommit,
                    onStop = onStop
                )
                DockTab.AIM -> DockAimTab(
                    crosshair = crosshair,
                    onPreview = onCrosshairPreview,
                    onCommit = onCrosshairCommit
                )
            }
        }
    }
}

@Composable
private fun DockHeader(
    stats: EngineLiveSnapshot,
    onCloseRequest: () -> Unit
) {
    val tick = rememberHapticTick()
    val fpsText = when {
        stats.outFps > 0 && stats.baseFps > 0 && stats.outFps > stats.baseFps + 1 -> "${stats.baseFps} → ${stats.outFps}"
        stats.currentFps > 0 -> "${stats.currentFps}"
        stats.outFps > 0 -> "${stats.outFps}"
        stats.nativeFps > 0 -> "${stats.nativeFps}"
        else -> "${stats.baseFps}"
    }
    val gpuText = if (stats.gpuPct >= 0f) "${stats.gpuPct.roundToInt()}%" else "--"
    val tempText = if (stats.tempC >= 0f) "${stats.tempC.roundToInt()}°C" else "--"
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = fpsText,
                    color = PearlWhite,
                    style = NumericStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    text = "FPS",
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(Modifier.height(3.dp))
            Text(
                text = "CPU ${stats.cpuPct.roundToInt()}%  GPU $gpuText  $tempText",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium),
                maxLines = 1
            )
        }
        Spacer(Modifier.width(8.dp))
        Column(horizontalAlignment = Alignment.End) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .clip(CircleShape)
                    .background(Color(0xFF16171C))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        tick()
                        onCloseRequest()
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "×",
                    color = PearlWhite.copy(alpha = 0.85f),
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Light
                )
            }
            Spacer(Modifier.height(5.dp))
            Text(
                text = stats.profileLabel.ifBlank { "GLOBAL" },
                color = PearlSecondary.copy(alpha = 0.85f),
                style = NumericStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Medium),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.width(96.dp),
                textAlign = TextAlign.End
            )
        }
    }
}

@Composable
private fun DockTabs(
    selected: DockTab,
    onSelect: (DockTab) -> Unit
) {
    val tick = rememberHapticTick()
    val tabs = DockTab.entries
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(44.dp)
        ) {
            tabs.forEach { tab ->
                val active = tab == selected
                val tint = if (active) PearlWhite else Color(0xFF777780)
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            tick()
                            onSelect(tab)
                        },
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            DockTabIcon(tab = tab, color = tint, modifier = Modifier.size(14.dp))
                            Spacer(Modifier.width(4.dp))
                            Text(
                                text = tab.label,
                                color = tint,
                                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium),
                                maxLines = 1
                            )
                        }
                        Box(
                            modifier = Modifier
                                .width(18.dp)
                                .height(2.5.dp)
                                .clip(CircleShape)
                                .background(if (active) Accent else Color.Transparent)
                        )
                    }
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color(0xFF1C1D22))
        )
    }
}

@Composable
private fun ZfgTab(
    settings: EngineSettings,
    stats: EngineLiveSnapshot,
    onSettings: (EngineSettings) -> Unit,
    onSharpnessPreview: (Float) -> Unit,
    onHdrPreview: (Float) -> Unit,
    onMultiplierPreview: (Float) -> Unit
) {
    val flowScale = snapFlowScale(settings.flowScale)
    val flowSelected = FlowScaleOptions.indexOf(flowScale)
    val custom = settings.customMultiplier && settings.multiplier > 1.001f
    val multiplierSelected = when {
        custom -> 3
        settings.multiplier <= 1.001f -> 0
        abs(settings.multiplier - 2f) <= 0.01f -> 1
        abs(settings.multiplier - 3f) <= 0.01f -> 2
        else -> 3
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        dockLabel("FRAME GENERATION")
        KineticSegmentedBar(
            options = listOf("OFF", "2×", "3×", "CUSTOM"),
            selected = multiplierSelected,
            onSelect = { index ->
                when (index) {
                    0 -> onSettings(settings.copy(multiplier = 1.0f, customMultiplier = false))
                    1 -> onSettings(settings.copy(multiplier = 2.0f, customMultiplier = false))
                    2 -> onSettings(settings.copy(multiplier = 3.0f, customMultiplier = false))
                    else -> {
                        val base = if (
                            settings.multiplier in CustomMultiplierMin..MultiplierMax &&
                            abs(settings.multiplier - 2f) > 0.01f &&
                            abs(settings.multiplier - 3f) > 0.01f
                        ) {
                            settings.multiplier
                        } else {
                            2.5f
                        }
                        onSettings(settings.copy(multiplier = snapMultiplier(base), customMultiplier = true))
                    }
                }
            }
        )
        if (multiplierSelected == 3) {
            DockMultiplierBar(
                value = if (custom) settings.multiplier.coerceIn(CustomMultiplierMin, MultiplierMax) else 2.5f,
                onPreview = onMultiplierPreview,
                onCommit = { value ->
                    onSettings(
                        settings.copy(
                            multiplier = snapMultiplier(value).coerceAtLeast(CustomMultiplierMin),
                            customMultiplier = true
                        )
                    )
                }
            )
        }
        val fpsHint = highBaseFpsHint(stats.baseFps, settings.multiplier, stats.displayRefreshHz)
        if (fpsHint.isNotBlank()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF141417))
                    .border(1.dp, Accent, RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 7.dp)
            ) {
                Text(
                    text = fpsHint,
                    color = PearlWhite.copy(alpha = 0.9f),
                    fontSize = 10.sp,
                    lineHeight = 14.sp
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("FLOW SCALE")
            Text(
                text = "${(flowScale * 100f).roundToInt()}%",
                color = Accent,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        KineticSegmentedBar(
            options = FlowScaleOptions.map { "${(it * 100f).roundToInt()}%" },
            selected = flowSelected,
            onSelect = { index -> onSettings(settings.copy(flowScale = FlowScaleOptions[index])) }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("SHARPNESS")
            Text(
                text = "${(settings.sharpness.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                color = Accent,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        DockScrubBar(
            value = settings.sharpness,
            onPreview = onSharpnessPreview,
            onCommit = { value -> onSettings(settings.copy(sharpness = value.coerceIn(0f, 1f))) }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("HDR VIBRANCE")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = "${(settings.hdrIntensity.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                    color = if (settings.hdrEnabled) Accent else PearlSecondary,
                    style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.width(10.dp))
                GlassSwitch(
                    checked = settings.hdrEnabled,
                    compact = true
                ) { checked -> onSettings(settings.copy(hdrEnabled = checked)) }
            }
        }
        DockScrubBar(
            value = settings.hdrIntensity,
            enabled = settings.hdrEnabled,
            onPreview = { value -> if (settings.hdrEnabled) onHdrPreview(value.coerceIn(0f, 1f)) },
            onCommit = { value -> onSettings(settings.copy(hdrIntensity = value.coerceIn(0f, 1f))) }
        )
    }
}

@Composable
private fun DockMetricsTab(
    metrics: MetricsSettings,
    onMetrics: (MetricsSettings) -> Unit,
    onMetricsPreview: (MetricsSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DockSwitchPill(
                label = "METRICS HUD",
                checked = metrics.hudVisible,
                modifier = Modifier.weight(1f)
            ) { onMetrics(metrics.copy(hudVisible = !metrics.hudVisible)) }
            DockSwitchPill(
                label = "LOCK DRAG",
                checked = metrics.locked,
                modifier = Modifier.weight(1f)
            ) { onMetrics(metrics.copy(locked = !metrics.locked)) }
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricToggleCell("FPS", metrics.showFps, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showFps = !metrics.showFps))
                }
                MetricToggleCell("AVG", metrics.showAvg, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showAvg = !metrics.showAvg))
                }
                MetricToggleCell("1% LOW", metrics.showLow1, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showLow1 = !metrics.showLow1))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricToggleCell("CPU", metrics.showCpu, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showCpu = !metrics.showCpu))
                }
                MetricToggleCell("RAM", metrics.showRam, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showRam = !metrics.showRam))
                }
                MetricToggleCell("GPU", metrics.showGpu, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showGpu = !metrics.showGpu))
                }
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MetricToggleCell("TEMP", metrics.showTemp, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showTemp = !metrics.showTemp))
                }
                MetricToggleCell("POWER", metrics.showPower, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showPower = !metrics.showPower))
                }
                MetricToggleCell("GRAPH", metrics.showGraph, Modifier.weight(1f)) {
                    onMetrics(metrics.copy(showGraph = !metrics.showGraph))
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("ACCENT COLOR")
            Text(
                text = HudModel.accentLabel(metrics.accentArgb),
                color = Accent,
                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudAccentColors.forEach { accent ->
                CircleSwatch(
                    color = Color(accent.argb),
                    selected = metrics.accentArgb == accent.argb,
                    onClick = { onMetrics(metrics.copy(accentArgb = accent.argb)) }
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("TRANSPARENCY")
            Text(
                text = "${(metrics.backgroundAlpha.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                color = Accent,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        DockScrubBar(
            value = metrics.backgroundAlpha,
            onPreview = { value -> onMetricsPreview(metrics.copy(backgroundAlpha = value.coerceIn(0f, 1f))) },
            onCommit = { value -> onMetrics(metrics.copy(backgroundAlpha = value.coerceIn(0f, 1f))) }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                dockLabel("LAYOUT")
                KineticSegmentedBar(
                    options = listOf("PILL", "STACKED"),
                    selected = if (metrics.layout == HudLayout.PILL) 0 else 1,
                    onSelect = { index ->
                        onMetrics(metrics.copy(layout = if (index == 0) HudLayout.PILL else HudLayout.STACKED))
                    }
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                dockLabel("SCALE")
                KineticSegmentedBar(
                    options = listOf("S", "M", "L"),
                    selected = metrics.scale.ordinal,
                    onSelect = { index ->
                        onMetrics(metrics.copy(scale = HudScale.entries.getOrElse(index) { HudScale.M }))
                    }
                )
            }
        }
    }
}

@Composable
private fun DockBoostTab(
    settings: EngineSettings,
    stats: EngineLiveSnapshot,
    beacon: BeaconSettings,
    booster: BoosterState,
    onSettings: (EngineSettings) -> Unit,
    onQuickBoost: () -> Unit,
    onRefreshLock: (RefreshRateLock) -> Unit,
    onQuickFocus: () -> Unit,
    onBeaconPreview: (BeaconSettings) -> Unit,
    onBeaconCommit: (BeaconSettings) -> Unit,
    onStop: () -> Unit
) {
    val tick = rememberHapticTick()
    val usedGb = stats.ramUsedMb / 1024f
    val totalMb = stats.ramTotalMb
    val freeGb = ((totalMb - stats.ramUsedMb).coerceAtLeast(0)) / 1024f
    val ramFraction = (stats.ramPct / 100f).coerceIn(0f, 1f)
    val spin = remember { Animatable(0f) }
    LaunchedEffect(booster.boosting) {
        if (booster.boosting) {
            while (isActive) {
                spin.snapTo(0f)
                spin.animateTo(1f, tween(durationMillis = 900, easing = LinearEasing))
            }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF111216))
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Column {
                    dockLabel("MEMORY")
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = if (totalMb > 0) String.format(Locale.US, "%.1f GB USED · %.1f GB FREE", usedGb, freeGb) else "-- GB USED",
                        color = PearlWhite,
                        style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
                        maxLines = 1
                    )
                }
                Text(
                    text = if (totalMb > 0) "${stats.ramPct.roundToInt()}%" else "--",
                    color = Accent,
                    style = NumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.Bold)
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(5.dp)
                    .clip(RoundedCornerShape(3.dp))
            ) {
                drawRoundRect(color = Color(0xFF1E1F26), size = size, cornerRadius = CornerRadius(size.height / 2f, size.height / 2f))
                if (ramFraction > 0.001f) {
                    val fillWidth = (size.width * ramFraction).coerceAtLeast(size.height)
                    drawRoundRect(
                        color = Accent,
                        size = Size(fillWidth, size.height),
                        cornerRadius = CornerRadius(size.height / 2f, size.height / 2f)
                    )
                }
            }
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(RoundedCornerShape(12.dp))
                .then(if (booster.boosting) Modifier.secondarySurface(12.dp) else Modifier.primaryPill())
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    enabled = !booster.boosting
                ) {
                    tick()
                    onQuickBoost()
                },
            contentAlignment = Alignment.Center
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (booster.boosting) {
                    Canvas(Modifier.size(14.dp)) {
                        drawArc(
                            color = Accent,
                            startAngle = spin.value * 360f,
                            sweepAngle = 250f,
                            useCenter = false,
                            style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    text = if (booster.boosting) "Boosting" else "Boost Now",
                    color = if (booster.boosting) PearlWhite else Color(0xFF000000),
                    style = NumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
        val result = booster.lastResult
        if (result != null && result.success) {
            Text(
                text = dockBoostResultLine(result),
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium),
                lineHeight = 13.sp
            )
        } else if (booster.boosting) {
            Text(
                text = "Reclaiming memory from background apps",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium)
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                dockLabel("REFRESH HZ LOCK")
                Text(
                    text = if (stats.refreshLockHz > 0) "${stats.refreshLockHz} HZ" else "AUTO",
                    color = Accent,
                    style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                )
            }
            KineticSegmentedBar(
                options = RefreshRateLock.entries.map { it.label },
                selected = RefreshRateLock.entries.indexOfFirst { it.hz == stats.refreshLockHz }.coerceAtLeast(0),
                onSelect = { index ->
                    onRefreshLock(RefreshRateLock.entries.getOrElse(index) { RefreshRateLock.AUTO })
                }
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DockSwitchPill(
                label = "FOCUS SHIELD",
                checked = stats.focusShieldOn,
                modifier = Modifier.weight(1f)
            ) { onQuickFocus() }
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(44.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .secondarySurface(12.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) {
                        tick()
                        onSettings(
                            settings.copy(
                                edge = if (settings.edge == OverlayEdge.LEFT) OverlayEdge.RIGHT else OverlayEdge.LEFT
                            )
                        )
                    },
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (settings.edge == OverlayEdge.LEFT) "BEACON LEFT" else "BEACON RIGHT",
                    color = PearlWhite,
                    style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                    maxLines = 1
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("BEACON OPACITY")
            Text(
                text = "${(beacon.opacity.coerceIn(0.35f, 1f) * 100f).roundToInt()}%",
                color = Accent,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        DockSliderRowRaw(
            value = beacon.opacity.coerceIn(0.35f, 1f),
            min = 0.35f,
            max = 1f,
            onPreview = { value -> onBeaconPreview(beacon.copy(opacity = value.coerceIn(0.35f, 1f))) },
            onCommit = { value -> onBeaconCommit(beacon.copy(opacity = value.coerceIn(0.35f, 1f))) }
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(Color(0xFF111216))
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    tick()
                    onStop()
                },
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = "STOP ENGINE",
                color = StatusPeak,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
    }
}

private fun dockBoostResultLine(result: BoostResult): String {
    val ram = if (result.ramFreedMb >= 1024L) {
        String.format(Locale.US, "%.2f GB", result.ramFreedMb / 1024f)
    } else {
        "${result.ramFreedMb} MB"
    }
    val cache = if (result.cacheFreedMb >= 1024L) {
        String.format(Locale.US, "%.2f GB", result.cacheFreedMb / 1024f)
    } else {
        "${result.cacheFreedMb} MB"
    }
    val seconds = String.format(Locale.US, "%.1f s", result.durationMs / 1000f)
    return "Stopped ${result.appsStopped} apps · +$ram RAM · $cache cache · $seconds"
}

@Composable
private fun DockAimTab(
    crosshair: CrosshairSettings,
    onPreview: (CrosshairSettings) -> Unit,
    onCommit: (CrosshairSettings) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("TACTICAL CROSSHAIR")
            GlassSwitch(
                checked = crosshair.enabled,
                compact = true
            ) { enabled -> onCommit(crosshair.copy(enabled = enabled)) }
        }
        KineticSegmentedBar(
            options = CrosshairShape.entries.map { it.label },
            selected = crosshair.shape.ordinal,
            onSelect = { index ->
                onCommit(crosshair.copy(shape = CrosshairShape.entries.getOrElse(index) { CrosshairShape.CROSS }))
            }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CrosshairColors.forEach { accent ->
                CircleSwatch(
                    color = Color(accent.argb),
                    selected = crosshair.colorArgb == accent.argb,
                    onClick = { onCommit(crosshair.copy(colorArgb = accent.argb)) }
                )
            }
            Spacer(Modifier.weight(1f))
            Text(
                text = crosshairAccentLabel(crosshair.colorArgb),
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
        DockSliderRow(
            label = "SIZE",
            value = crosshair.sizeDp,
            min = 4f,
            max = 32f,
            format = { "${it.roundToInt()} DP" },
            onPreview = { onPreview(crosshair.copy(sizeDp = it)) },
            onCommit = { onCommit(crosshair.copy(sizeDp = it)) }
        )
        DockSliderRow(
            label = "CENTER GAP",
            value = crosshair.gapDp,
            min = 0f,
            max = 14f,
            format = { "${it.roundToInt()} DP" },
            onPreview = { onPreview(crosshair.copy(gapDp = it)) },
            onCommit = { onCommit(crosshair.copy(gapDp = it)) }
        )
        DockSliderRow(
            label = "THICKNESS",
            value = crosshair.thicknessDp,
            min = 1f,
            max = 4f,
            format = { String.format(Locale.US, "%.1f DP", it) },
            onPreview = { onPreview(crosshair.copy(thicknessDp = it)) },
            onCommit = { onCommit(crosshair.copy(thicknessDp = it)) }
        )
        DockSliderRow(
            label = "OPACITY",
            value = crosshair.opacity,
            min = 0.25f,
            max = 1f,
            format = { "${(it.coerceIn(0.25f, 1f) * 100f).roundToInt()}%" },
            onPreview = { onPreview(crosshair.copy(opacity = it)) },
            onCommit = { onCommit(crosshair.copy(opacity = it)) }
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("1PX OUTLINE")
            GlassSwitch(
                checked = crosshair.outline,
                compact = true
            ) { outline -> onCommit(crosshair.copy(outline = outline)) }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "OFFSET X · ${crosshair.offsetX}",
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DockStepButton("−") {
                        onCommit(crosshair.copy(offsetX = (crosshair.offsetX - 1).coerceIn(-30, 30)))
                    }
                    Spacer(Modifier.width(8.dp))
                    DockStepButton("+") {
                        onCommit(crosshair.copy(offsetX = (crosshair.offsetX + 1).coerceIn(-30, 30)))
                    }
                }
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "OFFSET Y · ${crosshair.offsetY}",
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium)
                )
                Row(verticalAlignment = Alignment.CenterVertically) {
                    DockStepButton("−") {
                        onCommit(crosshair.copy(offsetY = (crosshair.offsetY - 1).coerceIn(-30, 30)))
                    }
                    Spacer(Modifier.width(8.dp))
                    DockStepButton("+") {
                        onCommit(crosshair.copy(offsetY = (crosshair.offsetY + 1).coerceIn(-30, 30)))
                    }
                }
            }
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .secondarySurface(10.dp)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null
                    ) { onCommit(crosshair.copy(offsetX = 0, offsetY = 0)) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "RESET",
                    color = PearlWhite,
                    style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
    }
}

@Composable
private fun MetricToggleCell(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tick = rememberHapticTick()
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Color(0xFF141417) else Color(0xFF0D0E11))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (active) Accent else Color(0xFF4A4A52))
            )
            Spacer(Modifier.width(5.dp))
            Text(
                text = label,
                color = if (active) PearlWhite else Color(0xFF9A9AA3),
                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun DockSwitchPill(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier
            .height(44.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF111216))
            .padding(horizontal = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            color = if (checked) PearlWhite else PearlSecondary,
            style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold),
            maxLines = 1,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(4.dp))
        GlassSwitch(
            checked = checked,
            compact = true,
            onChange = onChange
        )
    }
}

@Composable
private fun DockSliderRow(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    format: (Float) -> String,
    sliderValue: Float = value,
    enabled: Boolean = true,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val previewState = rememberUpdatedState(onPreview)
    val commitState = rememberUpdatedState(onCommit)
    val controller = remember {
        ScrubController(
            initial = sliderValue.coerceIn(min, max),
            min = min,
            max = max,
            step = 0f,
            onPreview = { previewState.value(it) },
            onCommit = { commitState.value(it) }
        )
    }
    LaunchedEffect(sliderValue) { controller.sync(sliderValue.coerceIn(min, max)) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel(label)
            Text(
                text = format(controller.value.floatValue),
                color = Accent.copy(alpha = if (enabled) 1f else 0.4f),
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        DockScrubTrack(
            controller = controller,
            modifier = Modifier.fillMaxWidth().height(28.dp),
            enabled = enabled
        )
    }
}

@Composable
private fun DockSliderRowRaw(
    value: Float,
    min: Float,
    max: Float,
    enabled: Boolean = true,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val previewState = rememberUpdatedState(onPreview)
    val commitState = rememberUpdatedState(onCommit)
    val controller = remember {
        ScrubController(
            initial = value.coerceIn(min, max),
            min = min,
            max = max,
            step = 0f,
            onPreview = { previewState.value(it) },
            onCommit = { commitState.value(it) }
        )
    }
    LaunchedEffect(value) { controller.sync(value.coerceIn(min, max)) }
    DockScrubTrack(
        controller = controller,
        modifier = Modifier.fillMaxWidth().height(28.dp),
        enabled = enabled
    )
}

@Composable
private fun DockScrubBar(
    value: Float,
    enabled: Boolean = true,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    DockSliderRowRaw(
        value = value,
        min = 0f,
        max = 1f,
        enabled = enabled,
        onPreview = onPreview,
        onCommit = onCommit
    )
}

@Composable
private fun DockScrubTrack(
    controller: ScrubController,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .alpha(if (enabled) 1f else 0.4f)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val width = size.width.toFloat().coerceAtLeast(1f)
                    controller.tap(offset.x / width)
                }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        controller.begin()
                        controller.drag(offset.x / width)
                    },
                    onDragEnd = { controller.end() },
                    onDragCancel = { controller.cancel() },
                    onHorizontalDrag = { change, _ ->
                        val width = size.width.toFloat().coerceAtLeast(1f)
                        controller.drag(change.position.x / width)
                        change.consume()
                    }
                )
            }
    ) {
        val fraction = controller.fractionOf(controller.value.floatValue).coerceIn(0f, 1f)
        val pad = 8.dp.toPx()
        val trackHeight = 6.dp.toPx()
        val trackTop = (size.height - trackHeight) / 2f
        val trackLeft = pad
        val trackWidth = max(1f, size.width - pad * 2f)
        val radius = CornerRadius(trackHeight / 2f, trackHeight / 2f)
        drawRoundRect(
            color = Color(0xFF1A1A1D),
            topLeft = Offset(trackLeft, trackTop),
            size = Size(trackWidth, trackHeight),
            cornerRadius = radius
        )
        val cy = size.height / 2f
        val thumbRadius = min(7.5.dp.toPx(), size.height * 0.3f)
        val thumbX = (trackLeft + trackWidth * fraction).coerceIn(thumbRadius, size.width - thumbRadius)
        if (fraction > 0.001f) {
            drawRoundRect(
                brush = Brush.horizontalGradient(listOf(AccentCore, Accent), startX = trackLeft, endX = trackLeft + trackWidth),
                topLeft = Offset(trackLeft, trackTop),
                size = Size((trackWidth * fraction).coerceAtLeast(trackHeight), trackHeight),
                cornerRadius = radius
            )
        }
        drawCircle(
            color = ObsidianVoid.copy(alpha = 0.45f),
            radius = thumbRadius + 2.dp.toPx(),
            center = Offset(thumbX, cy + 0.5.dp.toPx())
        )
        drawCircle(
            color = PearlWhite,
            radius = thumbRadius,
            center = Offset(thumbX, cy)
        )
    }
}

@Composable
private fun DockMultiplierBar(
    value: Float,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val previewState = rememberUpdatedState(onPreview)
    val commitState = rememberUpdatedState(onCommit)
    val controller = remember {
        ScrubController(
            initial = value.coerceIn(CustomMultiplierMin, MultiplierMax),
            min = CustomMultiplierMin,
            max = MultiplierMax,
            step = 0.1f,
            onPreview = { previewState.value(it) },
            onCommit = { commitState.value(snapMultiplier(it)) }
        )
    }
    LaunchedEffect(value) { controller.sync(value.coerceIn(CustomMultiplierMin, MultiplierMax)) }
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            dockLabel("CUSTOM MULTIPLIER")
            Row(verticalAlignment = Alignment.CenterVertically) {
                DockStepButton("−") { controller.nudge(-0.1f) }
                Spacer(Modifier.width(8.dp))
                Text(
                    text = formatMultiplier(controller.value.floatValue),
                    color = Accent,
                    style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                )
                Spacer(Modifier.width(8.dp))
                DockStepButton("+") { controller.nudge(0.1f) }
            }
        }
        DockScrubTrack(
            controller = controller,
            modifier = Modifier.fillMaxWidth().height(26.dp)
        )
    }
}

@Composable
private fun DockStepButton(
    label: String,
    onClick: () -> Unit
) {
    val tick = rememberHapticTick()
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(8.dp))
            .secondarySurface(8.dp)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = PearlWhite,
            style = NumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}
