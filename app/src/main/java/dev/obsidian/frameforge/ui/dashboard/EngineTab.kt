package dev.obsidian.frameforge.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.data.FocusShieldSettings
import dev.obsidian.frameforge.data.RefreshRateLock
import dev.obsidian.frameforge.overlay.BeaconSettings
import dev.obsidian.frameforge.overlay.CustomMultiplierMin
import dev.obsidian.frameforge.overlay.EngineLiveSnapshot
import dev.obsidian.frameforge.overlay.EngineSettings
import dev.obsidian.frameforge.overlay.FlowScaleOptions
import dev.obsidian.frameforge.overlay.MultiplierMax
import dev.obsidian.frameforge.overlay.OverlayEdge
import dev.obsidian.frameforge.overlay.ScrubController
import dev.obsidian.frameforge.overlay.formatMultiplier
import dev.obsidian.frameforge.overlay.highBaseFpsHint
import dev.obsidian.frameforge.overlay.snapFlowScale
import dev.obsidian.frameforge.privileged.PrivilegedEngineState
import dev.obsidian.frameforge.ui.components.LabeledMultiplierBar
import dev.obsidian.frameforge.ui.components.LabeledPercentBar
import dev.obsidian.frameforge.ui.components.MicroHeader
import dev.obsidian.frameforge.ui.components.PrecisionCapsuleScrubber
import dev.obsidian.frameforge.ui.components.PrecisionDivider
import dev.obsidian.frameforge.ui.components.PrecisionSegmented
import dev.obsidian.frameforge.ui.components.PrecisionSwitch
import dev.obsidian.frameforge.ui.components.ScrubPercentText
import dev.obsidian.frameforge.ui.components.ToggleRow
import dev.obsidian.frameforge.ui.components.pressable
import dev.obsidian.frameforge.ui.components.primaryPill
import dev.obsidian.frameforge.ui.components.secondarySurface
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentInk
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.HeroNumericStyle
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun EngineTab(
    settings: EngineSettings,
    overlayRunning: Boolean,
    lsfgReady: Boolean,
    lsfgLabel: String,
    hardwareSupported: Boolean = true,
    gpuName: String = "",
    vulkanApi: String = "",
    live: EngineLiveSnapshot,
    engineState: PrivilegedEngineState,
    message: String,
    stopReason: String,
    focus: FocusShieldSettings,
    refreshLock: RefreshRateLock,
    beacon: BeaconSettings,
    onStartStop: () -> Unit,
    onMultiplierPreset: (Float) -> Unit,
    onMultiplierCustom: () -> Unit,
    onMultiplierPreview: (Float) -> Unit,
    onMultiplierCommit: (Float) -> Unit,
    onSharpnessPreview: (Float) -> Unit,
    onSharpness: (Float) -> Unit,
    onFlowScale: (Float) -> Unit,
    onHdrToggle: (Boolean) -> Unit,
    onHdrPreview: (Float) -> Unit,
    onHdr: (Float) -> Unit,
    onFocusChange: (FocusShieldSettings) -> Unit,
    onRefreshLockChange: (RefreshRateLock) -> Unit,
    onBeaconPreview: (BeaconSettings) -> Unit,
    onBeaconChange: (BeaconSettings) -> Unit,
    onEdgeChange: (OverlayEdge) -> Unit,
    anyAppOverlay: Boolean = false,
    onAnyAppOverlayChange: (Boolean) -> Unit = {}
) {
    val custom = settings.customMultiplier && settings.multiplier > 1.001f
    val multiplierSelected = when {
        custom -> 3
        settings.multiplier <= 1.001f -> 0
        abs(settings.multiplier - 2f) <= 0.01f -> 1
        abs(settings.multiplier - 3f) <= 0.01f -> 2
        else -> 3
    }
    val flowScale = snapFlowScale(settings.flowScale)
    val flowSelected = FlowScaleOptions.indexOf(flowScale)
    val armed = overlayRunning
    val fpsText = if (live.running) {
        if (settings.multiplier > 1.001f && live.lsfgReady) {
            "${live.baseFps} → ${live.outFps} FPS"
        } else if (live.currentFps > 0) {
            "${live.currentFps} FPS"
        } else {
            "-- FPS"
        }
    } else {
        "-- FPS"
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 6.dp, bottom = 32.dp)
    ) {
        MicroHeader(
            text = when {
                !hardwareSupported -> "Z FRAME GENERATOR · UNSUPPORTED GPU"
                !lsfgReady -> "Z FRAME GENERATOR · STANDBY"
                armed -> "$lsfgLabel · ARMED"
                else -> lsfgLabel.ifBlank { "Z FRAME GENERATOR · READY" }
            }
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = modeLabel(settings),
            color = PearlWhite,
            style = HeroNumericStyle.copy(fontSize = 58.sp, lineHeight = 62.sp),
            maxLines = 1
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Present  $fpsText",
            color = PearlSecondary,
            style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
        )
        Spacer(Modifier.height(18.dp))
        ArmEngineButton(armed = armed, onStartStop = onStartStop)
        val fpsHint = if (armed && live.running) {
            highBaseFpsHint(live.baseFps, settings.multiplier, live.displayRefreshHz)
        } else {
            ""
        }
        if (fpsHint.isNotBlank()) {
            Spacer(Modifier.height(10.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF141417))
                    .border(BorderStroke(1.dp, Accent), RoundedCornerShape(14.dp))
                    .padding(horizontal = 12.dp, vertical = 10.dp)
            ) {
                Text(
                    text = fpsHint,
                    color = PearlWhite.copy(alpha = 0.9f),
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
        if (!hardwareSupported) {
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .background(GlassRaised)
                    .border(BorderStroke(1.dp, Accent), RoundedCornerShape(16.dp))
                    .padding(horizontal = 14.dp, vertical = 12.dp)
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(
                        text = "FRAME GENERATION UNAVAILABLE",
                        color = Accent,
                        style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                    )
                    Text(
                        text = "${gpuName.ifBlank { "This GPU" }} does not expose the required Vulkan 1.1 compute storage formats (${vulkanApi.ifBlank { "1.0" }}). HUD, Deep Booster, Crosshair, and Refresh Lock remain active with zero overhead.",
                        color = PearlSecondary,
                        fontSize = 12.sp,
                        lineHeight = 17.sp
                    )
                }
            }
        }
        if (message.isNotBlank()) {
            Spacer(Modifier.height(12.dp))
            Text(
                text = message,
                color = PearlSecondary,
                fontSize = 12.sp
            )
        }
        if (stopReason.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = "Stopped · ${formatStopReason(stopReason)}",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 11.sp)
            )
        }
        SectionGap()
        SectionHeader(label = "FRAME GENERATION", value = modeLabel(settings), accentValue = true)
        Spacer(Modifier.height(10.dp))
        PrecisionSegmented(
            options = listOf("OFF", "2×", "3×", "CUSTOM"),
            selected = multiplierSelected,
            onClick = { index ->
                when (index) {
                    0 -> onMultiplierPreset(1.0f)
                    1 -> onMultiplierPreset(2.0f)
                    2 -> onMultiplierPreset(3.0f)
                    else -> onMultiplierCustom()
                }
            }
        )
        if (multiplierSelected == 3) {
            Spacer(Modifier.height(10.dp))
            LabeledMultiplierBar(
                value = if (custom) settings.multiplier.coerceIn(CustomMultiplierMin, MultiplierMax) else 2.5f,
                onPreview = onMultiplierPreview,
                onCommit = onMultiplierCommit
            )
        }
        SectionGap()
        SectionHeader(
            label = "FLOW SCALE",
            value = "${(flowScale * 100f).roundToInt()}%",
            accentValue = true
        )
        Spacer(Modifier.height(10.dp))
        PrecisionSegmented(
            options = FlowScaleOptions.map { "${(it * 100f).roundToInt()}%" },
            selected = flowSelected,
            onClick = { index -> onFlowScale(FlowScaleOptions[index]) }
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = "Motion-tracking resolution · lower (25%–35%) runs cooler and faster",
            color = PearlSecondary,
            fontSize = 11.sp,
            lineHeight = 15.sp
        )
        SectionGap()
        MicroHeader("VISUAL ENHANCEMENT")
        Spacer(Modifier.height(12.dp))
        LabeledPercentBar(
            label = "Spatial sharpness",
            value = settings.sharpness,
            onPreview = onSharpnessPreview,
            onCommit = onSharpness
        )
        Spacer(Modifier.height(14.dp))
        LabeledPercentBar(
            label = "HDR vibrance",
            value = settings.hdrIntensity,
            onPreview = onHdrPreview,
            onCommit = onHdr,
            enabled = settings.hdrEnabled,
            header = { state ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    PrecisionSwitch(
                        checked = settings.hdrEnabled,
                        onChange = onHdrToggle
                    )
                    Spacer(Modifier.width(10.dp))
                    ScrubPercentText(state)
                }
            }
        )
        SectionGap()
        SectionHeader(
            label = "OVERLAY TRIGGER",
            value = if (settings.edge == OverlayEdge.LEFT) "Left" else "Right",
            accentValue = false
        )
        Spacer(Modifier.height(10.dp))
        PrecisionSegmented(
            options = listOf("Left", "Right"),
            selected = if (settings.edge == OverlayEdge.LEFT) 0 else 1,
            onClick = { index ->
                onEdgeChange(if (index == 0) OverlayEdge.LEFT else OverlayEdge.RIGHT)
            }
        )
        Spacer(Modifier.height(14.dp))
        BeaconOpacityControl(
            beacon = beacon,
            onPreview = onBeaconPreview,
            onCommit = onBeaconChange
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Auto-pause",
                    color = PearlWhite.copy(alpha = 0.86f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Pauses over Notification Shade and Home",
                    color = PearlSecondary,
                    fontSize = 11.sp
                )
            }
            Text(
                text = "Active",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Medium)
            )
        }
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                Text(
                    text = "All foreground apps",
                    color = PearlWhite.copy(alpha = 0.86f),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = "Activate HUD & engine in unlisted or modded games",
                    color = PearlSecondary,
                    fontSize = 11.sp
                )
            }
            PrecisionSwitch(
                checked = anyAppOverlay,
                onChange = onAnyAppOverlayChange
            )
        }
        SectionGap()
        MicroHeader("FOCUS SHIELD")
        Spacer(Modifier.height(10.dp))
        ToggleRow(
            label = "Silence notifications & calls",
            checked = focus.silenceNotifications,
            onChange = { onFocusChange(focus.copy(silenceNotifications = it)) }
        )
        Spacer(Modifier.height(10.dp))
        ToggleRow(
            label = "Auto-brightness lock",
            checked = focus.autoBrightnessLock,
            onChange = { onFocusChange(focus.copy(autoBrightnessLock = it)) }
        )
        Spacer(Modifier.height(10.dp))
        ToggleRow(
            label = "Edge mistouch guard",
            checked = focus.mistouchGuard,
            onChange = { onFocusChange(focus.copy(mistouchGuard = it)) }
        )
        SectionGap()
        SectionHeader(
            label = "REFRESH RATE LOCK",
            value = if (refreshLock.hz > 0) "${refreshLock.hz} Hz" else "Auto",
            accentValue = true
        )
        Spacer(Modifier.height(10.dp))
        PrecisionSegmented(
            options = RefreshRateLock.entries.map { it.label },
            selected = refreshLock.ordinal,
            onClick = { index ->
                onRefreshLockChange(RefreshRateLock.entries.getOrElse(index) { RefreshRateLock.AUTO })
            }
        )
        if (live.overrideStatus.isNotBlank()) {
            Spacer(Modifier.height(8.dp))
            Text(
                text = live.overrideStatus,
                color = PearlSecondary,
                fontSize = 11.sp
            )
        }
        if (!engineState.connected && engineState.message.isNotBlank()) {
            Spacer(Modifier.height(18.dp))
            Text(
                text = engineState.message,
                color = PearlSecondary.copy(alpha = 0.8f),
                fontSize = 11.sp
            )
        }
    }
}

@Composable
private fun SectionGap() {
    Spacer(Modifier.height(22.dp))
    PrecisionDivider()
    Spacer(Modifier.height(18.dp))
}

@Composable
private fun SectionHeader(
    label: String,
    value: String,
    accentValue: Boolean
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MicroHeader(label)
        Text(
            text = value,
            color = if (accentValue) Accent else PearlSecondary,
            style = NumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

@Composable
private fun ArmEngineButton(
    armed: Boolean,
    onStartStop: () -> Unit
) {
    val tick = rememberHapticTick()
    val idleAlpha by androidx.compose.animation.core.animateFloatAsState(
        targetValue = if (armed) 0f else 1f,
        animationSpec = tween(durationMillis = 220),
        label = "arm_fill"
    )
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .pressable(scaleDown = 0.98f) {
                tick()
                onStartStop()
            },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .matchParentSize()
                .alpha(idleAlpha)
                .primaryPill()
        )
        Box(
            modifier = Modifier
                .matchParentSize()
                .alpha(1f - idleAlpha)
                .secondarySurface(12.dp)
        )
        AnimatedContent(
            targetState = armed,
            transitionSpec = {
                fadeIn(tween(durationMillis = 180)) togetherWith fadeOut(tween(durationMillis = 120))
            },
            label = "arm_label"
        ) { isArmed ->
            Text(
                text = if (isArmed) "Disarm Engine" else "Arm Engine",
                color = if (isArmed) PearlWhite else AccentInk,
                fontWeight = FontWeight.SemiBold,
                fontSize = 14.sp,
                letterSpacing = 0.2.sp
            )
        }
    }
}

@Composable
private fun BeaconOpacityControl(
    beacon: BeaconSettings,
    onPreview: (BeaconSettings) -> Unit,
    onCommit: (BeaconSettings) -> Unit
) {
    val previewState = rememberUpdatedState(onPreview)
    val commitState = rememberUpdatedState(onCommit)
    val beaconState = rememberUpdatedState(beacon)
    val controller = remember {
        ScrubController(
            initial = beacon.opacity.coerceIn(0.35f, 1f),
            min = 0.35f,
            max = 1f,
            step = 0f,
            onPreview = { previewState.value(beaconState.value.copy(opacity = it)) },
            onCommit = { commitState.value(beaconState.value.copy(opacity = it)) }
        )
    }
    LaunchedEffect(beacon.opacity) { controller.sync(beacon.opacity.coerceIn(0.35f, 1f)) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Beacon opacity",
                color = PearlWhite.copy(alpha = 0.86f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = "${(controller.value.floatValue.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                color = PearlWhite,
                style = NumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        PrecisionCapsuleScrubber(
            controller = controller,
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
    }
}

private fun formatStopReason(reason: String): String = when (reason) {
    "consent-capture-required" -> "Tap Arm again to allow screen capture consent"
    "consent-capture-revoked" -> "Screen capture consent stopped — tap Arm again to retry"
    "screen-recording-active" -> "Screen recording or screen sharing is active"
    else -> reason
}

private fun modeLabel(settings: EngineSettings): String = when {
    settings.multiplier <= 1.001f -> "OFF"
    settings.customMultiplier -> formatMultiplier(settings.multiplier)
    abs(settings.multiplier - 2f) <= 0.01f -> "2.0×"
    abs(settings.multiplier - 3f) <= 0.01f -> "3.0×"
    else -> formatMultiplier(settings.multiplier)
}
