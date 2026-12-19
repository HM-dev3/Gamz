package dev.obsidian.frameforge.ui.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.R
import dev.obsidian.frameforge.ui.theme.CrispWhite
import dev.obsidian.frameforge.ui.theme.PureBlack

private fun clamp01(value: Float): Float = value.coerceIn(0f, 1f)

private fun stage(progress: Float, start: Float, end: Float): Float =
    clamp01((progress - start) / (end - start))

private fun easeOutCubic(value: Float): Float {
    val u = 1f - clamp01(value)
    return 1f - u * u * u
}

private fun easeOutQuint(value: Float): Float {
    val u = 1f - clamp01(value)
    return 1f - u * u * u * u * u
}

private fun easeInOutCubic(value: Float): Float {
    val x = clamp01(value)
    return if (x < 0.5f) {
        4f * x * x * x
    } else {
        val u = -2f * x + 2f
        1f - (u * u * u) / 2f
    }
}

private fun easeOutBack(value: Float): Float {
    val c1 = 1.70158f
    val c3 = c1 + 1f
    val u = clamp01(value) - 1f
    return 1f + c3 * u * u * u + c1 * u * u
}

private fun mix(from: Float, to: Float, amount: Float): Float = from + (to - from) * amount

@Composable
fun BootSplashOverlay(visible: Boolean, modifier: Modifier = Modifier) {
    AnimatedVisibility(
        visible = visible,
        enter = EnterTransition.None,
        exit = fadeOut(tween(durationMillis = 340, easing = FastOutSlowInEasing)) +
            scaleOut(targetScale = 1.045f, animationSpec = tween(durationMillis = 340, easing = FastOutSlowInEasing)),
        modifier = modifier.fillMaxSize()
    ) {
        val progress = remember { Animatable(0f) }
        LaunchedEffect(Unit) {
            progress.animateTo(1f, tween(durationMillis = 1950, easing = LinearEasing))
        }
        val p = progress.value
        val logo = ImageBitmap.imageResource(R.drawable.gamez_logo)

        val glowIn = easeOutCubic(stage(p, 0f, 0.38f))
        val logoIn = stage(p, 0.02f, 0.42f)
        val logoScale = mix(0.62f, 1f, easeOutBack(logoIn))
        val logoAlpha = easeOutCubic(stage(p, 0.02f, 0.24f))
        val logoRotation = mix(-9f, 0f, easeOutQuint(logoIn))
        val rise = mix(26f, 0f, easeOutQuint(stage(p, 0f, 0.4f)))

        val ringDrive = easeOutQuint(stage(p, 0.04f, 0.72f))
        val ringFade = 1f - easeInOutCubic(stage(p, 0.68f, 0.96f))
        val arcDrive = easeOutCubic(stage(p, 0.05f, 0.9f))
        val arcFade = (1f - easeInOutCubic(stage(p, 0.7f, 0.96f))) * easeOutCubic(stage(p, 0.06f, 0.34f))

        val sweepRaw = stage(p, 0.3f, 0.72f)
        val sweep = mix(-0.25f, 1.25f, easeInOutCubic(sweepRaw))
        val sweepAlpha = if (sweepRaw <= 0f || sweepRaw >= 1f) 0f else 1f

        val titleIn = stage(p, 0.3f, 0.64f)
        val titleAlpha = easeOutCubic(titleIn)
        val titleSpacing = mix(18f, 1.2f, easeOutQuint(titleIn))
        val titleOffset = mix(22f, 0f, easeOutQuint(titleIn))

        val subIn = stage(p, 0.44f, 0.76f)
        val subAlpha = easeOutCubic(subIn)
        val subSpacing = mix(7.5f, 3.4f, easeOutQuint(subIn))

        val barIn = easeInOutCubic(stage(p, 0.16f, 0.86f))
        val barAlpha = easeOutCubic(stage(p, 0.1f, 0.32f))

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(PureBlack),
            contentAlignment = Alignment.Center
        ) {
            Canvas(Modifier.fillMaxSize()) {
                val center = Offset(size.width / 2f, size.height / 2f)
                val radius = size.minDimension * 0.82f
                drawCircle(
                    brush = Brush.radialGradient(
                        colors = listOf(
                            CrispWhite.copy(alpha = 0.085f * glowIn),
                            CrispWhite.copy(alpha = 0.022f * glowIn),
                            Color.Transparent
                        ),
                        center = center,
                        radius = radius
                    ),
                    radius = radius,
                    center = center
                )
                val haloAlpha = 0.045f * glowIn * ringFade
                if (haloAlpha > 0.001f) {
                    val haloRadius = size.minDimension * mix(0.16f, 0.34f, ringDrive)
                    drawCircle(
                        brush = Brush.radialGradient(
                            colors = listOf(CrispWhite.copy(alpha = haloAlpha), Color.Transparent),
                            center = center,
                            radius = haloRadius
                        ),
                        radius = haloRadius,
                        center = center
                    )
                }
            }
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
                modifier = Modifier.graphicsLayer { translationY = rise }
            ) {
                Box(Modifier.size(236.dp), contentAlignment = Alignment.Center) {
                    Canvas(Modifier.fillMaxSize()) {
                        val c = Offset(size.width / 2f, size.height / 2f)
                        val base = size.minDimension * 0.31f
                        val ringRadius = base * mix(0.7f, 1.55f, ringDrive)
                        val ringAlpha = (1f - ringDrive) * 0.5f * glowIn * ringFade
                        if (ringAlpha > 0.001f) {
                            drawCircle(
                                color = CrispWhite.copy(alpha = ringAlpha),
                                radius = ringRadius,
                                center = c,
                                style = Stroke(width = 1.1.dp.toPx())
                            )
                        }
                        val innerRadius = base * mix(0.55f, 1.05f, ringDrive)
                        val innerAlpha = (1f - ringDrive) * 0.34f * glowIn * ringFade
                        if (innerAlpha > 0.001f) {
                            drawCircle(
                                color = CrispWhite.copy(alpha = innerAlpha),
                                radius = innerRadius,
                                center = c,
                                style = Stroke(width = 0.9.dp.toPx())
                            )
                        }
                        if (arcFade > 0.001f) {
                            val arcRadius = base * 1.22f
                            val rotation = mix(-40f, 250f, arcDrive)
                            drawArc(
                                color = CrispWhite.copy(alpha = 0.55f * arcFade),
                                startAngle = rotation,
                                sweepAngle = 64f,
                                useCenter = false,
                                topLeft = Offset(c.x - arcRadius, c.y - arcRadius),
                                size = Size(arcRadius * 2f, arcRadius * 2f),
                                style = Stroke(width = 1.6.dp.toPx(), cap = StrokeCap.Round)
                            )
                            drawArc(
                                color = CrispWhite.copy(alpha = 0.28f * arcFade),
                                startAngle = rotation + 180f,
                                sweepAngle = 30f,
                                useCenter = false,
                                topLeft = Offset(c.x - arcRadius, c.y - arcRadius),
                                size = Size(arcRadius * 2f, arcRadius * 2f),
                                style = Stroke(width = 1.2.dp.toPx(), cap = StrokeCap.Round)
                            )
                            val innerArcRadius = base * 0.84f
                            drawArc(
                                color = CrispWhite.copy(alpha = 0.24f * arcFade),
                                startAngle = -rotation * 0.7f + 120f,
                                sweepAngle = 44f,
                                useCenter = false,
                                topLeft = Offset(c.x - innerArcRadius, c.y - innerArcRadius),
                                size = Size(innerArcRadius * 2f, innerArcRadius * 2f),
                                style = Stroke(width = 1.1.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .size(156.dp)
                            .graphicsLayer {
                                alpha = logoAlpha
                                scaleX = logoScale
                                scaleY = logoScale
                                rotationZ = logoRotation
                            }
                    ) {
                        Canvas(Modifier.fillMaxSize()) {
                            val w = size.width
                            val h = size.height
                            val layer = Rect(0f, 0f, w, h)
                            drawContext.canvas.saveLayer(layer, Paint())
                            drawImage(
                                image = logo,
                                srcOffset = IntOffset.Zero,
                                srcSize = IntSize(logo.width, logo.height),
                                dstOffset = IntOffset.Zero,
                                dstSize = IntSize(w.toInt(), h.toInt()),
                                filterQuality = FilterQuality.High
                            )
                            if (sweepAlpha > 0f) {
                                rotate(degrees = -24f, pivot = Offset(w / 2f, h / 2f)) {
                                    val sweepWidth = w * 0.34f
                                    val startX = sweep * (w + sweepWidth) - sweepWidth
                                    drawRect(
                                        brush = Brush.horizontalGradient(
                                            colors = listOf(
                                                Color.Transparent,
                                                CrispWhite.copy(alpha = 0f),
                                                CrispWhite.copy(alpha = 0.78f),
                                                CrispWhite.copy(alpha = 0f),
                                                Color.Transparent
                                            ),
                                            startX = startX,
                                            endX = startX + sweepWidth
                                        ),
                                        topLeft = Offset(startX, -h * 0.4f),
                                        size = Size(sweepWidth, h * 1.8f),
                                        blendMode = BlendMode.SrcAtop
                                    )
                                }
                            }
                            drawContext.canvas.restore()
                        }
                    }
                }
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "GameZ",
                    color = CrispWhite.copy(alpha = titleAlpha),
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 34.sp,
                    letterSpacing = titleSpacing.sp,
                    modifier = Modifier.graphicsLayer { translationY = titleOffset }
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    text = "Z FRAME GENERATOR",
                    color = CrispWhite.copy(alpha = 0.52f * subAlpha),
                    fontWeight = FontWeight.Medium,
                    fontSize = 10.sp,
                    letterSpacing = subSpacing.sp
                )
                Spacer(Modifier.height(30.dp))
                Canvas(
                    Modifier
                        .width(168.dp)
                        .height(3.dp)
                        .graphicsLayer { alpha = barAlpha }
                ) {
                    val radius = size.height / 2f
                    drawRoundRect(
                        color = CrispWhite.copy(alpha = 0.16f),
                        size = size,
                        cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius)
                    )
                    val fillWidth = size.width * barIn
                    if (fillWidth > 0.5f) {
                        drawRoundRect(
                            brush = Brush.horizontalGradient(
                                colors = listOf(
                                    CrispWhite.copy(alpha = 0.55f),
                                    CrispWhite,
                                    CrispWhite.copy(alpha = 0.85f)
                                ),
                                startX = 0f,
                                endX = size.width
                            ),
                            size = Size(fillWidth, size.height),
                            cornerRadius = androidx.compose.ui.geometry.CornerRadius(radius, radius)
                        )
                    }
                }
            }
        }
    }
}
