package dev.obsidian.frameforge.ui.dashboard

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.overlay.CrosshairColors
import dev.obsidian.frameforge.overlay.CrosshairSettings
import dev.obsidian.frameforge.overlay.CrosshairShape
import dev.obsidian.frameforge.overlay.EngineLiveSnapshot
import dev.obsidian.frameforge.overlay.HudAccentColors
import dev.obsidian.frameforge.overlay.HudLayout
import dev.obsidian.frameforge.overlay.HudModel
import dev.obsidian.frameforge.overlay.HudScale
import dev.obsidian.frameforge.overlay.MetricsSettings
import dev.obsidian.frameforge.overlay.ScrubController
import dev.obsidian.frameforge.overlay.SessionRecord
import dev.obsidian.frameforge.overlay.crosshairAccentLabel
import dev.obsidian.frameforge.shizuku.SystemMetrics
import dev.obsidian.frameforge.ui.components.CircleSwatch
import dev.obsidian.frameforge.ui.components.LabeledRangeBar
import dev.obsidian.frameforge.ui.components.MicroHeader
import dev.obsidian.frameforge.ui.components.PrecisionCapsuleScrubber
import dev.obsidian.frameforge.ui.components.PrecisionDivider
import dev.obsidian.frameforge.ui.components.PrecisionSegmented
import dev.obsidian.frameforge.ui.components.PrecisionSwitch
import dev.obsidian.frameforge.ui.components.ScrubPercentText
import dev.obsidian.frameforge.ui.components.ToggleRow
import dev.obsidian.frameforge.ui.components.pressable
import dev.obsidian.frameforge.ui.components.secondarySurface
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.components.rememberLoopClock
import dev.obsidian.frameforge.ui.components.rememberResumed
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.GlassWell
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import dev.obsidian.frameforge.ui.theme.PureBlack
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlinx.coroutines.isActive

private data class MetricToggleSpec(
    val label: String,
    val active: Boolean,
    val update: (MetricsSettings) -> MetricsSettings
)

@Composable
fun MetricsTab(
    metrics: MetricsSettings,
    live: EngineLiveSnapshot,
    system: SystemMetrics,
    crosshair: CrosshairSettings,
    latestSession: SessionRecord?,
    onChange: (MetricsSettings) -> Unit,
    onCrosshairChange: (CrosshairSettings, Boolean) -> Unit,
    onOpenHistory: () -> Unit
) {
    var previewAlpha by remember { mutableFloatStateOf(metrics.backgroundAlpha) }
    LaunchedEffect(metrics.backgroundAlpha) { previewAlpha = metrics.backgroundAlpha }
    val previewSettings = metrics.copy(backgroundAlpha = previewAlpha)
    val snapshot = metricsPreviewSnapshot(live, system)
    val tick = rememberHapticTick()
    val toggles = listOf(
        MetricToggleSpec("FPS", metrics.showFps) { it.copy(showFps = !metrics.showFps) },
        MetricToggleSpec("AVG", metrics.showAvg) { it.copy(showAvg = !metrics.showAvg) },
        MetricToggleSpec("1% LOW", metrics.showLow1) { it.copy(showLow1 = !metrics.showLow1) },
        MetricToggleSpec("CPU", metrics.showCpu) { it.copy(showCpu = !metrics.showCpu) },
        MetricToggleSpec("RAM", metrics.showRam) { it.copy(showRam = !metrics.showRam) },
        MetricToggleSpec("GPU", metrics.showGpu) { it.copy(showGpu = !metrics.showGpu) },
        MetricToggleSpec("TEMP", metrics.showTemp) { it.copy(showTemp = !metrics.showTemp) },
        MetricToggleSpec("POWER", metrics.showPower) { it.copy(showPower = !metrics.showPower) },
        MetricToggleSpec("GRAPH", metrics.showGraph) { it.copy(showGraph = !metrics.showGraph) }
    )
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 20.dp)
            .padding(top = 6.dp, bottom = 32.dp)
    ) {
        MicroHeader("METRICS")
        Spacer(Modifier.height(4.dp))
        Text(
            text = "HUD & Overlay",
            color = PearlWhite,
            fontWeight = FontWeight.SemiBold,
            fontSize = 23.sp,
            letterSpacing = (-0.3).sp
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MicroHeader("LIVE PREVIEW")
            Text(
                text = "${HudModel.accentLabel(metrics.accentArgb)} · ${metrics.layout.name} · ${metrics.scale.name}",
                color = Accent,
                style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(Modifier.height(8.dp))
        LiveViewportPreview(
            settings = previewSettings,
            snapshot = snapshot,
            liveSparkline = live.frameIntervalsMs.size >= 4
        )
        SectionGap()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MicroHeader("METRIC TOGGLES")
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = if (metrics.hudVisible) "HUD on" else "HUD off",
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium)
                )
                Spacer(Modifier.width(8.dp))
                PrecisionSwitch(
                    checked = metrics.hudVisible,
                    onChange = { onChange(metrics.copy(hudVisible = it)) }
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        toggles.chunked(3).forEach { rowItems ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                rowItems.forEach { spec ->
                    MetricToggle(
                        label = spec.label,
                        active = spec.active,
                        modifier = Modifier.weight(1f),
                        onClick = {
                            tick()
                            onChange(spec.update(metrics))
                        }
                    )
                }
            }
        }
        SectionGap()
        MicroHeader("STYLE")
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Accent color",
                color = PearlWhite.copy(alpha = 0.86f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = HudModel.accentLabel(metrics.accentArgb),
                color = Accent,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            HudAccentColors.forEach { accent ->
                CircleSwatch(
                    color = Color(accent.argb),
                    selected = metrics.accentArgb == accent.argb,
                    onClick = {
                        tick()
                        onChange(metrics.copy(accentArgb = accent.argb))
                    }
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        TransparencyBar(
            value = previewAlpha,
            onPreview = { previewAlpha = it },
            onCommit = {
                previewAlpha = it
                onChange(metrics.copy(backgroundAlpha = it))
            }
        )
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MicroHeader("LAYOUT")
                PrecisionSegmented(
                    options = listOf("PILL", "STACKED"),
                    selected = if (metrics.layout == HudLayout.PILL) 0 else 1,
                    onClick = { index ->
                        onChange(metrics.copy(layout = if (index == 0) HudLayout.PILL else HudLayout.STACKED))
                    }
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                MicroHeader("SCALE")
                PrecisionSegmented(
                    options = listOf("S", "M", "L"),
                    selected = metrics.scale.ordinal,
                    onClick = { index ->
                        onChange(metrics.copy(scale = HudScale.entries.getOrElse(index) { HudScale.M }))
                    }
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        ToggleRow(
            label = "Lock position",
            checked = metrics.locked,
            onChange = { onChange(metrics.copy(locked = it)) }
        )
        SectionGap()
        CrosshairSection(
            crosshair = crosshair,
            onCrosshairChange = onCrosshairChange
        )
        SectionGap()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MicroHeader("RECENT POST-MATCH REPORTS")
            Text(
                text = "HISTORY ›",
                color = AccentLight,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                modifier = Modifier.pressable(onClick = onOpenHistory).padding(4.dp)
            )
        }
        Spacer(Modifier.height(8.dp))
        if (latestSession != null) {
            LatestSessionCard(record = latestSession, onOpen = onOpenHistory)
        } else {
            Text(
                text = "No sessions yet · play 30 s or more with the engine armed",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                lineHeight = 15.sp,
                modifier = Modifier.padding(vertical = 10.dp)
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
private fun MetricToggle(
    label: String,
    active: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Box(
        modifier = modifier
            .height(40.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(if (active) Color(0xFF141417) else Color(0xFF0D0E11))
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(4.dp)
                    .clip(CircleShape)
                    .background(if (active) Accent else Color(0xFF4A4A52))
            )
            Spacer(Modifier.width(7.dp))
            Text(
                text = label,
                color = if (active) PearlWhite else Color(0xFF9A9AA3),
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                maxLines = 1
            )
        }
    }
}

@Composable
private fun LiveViewportPreview(
    settings: MetricsSettings,
    snapshot: EngineLiveSnapshot,
    liveSparkline: Boolean
) {
    val resumed = rememberResumed()
    val clock = rememberLoopClock(periodMillis = 5200L, running = resumed)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(168.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF070708)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val step = 26.dp.toPx()
            var x = step
            while (x < size.width) {
                drawLine(PearlWhite.copy(alpha = 0.035f), Offset(x, 0f), Offset(x, size.height), 1f)
                x += step
            }
            var y = step
            while (y < size.height) {
                drawLine(PearlWhite.copy(alpha = 0.035f), Offset(0f, y), Offset(size.width, y), 1f)
                y += step
            }
            drawLine(
                brush = Brush.horizontalGradient(
                    listOf(Color.Transparent, Accent.copy(alpha = 0.18f), Color.Transparent)
                ),
                start = Offset(0f, size.height / 2f),
                end = Offset(size.width, size.height / 2f),
                strokeWidth = 1f
            )
        }
        val scrollState = rememberScrollState()
        Box(modifier = Modifier.horizontalScroll(scrollState)) {
            HudPreview(
                settings = settings,
                snapshot = snapshot,
                syntheticPhase = { clock.value },
                liveSparkline = liveSparkline
            )
        }
    }
}

@Composable
private fun CrosshairSection(
    crosshair: CrosshairSettings,
    onCrosshairChange: (CrosshairSettings, Boolean) -> Unit
) {
    val tick = rememberHapticTick()
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        MicroHeader("TACTICAL CROSSHAIR")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = if (crosshair.enabled) "On" else "Off",
                color = if (crosshair.enabled) Accent else PearlSecondary,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
            Spacer(Modifier.width(8.dp))
            PrecisionSwitch(
                checked = crosshair.enabled,
                onChange = { onCrosshairChange(crosshair.copy(enabled = it), true) }
            )
        }
    }
    Spacer(Modifier.height(10.dp))
    CrosshairPreview(settings = crosshair)
    Spacer(Modifier.height(12.dp))
    PrecisionSegmented(
        options = CrosshairShape.entries.map { it.label },
        selected = crosshair.shape.ordinal,
        onClick = { index ->
            onCrosshairChange(
                crosshair.copy(shape = CrosshairShape.entries.getOrElse(index) { CrosshairShape.CROSS }),
                true
            )
        }
    )
    Spacer(Modifier.height(12.dp))
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        CrosshairColors.forEach { accent ->
            CircleSwatch(
                color = Color(accent.argb),
                selected = crosshair.colorArgb == accent.argb,
                onClick = {
                    tick()
                    onCrosshairChange(crosshair.copy(colorArgb = accent.argb), true)
                }
            )
        }
        Spacer(Modifier.weight(1f))
        Text(
            text = crosshairAccentLabel(crosshair.colorArgb),
            color = PearlSecondary,
            style = NumericStyle.copy(fontSize = 9.sp, fontWeight = FontWeight.SemiBold)
        )
    }
    Spacer(Modifier.height(12.dp))
    LabeledRangeBar(
        label = "Size",
        value = crosshair.sizeDp,
        min = 4f,
        max = 32f,
        format = { "${it.roundToInt()} dp" },
        onPreview = { onCrosshairChange(crosshair.copy(sizeDp = it), false) },
        onCommit = { onCrosshairChange(crosshair.copy(sizeDp = it), true) }
    )
    Spacer(Modifier.height(10.dp))
    LabeledRangeBar(
        label = "Center gap",
        value = crosshair.gapDp,
        min = 0f,
        max = 14f,
        format = { "${it.roundToInt()} dp" },
        onPreview = { onCrosshairChange(crosshair.copy(gapDp = it), false) },
        onCommit = { onCrosshairChange(crosshair.copy(gapDp = it), true) }
    )
    Spacer(Modifier.height(10.dp))
    LabeledRangeBar(
        label = "Thickness",
        value = crosshair.thicknessDp,
        min = 1f,
        max = 4f,
        format = { String.format(java.util.Locale.US, "%.1f dp", it) },
        onPreview = { onCrosshairChange(crosshair.copy(thicknessDp = it), false) },
        onCommit = { onCrosshairChange(crosshair.copy(thicknessDp = it), true) }
    )
    Spacer(Modifier.height(10.dp))
    LabeledRangeBar(
        label = "Opacity",
        value = crosshair.opacity,
        min = 0.25f,
        max = 1f,
        format = { "${(it * 100f).roundToInt()}%" },
        onPreview = { onCrosshairChange(crosshair.copy(opacity = it), false) },
        onCommit = { onCrosshairChange(crosshair.copy(opacity = it), true) }
    )
    Spacer(Modifier.height(10.dp))
    ToggleRow(
        label = "1 px black outline",
        checked = crosshair.outline,
        onChange = { onCrosshairChange(crosshair.copy(outline = it), true) }
    )
    Spacer(Modifier.height(10.dp))
    LabeledRangeBar(
        label = "Offset X",
        value = crosshair.offsetX.toFloat(),
        min = -30f,
        max = 30f,
        format = { "${it.roundToInt()} px" },
        onPreview = { onCrosshairChange(crosshair.copy(offsetX = it.roundToInt().coerceIn(-30, 30)), false) },
        onCommit = { onCrosshairChange(crosshair.copy(offsetX = it.roundToInt().coerceIn(-30, 30)), true) }
    )
    Spacer(Modifier.height(10.dp))
    LabeledRangeBar(
        label = "Offset Y",
        value = crosshair.offsetY.toFloat(),
        min = -30f,
        max = 30f,
        format = { "${it.roundToInt()} px" },
        onPreview = { onCrosshairChange(crosshair.copy(offsetY = it.roundToInt().coerceIn(-30, 30)), false) },
        onCommit = { onCrosshairChange(crosshair.copy(offsetY = it.roundToInt().coerceIn(-30, 30)), true) }
    )
    Spacer(Modifier.height(12.dp))
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .secondarySurface(12.dp)
            .pressable {
                tick()
                onCrosshairChange(crosshair.copy(offsetX = 0, offsetY = 0), true)
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = "Reset center",
            color = PearlWhite,
            style = NumericStyle.copy(fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

@Composable
private fun CrosshairPreview(settings: CrosshairSettings) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF070708)),
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val cx = size.width / 2f + settings.offsetX.dp.toPx()
            val cy = size.height / 2f + settings.offsetY.dp.toPx()
            val stroke = settings.thicknessDp.dp.toPx()
            val outlineWidth = 1.5.dp.toPx()
            val base = Color(settings.colorArgb).copy(alpha = settings.opacity.coerceIn(0.25f, 1f))
            val outline = PureBlack.copy(alpha = settings.opacity.coerceIn(0.25f, 1f))
            val half = settings.sizeDp.dp.toPx() / 2f
            val gap = settings.gapDp.dp.toPx()
            fun segment(x1: Float, y1: Float, x2: Float, y2: Float) {
                if (settings.outline) {
                    drawLine(outline, Offset(x1, y1), Offset(x2, y2), stroke + outlineWidth * 2f, StrokeCap.Round)
                }
                drawLine(base, Offset(x1, y1), Offset(x2, y2), stroke, StrokeCap.Round)
            }
            when (settings.shape) {
                CrosshairShape.DOT -> {
                    val radius = maxOf(stroke * 0.75f, half * 0.3f, 2.dp.toPx())
                    if (settings.outline) {
                        drawCircle(outline, radius + outlineWidth, Offset(cx, cy))
                    }
                    drawCircle(base, radius, Offset(cx, cy))
                }
                CrosshairShape.CROSS -> {
                    segment(cx - half, cy, cx + half, cy)
                    segment(cx, cy - half, cx, cy + half)
                }
                CrosshairShape.OPEN -> {
                    val inner = gap / 2f
                    val outer = maxOf(half, inner + stroke + 1f)
                    segment(cx - outer, cy, cx - inner, cy)
                    segment(cx + inner, cy, cx + outer, cy)
                    segment(cx, cy - outer, cx, cy - inner)
                    segment(cx, cy + inner, cx, cy + outer)
                }
                CrosshairShape.CHEVRON -> {
                    val apexY = cy - half * 0.6f
                    val armY = cy + half * 0.1f
                    val armHalf = half * 0.9f
                    val stemTop = cy + maxOf(gap / 2f, half * 0.18f)
                    segment(cx - armHalf, armY, cx, apexY)
                    segment(cx + armHalf, armY, cx, apexY)
                    segment(cx, stemTop, cx, cy + half)
                }
            }
        }
    }
}

@Composable
private fun TransparencyBar(
    value: Float,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val previewState = rememberUpdatedState(onPreview)
    val commitState = rememberUpdatedState(onCommit)
    val controller = remember {
        ScrubController(
            initial = value,
            min = 0f,
            max = 1f,
            step = 0f,
            onPreview = { previewState.value(it) },
            onCommit = { commitState.value(it) }
        )
    }
    LaunchedEffect(value) { controller.sync(value) }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Background transparency",
                color = PearlWhite.copy(alpha = 0.86f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            ScrubPercentText(controller.value)
        }
        PrecisionCapsuleScrubber(
            controller = controller,
            modifier = Modifier.fillMaxWidth().height(28.dp)
        )
    }
}

@Composable
private fun HudPreview(
    settings: MetricsSettings,
    snapshot: EngineLiveSnapshot,
    syntheticPhase: () -> Float,
    liveSparkline: Boolean
) {
    val rows = HudModel.rows(HudModel.segments(snapshot, settings), settings.layout)
    val accent = Color(settings.accentArgb or 0xFF000000.toInt())
    val scale = settings.scale.factor
    val shape = if (settings.layout == HudLayout.PILL && !settings.showGraph) {
        RoundedCornerShape(50)
    } else {
        RoundedCornerShape(14.dp)
    }
    val backgroundAlpha = settings.backgroundAlpha.coerceIn(0f, 1f)
    val fontSize = (11f * scale).sp
    val labelColor = PearlWhite.copy(alpha = 0.72f)
    Column(
        modifier = Modifier
            .clip(shape)
            .background(Color(0xFF050506).copy(alpha = backgroundAlpha))
            .padding(
                horizontal = (10f * scale).dp,
                vertical = (5f * scale).dp
            ),
        verticalArrangement = Arrangement.spacedBy((2f * scale).dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        if (rows.isEmpty() && !settings.showGraph) {
            Text(
                text = "No metrics selected",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 9.sp)
            )
        }
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy((9f * scale).dp)) {
                row.forEach { segment ->
                    Row(horizontalArrangement = Arrangement.spacedBy((4f * scale).dp)) {
                        Text(
                            text = segment.label,
                            color = labelColor,
                            style = previewTextStyle(fontSize, FontWeight.Normal, labelColor),
                            maxLines = 1,
                            softWrap = false
                        )
                        Text(
                            text = segment.value,
                            color = accent,
                            style = previewTextStyle(fontSize, FontWeight.Bold, accent),
                            maxLines = 1,
                            softWrap = false
                        )
                    }
                }
            }
        }
        if (settings.showGraph) {
            SparklinePreview(
                samples = snapshot.frameIntervalsMs,
                accent = accent,
                syntheticPhase = syntheticPhase,
                live = liveSparkline,
                modifier = Modifier
                    .width((132f * scale).dp)
                    .height((22f * scale).dp)
            )
        }
    }
}

@Composable
private fun SparklinePreview(
    samples: List<Float>,
    accent: Color,
    syntheticPhase: () -> Float,
    live: Boolean,
    modifier: Modifier = Modifier
) {
    Canvas(modifier = modifier) {
        val w = size.width
        val h = size.height
        if (w <= 1f || h <= 1f) {
            return@Canvas
        }
        listOf(8.3f, 16.7f).forEach { ms ->
            val y = h * (1f - ms / HudModel.GRAPH_MAX_MS)
            drawLine(accent.copy(alpha = 0.28f), Offset(0f, y), Offset(w, y), 1f)
        }
        val stroke = Stroke(width = maxOf(1.5f, 1.2f * density), cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (!live) {
            val phase = syntheticPhase()
            val buckets = 72
            val xs = FloatArray(buckets)
            val ys = FloatArray(buckets)
            for (index in 0 until buckets) {
                val t = index.toFloat() / (buckets - 1).toFloat()
                val angle = t * 2f * Math.PI.toFloat()
                val ms = (
                    9.4f +
                       1.5f * sin(angle * 2.0f + phase * 6.283185f) +
                       0.8f * sin(angle * 5.0f - phase * 4.1f + 1.2f) +
                       0.4f * cos(angle * 9.0f + phase * 2.3f)
                    ).coerceIn(2f, HudModel.GRAPH_MAX_MS)
                xs[index] = w * t
                ys[index] = h * (1f - ms / HudModel.GRAPH_MAX_MS)
            }
            val path = Path()
            path.moveTo(xs[0], ys[0])
            for (index in 1 until buckets - 1) {
                val midX = (xs[index] + xs[index + 1]) * 0.5f
                val midY = (ys[index] + ys[index + 1]) * 0.5f
                path.quadraticBezierTo(xs[index], ys[index], midX, midY)
            }
            path.lineTo(xs[buckets - 1], ys[buckets - 1])
            drawPath(path, accent, style = stroke)
            return@Canvas
        }
        val points = HudModel.graphSeries(samples)
        if (points.isEmpty()) {
            return@Canvas
        }
        val count = points.size
        val xs = FloatArray(count)
        val ys = FloatArray(count)
        for (index in 0 until count) {
            val point = points[index]
            xs[index] = w * point.position
            val clamped = point.ms.coerceIn(0f, HudModel.GRAPH_MAX_MS)
            ys[index] = h * (1f - clamped / HudModel.GRAPH_MAX_MS)
        }
        if (count == 1) {
            drawCircle(accent, radius = maxOf(1.5f, 1.2f * density), center = Offset(xs[0], ys[0]))
            return@Canvas
        }
        val path = Path()
        path.moveTo(xs[0], ys[0])
        if (count == 2) {
            path.lineTo(xs[1], ys[1])
        } else {
            for (index in 1 until count - 1) {
                val midX = (xs[index] + xs[index + 1]) * 0.5f
                val midY = (ys[index] + ys[index + 1]) * 0.5f
                path.quadraticBezierTo(xs[index], ys[index], midX, midY)
            }
            path.lineTo(xs[count - 1], ys[count - 1])
        }
        drawPath(path, accent, style = stroke)
    }
}

private fun previewTextStyle(size: androidx.compose.ui.unit.TextUnit, weight: FontWeight, color: Color): TextStyle =
    TextStyle(
        fontFamily = FontFamily.Monospace,
        fontWeight = weight,
        fontSize = size,
        letterSpacing = 0.sp,
        fontFeatureSettings = "tnum",
        color = color
    )

private fun metricsPreviewSnapshot(live: EngineLiveSnapshot, system: SystemMetrics): EngineLiveSnapshot {
    val cpu = if (system.ramTotalMb > 0) system.cpuPct else if (live.cpuPct > 0f) live.cpuPct else 0f
    val ramPct = if (system.ramTotalMb > 0) system.ramPct else 0f
    val ramUsed = if (system.ramTotalMb > 0) system.ramUsedMb else 0
    val ramTotal = if (system.ramTotalMb > 0) system.ramTotalMb else 0
    val gpu = when {
        system.gpuPct >= 0f -> system.gpuPct
        live.gpuPct >= 0f -> live.gpuPct
        else -> -1f
    }
    val temp = when {
        system.tempC >= 0f -> system.tempC
        live.tempC >= 0f -> live.tempC
        else -> -1f
    }
    val power = when {
        system.powerW >= 0f -> system.powerW
        live.powerW >= 0f -> live.powerW
        else -> -1f
    }
    val intervals = if (live.frameIntervalsMs.size >= 4) {
        live.frameIntervalsMs
    } else {
        List(480) { index ->
            val t = index.toFloat()
            (8.33f + 1.1f * kotlin.math.sin(t * 0.045f) + 0.5f * kotlin.math.sin(t * 0.11f + 1.1f)).coerceAtLeast(4.5f)
        }
    }
    return EngineLiveSnapshot(
        running = live.running,
        compositorActive = live.compositorActive,
        baseFps = live.baseFps,
        outFps = live.outFps,
        nativeFps = live.nativeFps,
        currentFps = if (live.currentFps > 0) live.currentFps else 120,
        avgFps = if (live.avgFps > 0) live.avgFps else 118,
        low1Fps = if (live.low1Fps > 0) live.low1Fps else 96,
        cpuPct = cpu,
        ramPct = ramPct,
        ramUsedMb = ramUsed,
        ramTotalMb = ramTotal,
        gpuPct = gpu,
        gpuNode = system.gpuNode,
        tempC = temp,
        powerW = power,
        frameIntervalsMs = intervals,
        lsfgReady = live.lsfgReady
    )
}
