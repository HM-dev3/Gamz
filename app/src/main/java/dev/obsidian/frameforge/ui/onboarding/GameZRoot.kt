package dev.obsidian.frameforge.ui.onboarding

import android.app.Activity
import android.content.Context
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.obsidian.frameforge.FrameForgeApp
import dev.obsidian.frameforge.ui.dashboard.BootSplashOverlay
import dev.obsidian.frameforge.ui.dashboard.DashboardScreen
import dev.obsidian.frameforge.ui.dashboard.DashboardViewModel
import dev.obsidian.frameforge.ui.dashboard.WirelessAdbSheet
import dev.obsidian.frameforge.ui.theme.ObsidianVoid
import kotlinx.coroutines.delay

private enum class RootStage {
    Permissions,
    Guide,
    Dashboard
}

private fun resolveStage(context: Context): RootStage {
    if (!OnboardingStore.permissionsDone(context)) {
        return RootStage.Permissions
    }
    if (!OnboardingStore.guideDone(context)) {
        return RootStage.Guide
    }
    return RootStage.Dashboard
}

@Composable
fun GameZRoot(viewModel: DashboardViewModel) {
    val context = LocalContext.current
    val application = context.applicationContext as FrameForgeApp
    val engineState by viewModel.engineState.collectAsStateWithLifecycle()
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val claimedSplash = remember { application.claimSplash() }
    var splashVisible by remember { mutableStateOf(claimedSplash) }
    var stage by remember {
        mutableStateOf<RootStage?>(
            if (claimedSplash) null else resolveStage(application)
        )
    }
    var guideFromDashboard by remember { mutableStateOf(false) }
    var permissionsFromSettings by remember { mutableStateOf(false) }
    var showGuideEngineSheet by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        if (splashVisible) {
            delay(2100)
            stage = resolveStage(application)
            splashVisible = false
        }
    }

    LaunchedEffect(splashVisible) {
        val window = (context as? Activity)?.window ?: return@LaunchedEffect
        val controller = WindowCompat.getInsetsController(window, window.decorView)
        if (splashVisible) {
            controller.systemBarsBehavior =
                WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            controller.hide(WindowInsetsCompat.Type.systemBars())
        } else {
            controller.show(WindowInsetsCompat.Type.systemBars())
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        when (stage) {
            RootStage.Permissions -> PermissionsWizardScreen(
                onContinue = {
                    OnboardingStore.setPermissionsDone(context)
                    permissionsFromSettings = false
                    stage = if (OnboardingStore.guideDone(context)) {
                        RootStage.Dashboard
                    } else {
                        RootStage.Guide
                    }
                },
                onClose = if (permissionsFromSettings) {
                    {
                        permissionsFromSettings = false
                        stage = RootStage.Dashboard
                    }
                } else {
                    null
                },
                updateLatest = uiState.updateLatest,
                updateAvailable = uiState.updateAvailable,
                updateDismissed = uiState.updateDismissed,
                onDismissUpdate = viewModel::dismissUpdate
            )
            RootStage.Guide -> HowItWorksGuideScreen(
                onEnterGameZ = {
                    OnboardingStore.setGuideDone(context)
                    guideFromDashboard = false
                    stage = RootStage.Dashboard
                },
                onOpenWirelessDebugging = {
                    OnboardingPermissions.openWirelessDebugging(context)
                },
                onActivateEngineNow = { showGuideEngineSheet = true },
                onClose = if (guideFromDashboard) {
                    {
                        guideFromDashboard = false
                        stage = RootStage.Dashboard
                    }
                } else {
                    null
                },
                updateLatest = uiState.updateLatest,
                updateAvailable = uiState.updateAvailable,
                updateDismissed = uiState.updateDismissed,
                onDismissUpdate = viewModel::dismissUpdate
            )
            RootStage.Dashboard -> DashboardScreen(
                viewModel = viewModel,
                onOpenGuide = {
                    guideFromDashboard = true
                    stage = RootStage.Guide
                },
                onOpenPermissions = {
                    permissionsFromSettings = true
                    stage = RootStage.Permissions
                }
            )
            null -> Box(Modifier.fillMaxSize())
        }
        BootSplashOverlay(visible = splashVisible)
    }

    if (showGuideEngineSheet) {
        WirelessAdbSheet(
            state = engineState,
            pcCommand = viewModel.pcAdbCommand,
            onDismiss = { showGuideEngineSheet = false },
            onPair = viewModel::pairAndActivate,
            onPairWithPort = viewModel::pairWithPort,
            onStartPairingNotification = viewModel::startPairingNotification,
            onAutoConnect = viewModel::autoConnectEngine,
            onConnectWithPort = viewModel::connectWithPort,
            onActivateRoot = viewModel::activateRootEngine,
            onActivateLocalAdb = viewModel::activateLocalAdbEngine,
            onStartDiscovery = viewModel::startEngineDiscovery,
            updateLatest = uiState.updateLatest,
            updateAvailable = uiState.updateAvailable,
            updateDismissed = uiState.updateDismissed,
            onDismissUpdate = viewModel::dismissUpdate
        )
    }
}
