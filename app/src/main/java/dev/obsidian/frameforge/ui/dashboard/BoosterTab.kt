package dev.obsidian.frameforge.ui.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.booster.BoostResult
import dev.obsidian.frameforge.booster.BoosterApp
import dev.obsidian.frameforge.booster.BoosterState
import dev.obsidian.frameforge.shizuku.SystemMetrics
import dev.obsidian.frameforge.ui.components.CachedAppIcon
import dev.obsidian.frameforge.ui.components.GlassSwitch
import dev.obsidian.frameforge.ui.components.LoopClock
import dev.obsidian.frameforge.ui.components.MicroHeader
import dev.obsidian.frameforge.ui.components.PrecisionDivider
import dev.obsidian.frameforge.ui.components.pressable
import dev.obsidian.frameforge.ui.components.primaryPill
import dev.obsidian.frameforge.ui.components.secondarySurface
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.components.rememberLoopClock
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentInk
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.GlassTrack
import dev.obsidian.frameforge.ui.theme.GlassWell
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import dev.obsidian.frameforge.ui.theme.StatusLive
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive

private val BoostStages = listOf(
    "Stopping apps",
    "Reclaiming RAM",
    "Trimming cache"
)

@Composable
fun BoosterTab(
    booster: BoosterState,
    metrics: SystemMetrics,
    connected: Boolean,
    onBoost: () -> Unit,
    onAutoBoost: (Boolean) -> Unit,
    onSetEnabled: (String, Boolean) -> Unit,
    onSelectAll: () -> Unit,
    onDeselectAll: () -> Unit,
    onRefresh: () -> Unit
) {
    var query by remember { mutableStateOf("") }
    val visibleApps = booster.apps.filter { app ->
        app.packageName != booster.targetGame &&
            (query.isBlank() ||
                app.label.contains(query, ignoreCase = true) ||
                app.packageName.contains(query, ignoreCase = true))
    }
    val runningCount = booster.apps.count { it.packageName in booster.runningPackages }
    val enabledCount = booster.apps.count {
        it.packageName !in booster.disabledPackages && it.packageName != booster.targetGame
    }
    val haptic = LocalHapticFeedback.current
    val clock = rememberLoopClock(periodMillis = 1400L, running = booster.boosting)
    val ramAnim = remember { Animatable((metrics.ramPct / 100f).coerceIn(0f, 1f)) }
    var stageIndex by remember { mutableIntStateOf(0) }
    val result = booster.lastResult
    LaunchedEffect(booster.boosting) {
        if (booster.boosting) {
            stageIndex = 0
            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
            while (isActive) {
                delay(430)
                stageIndex = (stageIndex + 1).coerceAtMost(BoostStages.lastIndex)
            }
        }
    }
    LaunchedEffect(result, metrics.ramPct, metrics.ramTotalMb) {
        val target = if (result != null && result.success && result.ramBeforeMb != result.ramAfterMb && metrics.ramTotalMb > 0) {
            (1f - result.ramAfterMb.toFloat() / metrics.ramTotalMb.toFloat()).coerceIn(0f, 1f)
        } else {
            (metrics.ramPct / 100f).coerceIn(0f, 1f)
        }
        ramAnim.animateTo(
            targetValue = target,
            animationSpec = spring(dampingRatio = 0.88f, stiffness = 130f)
        )
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                MicroHeader("BOOSTER")
                Text(
                    text = "Memory & background apps",
                    color = PearlWhite,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 23.sp,
                    letterSpacing = (-0.3).sp
                )
            }
            Spacer(Modifier.height(14.dp))
            KineticReactor(
                ramAnim = ramAnim,
                clock = clock,
                boosting = booster.boosting,
                ramTotalMb = metrics.ramTotalMb,
                runningCount = runningCount,
                stageIndex = stageIndex
            )
            Spacer(Modifier.height(14.dp))
            BoostButton(
                boosting = booster.boosting,
                connected = connected,
                enabledCount = enabledCount,
                clock = clock,
                onBoost = onBoost
            )
            AnimatedVisibility(
                visible = result != null && result.success && !booster.boosting,
                enter = fadeIn(tween(220)) + slideInVertically(tween(260, easing = FastOutSlowInEasing)) { it / 6 },
                exit = fadeOut(tween(140))
            ) {
                if (result != null) {
                    BoostResultStrip(result = result)
                }
            }
            Spacer(Modifier.height(20.dp))
            PrecisionDivider()
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Auto-boost on launch",
                        color = PearlWhite.copy(alpha = 0.9f),
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Runs before a game starts, skipping that game",
                        color = PearlSecondary,
                        fontSize = 11.sp
                    )
                }
                Spacer(Modifier.width(12.dp))
                GlassSwitch(checked = booster.autoBoost, onChange = onAutoBoost)
            }
            Spacer(Modifier.height(18.dp))
            PrecisionDivider()
            Spacer(Modifier.height(16.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                MicroHeader("TARGET APPS")
                Text(
                    text = "$enabledCount of ${booster.apps.size} selected",
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium)
                )
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                SearchPill(
                    value = query,
                    onValueChange = { query = it },
                    modifier = Modifier.weight(1f)
                )
                TextAction("All", onSelectAll)
                TextAction("None", onDeselectAll)
            }
            Spacer(Modifier.height(8.dp))
        }
        if (visibleApps.isEmpty() && !booster.loading) {
            item {
                Text(
                    text = "No apps match your search",
                    color = PearlSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 16.dp)
                )
            }
        }
        items(visibleApps, key = { it.packageName }) { app ->
            BoosterRow(
                app = app,
                enabled = app.packageName !in booster.disabledPackages,
                running = app.packageName in booster.runningPackages,
                onToggle = { onSetEnabled(app.packageName, it) }
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun KineticReactor(
    ramAnim: Animatable<Float, AnimationVector1D>,
    clock: LoopClock,
    boosting: Boolean,
    ramTotalMb: Int,
    runningCount: Int,
    stageIndex: Int
) {
    Box(
        modifier = Modifier.fillMaxWidth().height(216.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.size(216.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val outer = size.minDimension / 2f - 3.dp.toPx()
            drawCircle(
                color = Color(0xFF1E1E24),
                radius = outer,
                center = center,
                style = Stroke(width = 1.dp.toPx())
            )
            for (index in 0 until 60) {
                val angle = Math.toRadians((index * 6f - 90f).toDouble())
                val major = index % 5 == 0
                val tickInner = outer - (if (major) 8.dp.toPx() else 4.dp.toPx())
                val tickOuter = outer - 1.5.dp.toPx()
                val c = cos(angle).toFloat()
                val s = sin(angle).toFloat()
                drawLine(
                    color = if (major) Color(0xFF3A3A42) else Color(0xFF24242A),
                    start = Offset(center.x + c * tickInner, center.y + s * tickInner),
                    end = Offset(center.x + c * tickOuter, center.y + s * tickOuter),
                    strokeWidth = 1.dp.toPx()
                )
            }
            val arcInset = 26.dp.toPx()
            val arcSize = Size(size.width - arcInset * 2f, size.height - arcInset * 2f)
            val arcTopLeft = Offset(arcInset, arcInset)
            val arcRadius = arcSize.width / 2f
            drawArc(
                color = GlassTrack,
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                topLeft = arcTopLeft,
                size = arcSize,
                style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
            )
            val ramFraction = ramAnim.value.coerceIn(0f, 1f)
            if (ramFraction > 0.004f) {
                drawArc(
                    color = PearlWhite,
                    startAngle = 140f,
                    sweepAngle = 260f * ramFraction,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round)
                )
                val endAngle = Math.toRadians((140f + 260f * ramFraction).toDouble())
                val tip = Offset(
                    center.x + arcRadius * cos(endAngle).toFloat(),
                    center.y + arcRadius * sin(endAngle).toFloat()
                )
                drawCircle(color = Accent, radius = 4.dp.toPx(), center = tip)
            }
            if (boosting) {
                drawArc(
                    color = Accent,
                    startAngle = 140f + clock.value * 360f,
                    sweepAngle = 44f,
                    useCenter = false,
                    topLeft = arcTopLeft,
                    size = arcSize,
                    style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                )
            }
        }
        ReactorReadout(
            ramAnim = ramAnim,
            boosting = boosting,
            ramTotalMb = ramTotalMb,
            runningCount = runningCount,
            stageIndex = stageIndex
        )
    }
}

@Composable
private fun ReactorReadout(
    ramAnim: Animatable<Float, AnimationVector1D>,
    boosting: Boolean,
    ramTotalMb: Int,
    runningCount: Int,
    stageIndex: Int
) {
    AnimatedContent(
        targetState = boosting,
        transitionSpec = {
            fadeIn(tween(200)) togetherWith fadeOut(tween(140))
        },
        label = "reactor_center",
        modifier = Modifier.width(150.dp)
    ) { isBoosting ->
        if (isBoosting) {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = "Boosting",
                    color = PearlWhite,
                    style = NumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                )
                BoostStages.forEachIndexed { index, label ->
                    val color = when {
                        index < stageIndex -> Color(0xFF5E5E66)
                        index == stageIndex -> Accent
                        else -> Color(0xFF4A4A52)
                    }
                    Text(
                        text = label,
                        color = color,
                        style = NumericStyle.copy(
                            fontSize = 10.sp,
                            fontWeight = if (index == stageIndex) FontWeight.SemiBold else FontWeight.Normal
                        ),
                        maxLines = 1
                    )
                }
            }
        } else {
            val usedFraction = ramAnim.value.coerceIn(0f, 1f)
            val totalGb = ramTotalMb / 1024f
            val freeGb = (totalGb * (1f - usedFraction)).coerceAtLeast(0f)
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text(
                        text = if (ramTotalMb > 0) String.format(Locale.US, "%.1f", freeGb) else "--",
                        color = PearlWhite,
                        style = NumericStyle.copy(fontSize = 42.sp, fontWeight = FontWeight.Bold),
                        maxLines = 1
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "GB free",
                        color = PearlSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(bottom = 7.dp)
                    )
                }
                Text(
                    text = if (ramTotalMb > 0) {
                        "${(usedFraction * 100f).roundToInt()}% used · $runningCount apps active"
                    } else {
                        "Memory offline"
                    },
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun BoostButton(
    boosting: Boolean,
    connected: Boolean,
    enabledCount: Int,
    clock: LoopClock,
    onBoost: () -> Unit
) {
    val tick = rememberHapticTick()
    val ready = connected && enabledCount > 0
    val enabled = !boosting && ready
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
            .clip(RoundedCornerShape(12.dp))
            .then(
                when {
                    boosting -> Modifier.secondarySurface(12.dp)
                    enabled -> Modifier.primaryPill()
                    else -> Modifier.background(GlassWell, RoundedCornerShape(12.dp))
                }
            )
            .pressable(enabled = enabled) {
                tick()
                onBoost()
            },
        contentAlignment = Alignment.Center
    ) {
        when {
            boosting -> {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Canvas(Modifier.size(13.dp)) {
                        drawArc(
                            color = Accent,
                            startAngle = clock.value * 360f,
                            sweepAngle = 230f,
                            useCenter = false,
                            style = Stroke(width = 1.8.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Boosting",
                        color = PearlWhite,
                        style = NumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    )
                }
            }
            ready -> {
                Text(
                    text = "Boost Now",
                    color = AccentInk,
                    style = NumericStyle.copy(fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                )
            }
            else -> {
                Text(
                    text = if (!connected) "Engine offline" else "No apps selected",
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.Medium)
                )
            }
        }
    }
}

@Composable
private fun BoostResultStrip(result: BoostResult) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        PrecisionDivider()
        Row(verticalAlignment = Alignment.CenterVertically) {
            Canvas(Modifier.size(5.dp)) {
                drawCircle(color = Accent, radius = size.minDimension / 2f)
            }
            Spacer(Modifier.width(7.dp))
            Text(
                text = "Last boost",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium)
            )
        }
        Text(
            text = boostSummaryLine(result),
            color = PearlWhite,
            style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
            lineHeight = 16.sp
        )
        PrecisionDivider()
    }
}

@Composable
private fun SearchPill(
    value: String,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .height(36.dp)
            .clip(RoundedCornerShape(9.dp))
            .background(GlassWell)
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        BasicTextField(
            value = value,
            onValueChange = onValueChange,
            singleLine = true,
            textStyle = NumericStyle.copy(fontSize = 11.sp, color = PearlWhite),
            cursorBrush = SolidColor(Accent),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (value.isEmpty()) {
                        Text(
                            text = "Search apps",
                            color = PearlSecondary.copy(alpha = 0.8f),
                            fontSize = 12.sp
                        )
                    }
                    inner()
                }
            }
        )
    }
}

@Composable
private fun TextAction(label: String, onClick: () -> Unit) {
    val tick = rememberHapticTick()
    Text(
        text = label,
        color = AccentLight,
        style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold),
        modifier = Modifier
            .clip(RoundedCornerShape(8.dp))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null
            ) {
                tick()
                onClick()
            }
            .padding(horizontal = 8.dp, vertical = 8.dp)
    )
}

@Composable
private fun BoosterRow(
    app: BoosterApp,
    enabled: Boolean,
    running: Boolean,
    onToggle: (Boolean) -> Unit
) {
    val tick = rememberHapticTick()
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null
                ) {
                    tick()
                    onToggle(!enabled)
                }
                .padding(vertical = 9.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CachedAppIcon(packageName = app.packageName, versionCode = app.versionCode, label = app.label, size = 36.dp)
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = app.label,
                        color = PearlWhite.copy(alpha = if (enabled) 0.95f else 0.55f),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (running) {
                        Spacer(Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(4.dp)
                                .clip(CircleShape)
                                .background(Accent)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "Active",
                            color = PearlSecondary,
                            style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.Medium)
                        )
                    }
                }
                Text(
                    text = app.packageName,
                    color = PearlSecondary.copy(alpha = 0.72f),
                    style = NumericStyle.copy(fontSize = 9.sp),
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(10.dp))
            GlassSwitch(
                checked = enabled,
                onChange = { next ->
                    tick()
                    onToggle(next)
                }
            )
        }
        PrecisionDivider(color = Color(0xFF18181D))
    }
}

private fun boostSummaryLine(result: BoostResult): String {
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
