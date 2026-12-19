package dev.obsidian.frameforge.ui.dashboard

import android.media.projection.MediaProjectionConfig
import android.media.projection.MediaProjectionManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.obsidian.frameforge.FrameForgeApp
import dev.obsidian.frameforge.data.CommunityLinks
import dev.obsidian.frameforge.data.LibraryApp
import dev.obsidian.frameforge.overlay.GameOverlayService
import dev.obsidian.frameforge.ui.components.GameZTopBar
import dev.obsidian.frameforge.ui.components.LineIcons
import dev.obsidian.frameforge.ui.components.StarfieldBackground
import dev.obsidian.frameforge.ui.components.UpdateBanner
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.ObsidianVoid
import dev.obsidian.frameforge.ui.theme.PearlWhite
import kotlinx.coroutines.delay

private data class TabSpec(
    val label: String,
    val icon: ImageVector
)

private val Tabs = listOf(
    TabSpec("Engine", LineIcons.Engine),
    TabSpec("Booster", LineIcons.Booster),
    TabSpec("Metrics", LineIcons.Metrics),
    TabSpec("Games", LineIcons.Games)
)

@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onOpenGuide: () -> Unit = {},
    onOpenPermissions: () -> Unit = {}
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val consentRequest by viewModel.consentRequest.collectAsStateWithLifecycle()
    val stopReason by GameOverlayService.lastStopReason.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val view = LocalView.current
    var showEngineSheet by remember { mutableStateOf(false) }
    var showAddSheet by remember { mutableStateOf(false) }
    var profileGame by remember { mutableStateOf<LibraryApp?>(null) }
    var showHistorySheet by remember { mutableStateOf(false) }
    var showSettingsSheet by remember { mutableStateOf(false) }
    var selectedTab by remember { mutableIntStateOf(0) }
    var splashVisible by remember { mutableStateOf((context.applicationContext as FrameForgeApp).claimSplash()) }
    val captureLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        viewModel.onCaptureConsent(context, result.resultCode, result.data)
    }

    LaunchedEffect(consentRequest) {
        if (consentRequest != null) {
            val manager = context.getSystemService(MediaProjectionManager::class.java)
            val intent = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                manager.createScreenCaptureIntent(MediaProjectionConfig.createConfigForDefaultDisplay())
            } else {
                manager.createScreenCaptureIntent()
            }
            captureLauncher.launch(intent)
            viewModel.consumeConsentRequest()
        }
    }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.onForeground(context)
    }

    LaunchedEffect(splashVisible) {
        val window = (context as? android.app.Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, view)
        if (splashVisible) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    LaunchedEffect(Unit) {
        delay(2100)
        splashVisible = false
    }

    LaunchedEffect(Unit) {
        withFrameNanos { }
        viewModel.onFirstFrame()
    }

    val lsfgLabel = when {
        !state.lsfg.hardwareSupported -> "Z FRAME GENERATOR · UNSUPPORTED GPU"
        state.lsfgActiveSet == 1 -> "Z FRAME GENERATOR · FP16 READY"
        state.lsfgActiveSet == 2 -> "Z FRAME GENERATOR · FP32 READY"
        state.lsfgActiveSet == 3 -> "Z FRAME GENERATOR · HYBRID READY"
        state.lsfgActiveSet == 4 -> "Z FRAME GENERATOR · VULKAN 1.1 FLOW READY"
        state.lsfg.engineMode == "vk11" && state.lsfg.ready -> "Z FRAME GENERATOR · VULKAN 1.1 FLOW READY"
        state.lsfg.ready -> "Z FRAME GENERATOR · READY"
        else -> "Z FRAME GENERATOR · UNAVAILABLE"
    }
    val systemMetrics = if (state.live.running && state.live.ramTotalMb > 0) {
        dev.obsidian.frameforge.shizuku.SystemMetrics(
            cpuPct = state.live.cpuPct,
            ramPct = state.live.ramPct,
            ramUsedMb = state.live.ramUsedMb,
            ramTotalMb = state.live.ramTotalMb,
            gpuPct = state.live.gpuPct,
            gpuNode = state.live.gpuNode,
            tempC = state.live.tempC,
            tempNode = state.live.tempNode,
            powerW = state.live.powerW,
            powerNode = state.live.powerNode
        )
    } else {
        state.systemMetrics
    }
    val latestSession = state.sessions.firstOrNull()

    Box(modifier = Modifier.fillMaxSize().background(ObsidianVoid)) {
        StarfieldBackground(modifier = Modifier.fillMaxSize())
        Column(modifier = Modifier.fillMaxSize()) {
            GameZTopBar(
                engineState = engineState,
                onOpenEngine = { showEngineSheet = true },
                onOpenGuide = onOpenGuide,
                onOpenSettings = { showSettingsSheet = true }
            )
            val updateInfo = state.updateLatest
            AnimatedVisibility(
                visible = state.updateAvailable && !state.updateDismissed && updateInfo != null,
                enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
            ) {
                if (updateInfo != null) {
                    UpdateBanner(
                        update = updateInfo,
                        onUpdate = {
                            val url = updateInfo.releaseUrl.ifBlank { updateInfo.apkUrl }
                            CommunityLinks.open(context, url)
                        },
                        onDismiss = viewModel::dismissUpdate
                    )
                }
            }
            Box(modifier = Modifier.weight(1f)) {
                AnimatedContent(
                    targetState = selectedTab,
                    transitionSpec = {
                        val forward = targetState > initialState
                        (slideInHorizontally(
                            animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                        ) { fullWidth -> if (forward) fullWidth else -fullWidth } +
                            fadeIn(tween(durationMillis = 220, easing = FastOutSlowInEasing))) togetherWith
                            (slideOutHorizontally(
                                animationSpec = tween(durationMillis = 220, easing = FastOutSlowInEasing)
                            ) { fullWidth -> if (forward) -fullWidth else fullWidth } +
                                fadeOut(tween(durationMillis = 180, easing = FastOutSlowInEasing)))
                    },
                    label = "tab_transition"
                ) { tab ->
                    when (tab) {
                        0 -> EngineTab(
                            settings = state.settings,
                            overlayRunning = state.overlayRunning,
                            lsfgReady = state.lsfg.ready || state.live.lsfgReady,
                            lsfgLabel = lsfgLabel,
                            hardwareSupported = state.lsfg.hardwareSupported,
                            gpuName = state.lsfg.gpuName,
                            vulkanApi = state.lsfg.vulkanApi,
                            live = state.live,
                            engineState = engineState,
                            message = state.message,
                            stopReason = if (state.overlayRunning) "" else stopReason,
                            focus = state.focus,
                            refreshLock = state.refreshLock,
                            beacon = state.beacon,
                            onStartStop = {
                                if (state.overlayRunning) {
                                    viewModel.stopOverlay(context)
                                } else {
                                    viewModel.startOverlay(context)
                                }
                            },
                            onMultiplierPreset = viewModel::setMultiplierPreset,
                            onMultiplierCustom = viewModel::selectCustomMultiplier,
                            onMultiplierPreview = viewModel::previewMultiplier,
                            onMultiplierCommit = viewModel::commitCustomMultiplier,
                            onSharpnessPreview = viewModel::previewSharpness,
                            onSharpness = viewModel::setSharpness,
                            onFlowScale = viewModel::setFlowScale,
                            onHdrToggle = viewModel::setHdrEnabled,
                            onHdrPreview = viewModel::previewHdrVibrance,
                            onHdr = viewModel::setHdrIntensity,
                            onFocusChange = viewModel::applyFocus,
                            onRefreshLockChange = viewModel::applyRefreshLock,
                            onBeaconPreview = viewModel::previewBeacon,
                            onBeaconChange = viewModel::applyBeacon,
                            onEdgeChange = viewModel::setEdge,
                            anyAppOverlay = state.anyAppOverlay,
                            onAnyAppOverlayChange = viewModel::setAnyAppOverlay
                        )
                        1 -> BoosterTab(
                            booster = state.booster,
                            metrics = systemMetrics,
                            connected = engineState.connected,
                            onBoost = viewModel::boosterBoostNow,
                            onAutoBoost = viewModel::boosterSetAutoBoost,
                            onSetEnabled = viewModel::boosterSetEnabled,
                            onSelectAll = viewModel::boosterSelectAll,
                            onDeselectAll = viewModel::boosterDeselectAll,
                            onRefresh = viewModel::boosterRefresh
                        )
                        2 -> MetricsTab(
                            metrics = state.metrics,
                            live = state.live,
                            system = systemMetrics,
                            crosshair = state.crosshair,
                            latestSession = latestSession,
                            onChange = viewModel::applyMetrics,
                            onCrosshairChange = { updated, commit ->
                                if (commit) {
                                    viewModel.applyCrosshair(updated)
                                } else {
                                    viewModel.previewCrosshair(updated)
                                }
                            },
                            onOpenHistory = { showHistorySheet = true }
                        )
                        else -> GamesTab(
                            games = state.games,
                            loading = state.loading,
                            hiddenCount = state.games.count { it.hidden },
                            latestSession = latestSession,
                            profiles = state.games.associate { game ->
                                game.packageName to (state.profiles[game.packageName] ?: viewModel.globalSeedProfile(game.packageName))
                            },
                            message = state.message,
                            engineConnected = engineState.connected,
                            onOpenEngine = { showEngineSheet = true },
                            onLaunch = { game -> viewModel.launchGame(context, game) },
                            onOpenProfile = { game -> profileGame = game },
                            onOpenAdd = { showAddSheet = true },
                            onRestoreHidden = viewModel::restoreAllHidden,
                            onOpenHistory = { showHistorySheet = true }
                        )
                    }
                }
            }
            BottomNavigationBar(
                selected = selectedTab,
                onSelect = { selectedTab = it }
            )
        }
        BootSplashOverlay(visible = splashVisible)
    }

    if (showEngineSheet) {
        WirelessAdbSheet(
            state = engineState,
            pcCommand = viewModel.pcAdbCommand,
            onDismiss = { showEngineSheet = false },
            onPair = viewModel::pairAndActivate,
            onPairWithPort = viewModel::pairWithPort,
            onStartPairingNotification = viewModel::startPairingNotification,
            onAutoConnect = viewModel::autoConnectEngine,
            onConnectWithPort = viewModel::connectWithPort,
            onActivateRoot = viewModel::activateRootEngine,
            onActivateLocalAdb = viewModel::activateLocalAdbEngine,
            onStartDiscovery = viewModel::startEngineDiscovery,
            updateLatest = state.updateLatest,
            updateAvailable = state.updateAvailable,
            updateDismissed = state.updateDismissed,
            onDismissUpdate = viewModel::dismissUpdate
        )
    }
    if (showAddSheet) {
        GameAddSheet(
            allApps = state.allApps,
            libraryPackages = state.games.map { it.packageName }.toSet(),
            hiddenCount = state.games.count { it.hidden },
            onToggle = { app, add ->
                if (add) {
                    viewModel.addApp(app.packageName)
                } else {
                    viewModel.removeApp(app)
                }
            },
            onRestoreHidden = { viewModel.restoreAllHidden() },
            onDismiss = { showAddSheet = false }
        )
    }
    val activeProfileGame = profileGame
    if (activeProfileGame != null) {
        val liveGame = state.games.firstOrNull { it.packageName == activeProfileGame.packageName } ?: activeProfileGame
        GameProfileSheet(
            game = liveGame,
            initialProfile = viewModel.profileFor(liveGame.packageName),
            globalSeed = viewModel.globalSeedProfile(liveGame.packageName),
            hidden = liveGame.hidden,
            onSave = { profile -> viewModel.saveProfile(liveGame.packageName, profile) },
            onToggleHide = { hidden -> viewModel.setHidden(liveGame.packageName, hidden) },
            onDismiss = { profileGame = null }
        )
    }
    if (showHistorySheet) {
        SessionHistorySheet(
            sessions = state.sessions,
            onDismiss = { showHistorySheet = false }
        )
    }
    if (showSettingsSheet) {
        GameZSettingsSheet(
            onDismiss = { showSettingsSheet = false },
            onOpenGuide = {
                showSettingsSheet = false
                onOpenGuide()
            },
            onOpenPermissions = {
                showSettingsSheet = false
                onOpenPermissions()
            },
            updateLatest = state.updateLatest,
            updateAvailable = state.updateAvailable,
            updateChecking = state.updateChecking,
            updateMessage = state.updateMessage,
            onCheckUpdates = { viewModel.checkForUpdates(manual = true) }
        )
    }
}

@Composable
private fun BottomNavigationBar(
    selected: Int,
    onSelect: (Int) -> Unit
) {
    val tick = rememberHapticTick()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(Color(0xFF050506))
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(0.5.dp)
                .background(Color(0xFF1C1C20))
        )
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .height(58.dp)
        ) {
            Tabs.forEachIndexed { index, tab ->
                val active = index == selected
                val tint = if (active) PearlWhite else Color(0xFF66666E)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(
                            interactionSource = remember { MutableInteractionSource() },
                            indication = null
                        ) {
                            tick()
                            onSelect(index)
                        },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = tab.label,
                        tint = tint,
                        modifier = Modifier.size(21.dp)
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = tab.label,
                        color = tint,
                        fontSize = 10.sp,
                        fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                        letterSpacing = 0.1.sp
                    )
                    Spacer(Modifier.height(3.dp))
                    Box(
                        modifier = Modifier
                            .width(14.dp)
                            .height(2.dp)
                            .background(if (active) Accent else Color.Transparent)
                    )
                }
            }
        }
    }
}
