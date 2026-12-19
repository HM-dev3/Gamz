package dev.obsidian.frameforge.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.data.GameProfile
import dev.obsidian.frameforge.data.LibraryApp
import dev.obsidian.frameforge.data.RefreshRateLock
import dev.obsidian.frameforge.overlay.FlowScaleOptions
import dev.obsidian.frameforge.overlay.snapFlowScale
import dev.obsidian.frameforge.overlay.snapMultiplier
import dev.obsidian.frameforge.ui.components.LabeledMultiplierBar
import dev.obsidian.frameforge.ui.components.LabeledPercentBar
import dev.obsidian.frameforge.ui.components.MicroHeader
import dev.obsidian.frameforge.ui.components.PrecisionDivider
import dev.obsidian.frameforge.ui.components.PrecisionSegmented
import dev.obsidian.frameforge.ui.components.PrecisionSwitch
import dev.obsidian.frameforge.ui.theme.CrispWhite
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.RaisedBlack
import kotlin.math.abs
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameProfileSheet(
    game: LibraryApp,
    initialProfile: GameProfile,
    globalSeed: GameProfile,
    hidden: Boolean,
    onSave: (GameProfile) -> Unit,
    onToggleHide: (Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var profile by remember(game.packageName) { mutableStateOf(initialProfile) }
    val custom = !profile.useGlobalDefaults
    val update: (GameProfile) -> Unit = { updated ->
        profile = updated
        onSave(updated)
    }
    val flowScale = snapFlowScale(profile.flowScale)
    val flowSelected = FlowScaleOptions.indexOf(flowScale)
    val customMult = profile.customMultiplier && profile.multiplier > 1.001f
    val multiplierSelected = when {
        customMult -> 3
        profile.multiplier <= 1.001f -> 0
        abs(profile.multiplier - 2f) <= 0.01f -> 1
        abs(profile.multiplier - 3f) <= 0.01f -> 2
        else -> 3
    }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = RaisedBlack,
        contentColor = CrispWhite,
        dragHandle = {
            Box(
                Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(CrispWhite.copy(alpha = 0.20f))
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 28.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MicroHeader("PER-GAME PROFILE")
                Text(
                    text = game.label.uppercase(),
                    color = CrispWhite,
                    fontWeight = FontWeight.Bold,
                    fontSize = 24.sp,
                    letterSpacing = (-0.4).sp
                )
                Text(
                    text = game.packageName,
                    color = CrispWhite.copy(alpha = 0.4f),
                    style = NumericStyle.copy(fontSize = 10.sp)
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "USE GLOBAL DEFAULTS",
                        color = CrispWhite.copy(alpha = 0.72f),
                        style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    )
                    Text(
                        text = "Custom profile overrides Z-FG, refresh lock, Focus Shield, crosshair and boost while this title is in the foreground",
                        color = CrispWhite.copy(alpha = 0.38f),
                        fontSize = 11.sp,
                        lineHeight = 15.sp
                    )
                }
                Spacer(Modifier.width(12.dp))
                PrecisionSwitch(
                    checked = profile.useGlobalDefaults,
                    onChange = { checked ->
                        if (checked) {
                            update(profile.copy(useGlobalDefaults = true))
                        } else {
                            update(
                                globalSeed.copy(
                                    useGlobalDefaults = false,
                                    hideFromHome = hidden
                                )
                            )
                        }
                    }
                )
            }
            PrecisionDivider()
            Column(
                modifier = Modifier.alpha(if (custom) 1f else 0.42f),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MicroHeader("Z FRAME GENERATOR")
                PrecisionSegmented(
                    options = listOf("OFF", "2×", "3×", "CUSTOM"),
                    selected = multiplierSelected,
                    onClick = { index ->
                        if (!custom) return@PrecisionSegmented
                        when (index) {
                            0 -> update(profile.copy(multiplier = 1.0f, customMultiplier = false))
                            1 -> update(profile.copy(multiplier = 2.0f, customMultiplier = false))
                            2 -> update(profile.copy(multiplier = 3.0f, customMultiplier = false))
                            else -> {
                                val base = if (
                                    profile.multiplier in 1.0f..3.0f &&
                                    abs(profile.multiplier - 2f) > 0.01f &&
                                    abs(profile.multiplier - 3f) > 0.01f
                                ) {
                                    profile.multiplier
                                } else {
                                    2.5f
                                }
                                update(
                                    profile.copy(
                                        multiplier = snapMultiplier(base),
                                        customMultiplier = true
                                    )
                                )
                            }
                        }
                    }
                )
                if (customMult) {
                    LabeledMultiplierBar(
                        value = profile.multiplier.coerceIn(1.0f, 3.0f),
                        onPreview = {},
                        onCommit = { value ->
                            if (custom) {
                                update(
                                    profile.copy(
                                        multiplier = snapMultiplier(value).coerceAtLeast(1.0f),
                                        customMultiplier = true
                                    )
                                )
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FLOW SCALE",
                        color = CrispWhite.copy(alpha = 0.6f),
                        style = NumericStyle.copy(fontSize = 11.sp)
                    )
                    Text(
                        text = "${(flowScale * 100f).roundToInt()}%",
                        color = CrispWhite,
                        style = NumericStyle.copy(fontSize = 12.sp)
                    )
                }
                PrecisionSegmented(
                    options = FlowScaleOptions.map { "${(it * 100f).roundToInt()}%" },
                    selected = flowSelected,
                    onClick = { index ->
                        if (custom) {
                            update(profile.copy(flowScale = FlowScaleOptions[index]))
                        }
                    }
                )
                LabeledPercentBar(
                    label = "SHARPNESS",
                    value = profile.sharpness,
                    onPreview = {},
                    onCommit = { value ->
                        if (custom) {
                            update(profile.copy(sharpness = value.coerceIn(0f, 1f)))
                        }
                    },
                    enabled = custom
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "HDR VIBRANCE",
                        color = CrispWhite.copy(alpha = 0.6f),
                        style = NumericStyle.copy(fontSize = 11.sp)
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "${(profile.hdrIntensity.coerceIn(0f, 1f) * 100f).roundToInt()}%",
                            color = CrispWhite,
                            style = NumericStyle.copy(fontSize = 11.sp)
                        )
                        Spacer(Modifier.width(10.dp))
                        PrecisionSwitch(
                            checked = profile.hdrEnabled,
                            onChange = { checked ->
                                if (custom) {
                                    update(profile.copy(hdrEnabled = checked))
                                }
                            }
                        )
                    }
                }
                LabeledPercentBar(
                    label = "HDR INTENSITY",
                    value = profile.hdrIntensity,
                    onPreview = {},
                    onCommit = { value ->
                        if (custom) {
                            update(profile.copy(hdrIntensity = value.coerceIn(0f, 1f)))
                        }
                    },
                    enabled = custom && profile.hdrEnabled
                )
            }
            PrecisionDivider()
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                MicroHeader("DISPLAY & SYSTEM")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "REFRESH RATE LOCK",
                        color = CrispWhite.copy(alpha = 0.6f),
                        style = NumericStyle.copy(fontSize = 11.sp)
                    )
                    Text(
                        text = if (profile.refreshRateLock.hz > 0) "${profile.refreshRateLock.hz} HZ" else "AUTO",
                        color = CrispWhite,
                        style = NumericStyle.copy(fontSize = 12.sp)
                    )
                }
                Box(modifier = Modifier.alpha(if (custom) 1f else 0.42f)) {
                    PrecisionSegmented(
                        options = RefreshRateLock.entries.map { it.label },
                        selected = profile.refreshRateLock.ordinal,
                        onClick = { index ->
                            if (custom) {
                                update(
                                    profile.copy(
                                        refreshRateLock = RefreshRateLock.entries.getOrElse(index) { RefreshRateLock.AUTO }
                                    )
                                )
                            }
                        }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "FOCUS SHIELD",
                        color = CrispWhite.copy(alpha = 0.6f),
                        style = NumericStyle.copy(fontSize = 11.sp)
                    )
                    Text(
                        text = if (profile.focus.anyEnabled) "ARMED" else "OFF",
                        color = CrispWhite.copy(alpha = 0.75f),
                        style = NumericStyle.copy(fontSize = 10.sp)
                    )
                }
                Box(modifier = Modifier.alpha(if (custom) 1f else 0.42f)) {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        ProfileToggleRow(
                            label = "Silence Notifications & Calls",
                            checked = profile.focus.silenceNotifications,
                            onChange = { checked ->
                                if (custom) {
                                    update(profile.copy(focus = profile.focus.copy(silenceNotifications = checked)))
                                }
                            }
                        )
                        ProfileToggleRow(
                            label = "Auto-Brightness Lock",
                            checked = profile.focus.autoBrightnessLock,
                            onChange = { checked ->
                                if (custom) {
                                    update(profile.copy(focus = profile.focus.copy(autoBrightnessLock = checked)))
                                }
                            }
                        )
                        ProfileToggleRow(
                            label = "Edge Mistouch Guard",
                            checked = profile.focus.mistouchGuard,
                            onChange = { checked ->
                                if (custom) {
                                    update(profile.copy(focus = profile.focus.copy(mistouchGuard = checked)))
                                }
                            }
                        )
                    }
                }
                Box(modifier = Modifier.alpha(if (custom) 1f else 0.42f)) {
                    ProfileToggleRow(
                        label = "Tactical Crosshair",
                        checked = profile.crosshairEnabled,
                        onChange = { checked ->
                            if (custom) {
                                update(profile.copy(crosshairEnabled = checked))
                            }
                        }
                    )
                }
                Box(modifier = Modifier.alpha(if (custom) 1f else 0.42f)) {
                    ProfileToggleRow(
                        label = "Auto-Boost on Launch",
                        checked = profile.autoBoostOnLaunch,
                        onChange = { checked ->
                            if (custom) {
                                update(profile.copy(autoBoostOnLaunch = checked))
                            }
                        }
                    )
                }
                ProfileToggleRow(
                    label = "Hide from Home & Drawer",
                    checked = hidden,
                    onChange = { checked -> onToggleHide(checked) }
                )
            }
        }
    }
}

@Composable
private fun ProfileToggleRow(
    label: String,
    checked: Boolean,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = CrispWhite.copy(alpha = 0.85f),
            fontSize = 13.sp
        )
        PrecisionSwitch(checked = checked, onChange = onChange)
    }
}
