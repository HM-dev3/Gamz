package dev.obsidian.frameforge.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.obsidian.frameforge.overlay.ScrubController
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentCore
import dev.obsidian.frameforge.ui.theme.AccentInk
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.GlassSurface
import dev.obsidian.frameforge.ui.theme.GlassWell
import dev.obsidian.frameforge.ui.theme.ObsidianVoid
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlinx.coroutines.isActive

class LoopClock {
    internal val state = mutableFloatStateOf(0f)
    val value: Float
        get() = state.floatValue
}

@Composable
fun rememberLoopClock(periodMillis: Long, running: Boolean = true): LoopClock {
    val clock = remember { LoopClock() }
    LaunchedEffect(running, periodMillis) {
        if (!running) {
            return@LaunchedEffect
        }
        var last = 0L
        while (isActive) {
            withFrameNanos { now ->
                if (last != 0L && periodMillis > 0L) {
                    val delta = (now - last) / 1_000_000_000f
                    clock.state.floatValue = (clock.state.floatValue + delta * 1000f / periodMillis) % 1f
                }
                last = now
            }
        }
    }
    return clock
}

@Composable
fun rememberResumed(): Boolean {
    val lifecycleOwner = LocalLifecycleOwner.current
    val lifecycleState by lifecycleOwner.lifecycle.currentStateFlow.collectAsStateWithLifecycle()
    return lifecycleState == Lifecycle.State.RESUMED
}

@Composable
fun Modifier.pressable(
    enabled: Boolean = true,
    scaleDown: Float = 0.975f,
    onClick: () -> Unit
): Modifier {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed && enabled) scaleDown else 1f,
        animationSpec = spring(dampingRatio = 0.72f, stiffness = Spring.StiffnessMediumLow),
        label = "press_scale"
    )
    return this
        .graphicsLayer {
            scaleX = scale
            scaleY = scale
        }
        .clickable(
            interactionSource = interaction,
            indication = null,
            enabled = enabled,
            onClick = onClick
        )
}

fun Modifier.matteSurface(
    radius: Dp,
    fill: Color = GlassSurface,
    hairline: Boolean = true,
    hairlineWidth: Dp = 0.5.dp
): Modifier = drawWithCache {
    val stroke = hairlineWidth.toPx()
    val r = radius.toPx()
    val sheen = Brush.verticalGradient(
        colors = listOf(Color(0x0BFFFFFF), Color.Transparent, Color(0x05000000)),
        startY = 0f,
        endY = size.height
    )
    onDrawWithContent {
        val w = this.size.width
        val h = this.size.height
        val cr = CornerRadius(min(r, h / 2f), min(r, h / 2f))
        drawRoundRect(color = fill, size = this.size, cornerRadius = cr)
        drawRoundRect(brush = sheen, size = this.size, cornerRadius = cr)
        drawContent()
        if (hairline) {
            val inset = stroke / 2f
            val rr = CornerRadius(max(0f, min(r, h / 2f) - inset), max(0f, min(r, h / 2f) - inset))
            drawRoundRect(
                color = Color(0xFF242428),
                topLeft = Offset(inset, inset),
                size = Size(max(0f, w - stroke), max(0f, h - stroke)),
                cornerRadius = rr,
                style = Stroke(stroke)
            )
        }
    }
}

fun Modifier.obsidianGlass(
    radius: Dp,
    fill: Color = GlassSurface,
    rim: Boolean = true,
    sheen: Boolean = false,
    rimWidth: Dp = 0.5.dp
): Modifier = matteSurface(radius = radius, fill = fill, hairline = rim, hairlineWidth = rimWidth)

fun Modifier.obsidianPill(
    fill: Color = GlassRaised,
    rimWidth: Dp = 0.75.dp
): Modifier = drawWithCache {
    val stroke = rimWidth.toPx()
    val sheen = Brush.verticalGradient(
        colors = listOf(Color(0x12FFFFFF), Color.Transparent, Color(0x08000000)),
        startY = 0f,
        endY = size.height
    )
    onDrawWithContent {
        val cr = CornerRadius(size.height / 2f, size.height / 2f)
        drawRoundRect(color = fill, size = size, cornerRadius = cr)
        drawRoundRect(brush = sheen, size = size, cornerRadius = cr)
        drawContent()
        val inset = stroke / 2f
        drawRoundRect(
            color = Color(0xFF2A2A2E),
            topLeft = Offset(inset, inset),
            size = Size(max(0f, size.width - stroke), max(0f, size.height - stroke)),
            cornerRadius = CornerRadius(max(0f, size.height / 2f - inset), max(0f, size.height / 2f - inset)),
            style = Stroke(stroke)
        )
    }
}

fun Modifier.secondarySurface(radius: Dp = 12.dp): Modifier = drawWithCache {
    val stroke = 0.75.dp.toPx()
    val r = radius.toPx()
    val fill = Brush.verticalGradient(listOf(Color(0xFF1A1A1D), Color(0xFF131316)), startY = 0f, endY = size.height)
    val sheen = Brush.verticalGradient(listOf(Color(0x14FFFFFF), Color.Transparent), startY = 0f, endY = size.height * 0.5f)
    onDrawWithContent {
        val cr = CornerRadius(r, r)
        drawRoundRect(brush = fill, size = size, cornerRadius = cr)
        drawRoundRect(brush = sheen, size = size, cornerRadius = cr)
        drawContent()
        val inset = stroke / 2f
        drawRoundRect(
            color = Color(0xFF2C2C30),
            topLeft = Offset(inset, inset),
            size = Size(max(0f, size.width - stroke), max(0f, size.height - stroke)),
            cornerRadius = CornerRadius(max(0f, r - inset), max(0f, r - inset)),
            style = Stroke(stroke)
        )
    }
}

fun Modifier.primaryPill(): Modifier = drawWithCache {
    val stroke = 1.dp.toPx()
    val r = 12.dp.toPx()
    val fill = Brush.verticalGradient(
        colors = listOf(Color(0xFFFFFFFF), Color(0xFFEFF0F4), Color(0xFFE2E4EA)),
        startY = 0f,
        endY = size.height
    )
    onDrawWithContent {
        val cr = CornerRadius(r, r)
        drawRoundRect(color = Color(0x33000000), topLeft = Offset(0f, 2.dp.toPx()), size = size, cornerRadius = cr)
        drawRoundRect(brush = fill, size = size, cornerRadius = cr)
        drawContent()
        val inset = stroke / 2f
        drawRoundRect(
            brush = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0x1A000000)), startY = 0f, endY = size.height),
            topLeft = Offset(inset, inset),
            size = Size(max(0f, size.width - stroke), max(0f, size.height - stroke)),
            cornerRadius = CornerRadius(max(0f, r - inset), max(0f, r - inset)),
            style = Stroke(stroke)
        )
    }
}

@Composable
fun Modifier.liquidShimmer(
    enabled: Boolean = true,
    radius: Dp = 16.dp,
    intensity: Float = 1f
): Modifier = this

@Composable
fun StarfieldBackground(modifier: Modifier = Modifier) {
    val resumed = rememberResumed()
    val clock = rememberLoopClock(periodMillis = 120000L, running = resumed)
    Canvas(modifier = modifier) {
        drawRect(color = ObsidianVoid)
        val phase = clock.value
        for (index in 0 until 52) {
            val seed = (index + 1) * 7919
            val baseX = ((seed * 37) % 1009) / 1009f
            val baseY = ((seed * 53) % 1013) / 1013f
            val speed = 0.55f + ((seed % 7) * 0.11f)
            val rawY = baseY - phase * speed * 2f
            val yFrac = ((rawY % 1f) + 1f) % 1f
            val sway = sin((phase * 8f + index * 0.9f) * 2f * PI.toFloat()) * 4f
            val twinkle = 0.55f + 0.45f * sin((phase * 14f + index * 1.7f) * 2f * PI.toFloat())
            val radius = (0.5f + ((seed % 6) * 0.13f)) * density
            val blueStar = index % 9 == 0
            val color = if (blueStar) {
                Accent.copy(alpha = 0.30f * twinkle)
            } else {
                Color.White.copy(alpha = (0.14f + ((seed % 5) * 0.045f)) * twinkle)
            }
            drawCircle(
                color = color,
                radius = radius,
                center = Offset(baseX * size.width + sway, yFrac * size.height)
            )
        }
    }
}

@Composable
fun ObsidianAuraBackdrop(
    modifier: Modifier = Modifier,
    centerXFraction: Float = 0.5f,
    centerYFraction: Float = 0.5f
) {
    Box(modifier = modifier.background(ObsidianVoid))
}

@Composable
fun ObsidianGlassCard(
    modifier: Modifier = Modifier,
    radius: Dp = 14.dp,
    shimmer: Boolean = false,
    fill: Color = GlassSurface,
    contentPadding: PaddingValues = PaddingValues(16.dp),
    onClick: (() -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    val tick = rememberHapticTick()
    val interactive = if (onClick != null) {
        Modifier.pressable(scaleDown = 0.992f) {
            tick()
            onClick()
        }
    } else {
        Modifier
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .matteSurface(radius = radius, fill = fill)
            .then(interactive)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun GlassCard(
    modifier: Modifier = Modifier,
    shape: androidx.compose.ui.graphics.Shape = RoundedCornerShape(14.dp),
    contentPadding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .matteSurface(radius = 14.dp, fill = GlassSurface)
            .padding(contentPadding),
        content = content
    )
}

@Composable
fun LiquidGlassPill(
    text: String,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
    enabled: Boolean = true,
    fontSize: TextUnit = 12.sp,
    contentPadding: PaddingValues = PaddingValues(horizontal = 16.dp, vertical = 10.dp),
    leading: (@Composable RowScope.() -> Unit)? = null,
    onClick: () -> Unit
) {
    val tick = rememberHapticTick()
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = modifier
            .alpha(if (enabled) 1f else 0.42f)
            .clip(shape)
            .then(if (selected) Modifier.primaryPill() else Modifier.secondarySurface(12.dp))
            .pressable(enabled = enabled) {
                tick()
                onClick()
            }
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center
    ) {
        if (leading != null) {
            leading()
        }
        Text(
            text = text,
            color = if (selected) AccentInk else PearlWhite.copy(alpha = 0.94f),
            fontSize = fontSize,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.1.sp,
            maxLines = 1
        )
    }
}

@Composable
fun KineticSegmentedBar(
    options: List<String>,
    selected: Int,
    modifier: Modifier = Modifier,
    onSelect: (Int) -> Unit
) {
    val tick = rememberHapticTick()
    val count = options.size.coerceAtLeast(1)
    val activeIndex = selected.coerceIn(0, count - 1)
    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF0C0C0E))
            .matteSurface(radius = 12.dp, fill = Color.Transparent, hairlineWidth = 0.75.dp)
            .padding(3.dp)
    ) {
        val itemWidth = maxWidth / count
        val offset by animateDpAsState(
            targetValue = itemWidth * activeIndex,
            animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow),
            label = "segment_pill"
        )
        Box(
            modifier = Modifier
                .offset(x = offset)
                .width(itemWidth)
                .fillMaxHeight()
                .drawWithCache {
                    val r = 9.dp.toPx()
                    val cr = CornerRadius(r, r)
                    val fill = Brush.verticalGradient(listOf(Color(0xFFFFFFFF), Color(0xFFEDEEF3), Color(0xFFE2E4EA)), startY = 0f, endY = size.height)
                    onDrawWithContent {
                        drawRoundRect(color = Color(0x44000000), topLeft = Offset(0f, 1.5.dp.toPx()), size = size, cornerRadius = cr)
                        drawRoundRect(brush = fill, size = size, cornerRadius = cr)
                        drawContent()
                    }
                }
        )
        Row(modifier = Modifier.fillMaxSize()) {
            options.forEachIndexed { index, label ->
                val active = index == activeIndex
                Box(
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
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = label,
                        color = if (active) AccentInk else Color(0xFF8B8C96),
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        fontSize = if (count >= 6) 10.sp else 12.sp,
                        letterSpacing = 0.1.sp,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
fun PrecisionCapsuleScrubber(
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
        val thumbRadius = min(7.5.dp.toPx(), size.height * 0.34f)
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
fun GlassSwitch(
    checked: Boolean,
    modifier: Modifier = Modifier,
    compact: Boolean = false,
    enabled: Boolean = true,
    onChange: (Boolean) -> Unit
) {
    val tick = rememberHapticTick()
    val interaction = remember { MutableInteractionSource() }
    val trackWidth = if (compact) 36.dp else 40.dp
    val trackHeight = if (compact) 20.dp else 24.dp
    val knobSize = if (compact) 14.dp else 18.dp
    val knobX by animateDpAsState(
        targetValue = if (checked) trackWidth - knobSize - 3.dp else 3.dp,
        animationSpec = spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow),
        label = "switch_knob"
    )
    val track by animateColorAsState(
        targetValue = if (checked) AccentCore else Color(0xFF1A1A1D),
        animationSpec = tween(durationMillis = 170),
        label = "switch_track"
    )
    Box(
        modifier = modifier
            .size(width = trackWidth, height = trackHeight)
            .alpha(if (enabled) 1f else 0.4f)
            .drawWithCache {
                val stroke = 0.75.dp.toPx()
                onDrawWithContent {
                    val cr = CornerRadius(size.height / 2f, size.height / 2f)
                    drawRoundRect(color = track, size = size, cornerRadius = cr)
                    drawContent()
                    val inset = stroke / 2f
                    drawRoundRect(
                        color = if (checked) Accent.copy(alpha = 0.75f) else Color(0xFF2C2C30),
                        topLeft = Offset(inset, inset),
                        size = Size(max(0f, size.width - stroke), max(0f, size.height - stroke)),
                        cornerRadius = CornerRadius(max(0f, size.height / 2f - inset), max(0f, size.height / 2f - inset)),
                        style = Stroke(stroke)
                    )
                }
            }
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled
            ) {
                tick()
                onChange(!checked)
            }
    ) {
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .offset(x = knobX)
                .size(knobSize)
                .drawWithCache {
                    onDrawWithContent {
                        drawCircle(color = ObsidianVoid.copy(alpha = 0.35f), radius = size.minDimension / 2f, center = Offset(size.width / 2f, size.height / 2f + 0.6.dp.toPx()))
                        drawCircle(color = PearlWhite, radius = size.minDimension / 2f, center = Offset(size.width / 2f, size.height / 2f))
                        drawContent()
                    }
                }
        )
    }
}

@Composable
fun CircleSwatch(
    color: Color,
    selected: Boolean,
    modifier: Modifier = Modifier,
    dotRadius: Dp = 10.dp,
    ringRadius: Dp = 12.25.dp,
    onClick: () -> Unit
) {
    val cell = ringRadius * 2f + 1.5.dp
    Canvas(
        modifier = modifier
            .size(cell)
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onClick
            )
    ) {
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(color = color, radius = dotRadius.toPx(), center = center)
        if (selected) {
            drawCircle(
                color = PearlWhite,
                radius = ringRadius.toPx(),
                center = center,
                style = Stroke(width = 1.5.dp.toPx())
            )
        }
    }
}

@Composable
fun GlassWellBox(
    modifier: Modifier = Modifier,
    radius: Dp = 12.dp,
    content: @Composable BoxScope.() -> Unit
) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(radius))
            .background(GlassWell),
        content = content
    )
}
