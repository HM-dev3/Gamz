package dev.obsidian.frameforge.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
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
import dev.obsidian.frameforge.overlay.ScrubController
import dev.obsidian.frameforge.overlay.formatMultiplier
import dev.obsidian.frameforge.overlay.snapMultiplier
import dev.obsidian.frameforge.ui.theme.AccentInk
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.GlassWell
import dev.obsidian.frameforge.ui.theme.HairlineDark
import dev.obsidian.frameforge.ui.theme.MicroHeaderColor
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite

@Composable
fun MicroHeader(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = MicroHeaderColor
) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = color,
        style = MaterialTheme.typography.labelSmall.copy(
            fontSize = 10.sp,
            letterSpacing = 1.4.sp,
            lineHeight = 14.sp
        ),
        fontWeight = FontWeight.SemiBold,
        maxLines = 1
    )
}

@Composable
fun InstrumentPanel(
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = PaddingValues(18.dp),
    content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit
) {
    ObsidianGlassCard(
        modifier = modifier,
        radius = 22.dp,
        contentPadding = contentPadding,
        content = content
    )
}

@Composable
fun PrecisionSegmented(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onClick: (Int) -> Unit
) {
    KineticSegmentedBar(
        options = options,
        selected = selected,
        modifier = modifier,
        onSelect = onClick
    )
}

@Composable
fun PrecisionScrubTrack(
    controller: ScrubController,
    modifier: Modifier = Modifier,
    enabled: Boolean = true
) {
    PrecisionCapsuleScrubber(
        controller = controller,
        modifier = modifier,
        enabled = enabled
    )
}

@Composable
fun ScrubPercentText(state: State<Float>, fontSize: Int = 12) {
    Text(
        text = "${(state.value.coerceIn(0f, 1f) * 100f).toInt()}%",
        color = PearlWhite,
        style = NumericStyle.copy(fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold)
    )
}

@Composable
fun ScrubMultiplierText(state: State<Float>, fontSize: Int = 14) {
    Text(
        text = formatMultiplier(state.value),
        color = AccentLight,
        style = NumericStyle.copy(fontSize = fontSize.sp, fontWeight = FontWeight.SemiBold)
    )
}

@Composable
fun LabeledPercentBar(
    label: String,
    value: Float,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true,
    header: (@Composable (State<Float>) -> Unit)? = null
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
                text = label,
                color = if (enabled) PearlWhite.copy(alpha = 0.82f) else PearlSecondary.copy(alpha = 0.5f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            if (header != null) {
                header(controller.value)
            } else {
                ScrubPercentText(controller.value)
            }
        }
        PrecisionCapsuleScrubber(
            controller = controller,
            modifier = Modifier.fillMaxWidth().height(30.dp),
            enabled = enabled
        )
    }
}

@Composable
fun LabeledRangeBar(
    label: String,
    value: Float,
    min: Float,
    max: Float,
    format: (Float) -> String,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit,
    enabled: Boolean = true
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
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                color = if (enabled) PearlWhite.copy(alpha = 0.82f) else PearlSecondary.copy(alpha = 0.5f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = format(controller.value.floatValue),
                color = PearlWhite.copy(alpha = if (enabled) 1f else 0.5f),
                style = NumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        PrecisionCapsuleScrubber(
            controller = controller,
            modifier = Modifier.fillMaxWidth().height(28.dp),
            enabled = enabled
        )
    }
}

@Composable
fun LabeledMultiplierBar(
    value: Float,
    onPreview: (Float) -> Unit,
    onCommit: (Float) -> Unit
) {
    val previewState = rememberUpdatedState(onPreview)
    val commitState = rememberUpdatedState(onCommit)
    val controller = remember {
        ScrubController(
            initial = value.coerceIn(1.0f, 3.0f),
            min = 1.0f,
            max = 3.0f,
            step = 0.1f,
            onPreview = { previewState.value(it) },
            onCommit = { commitState.value(snapMultiplier(it)) }
        )
    }
    LaunchedEffect(value) { controller.sync(value.coerceIn(1.0f, 3.0f)) }
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Custom multiplier",
                color = PearlWhite.copy(alpha = 0.82f),
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                StepCapsule("−") { controller.nudge(-0.1f) }
                Spacer(Modifier.width(10.dp))
                ScrubMultiplierText(controller.value)
                Spacer(Modifier.width(10.dp))
                StepCapsule("+") { controller.nudge(0.1f) }
            }
        }
        PrecisionCapsuleScrubber(controller, Modifier.fillMaxWidth().height(30.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "1.0×",
                color = PearlSecondary.copy(alpha = 0.7f),
                style = NumericStyle.copy(fontSize = 10.sp)
            )
            Text(
                text = "3.0×",
                color = PearlSecondary.copy(alpha = 0.7f),
                style = NumericStyle.copy(fontSize = 10.sp)
            )
        }
    }
}

@Composable
private fun StepCapsule(label: String, onClick: () -> Unit) {
    val tick = rememberHapticTick()
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(GlassWell)
            .obsidianGlass(radius = 14.dp, fill = Color.Transparent, sheen = false)
            .pressable {
                tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = PearlWhite,
            style = NumericStyle.copy(fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
        )
    }
}

@Composable
fun PrecisionSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) {
    GlassSwitch(
        checked = checked,
        modifier = modifier,
        onChange = onChange
    )
}

@Composable
fun ToggleRow(
    label: String,
    checked: Boolean,
    modifier: Modifier = Modifier,
    onChange: (Boolean) -> Unit
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            color = PearlWhite.copy(alpha = 0.86f),
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            modifier = Modifier.weight(1f)
        )
        Spacer(Modifier.width(12.dp))
        GlassSwitch(checked = checked, onChange = onChange)
    }
}

@Composable
fun ActionCapsule(
    label: String,
    filled: Boolean,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    val tick = rememberHapticTick()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.42f)
            .clip(RoundedCornerShape(50))
            .then(if (filled) Modifier.primaryPill() else Modifier.obsidianPill(fill = GlassRaised))
            .pressable(enabled = enabled) {
                tick()
                onClick()
            }
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = if (filled) AccentInk else PearlWhite.copy(alpha = 0.94f),
            fontWeight = FontWeight.SemiBold,
            fontSize = 13.sp,
            letterSpacing = 0.2.sp,
            style = MaterialTheme.typography.labelMedium
        )
    }
}

@Composable
fun PrecisionDivider(modifier: Modifier = Modifier, color: Color = HairlineDark) {
    Box(
        modifier
            .fillMaxWidth()
            .height(0.75.dp)
            .background(color.copy(alpha = 0.5f))
    )
}

@Composable
fun TagChip(text: String, modifier: Modifier = Modifier, accent: Boolean = true) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(7.dp))
            .background(GlassWell)
            .obsidianGlass(radius = 7.dp, fill = Color.Transparent, sheen = false, rimWidth = 0.75.dp)
            .padding(horizontal = 6.dp, vertical = 2.dp)
    ) {
        Text(
            text = text,
            color = if (accent) AccentLight else PearlSecondary,
            style = NumericStyle.copy(fontSize = 8.sp, fontWeight = FontWeight.Bold),
            maxLines = 1
        )
    }
}
