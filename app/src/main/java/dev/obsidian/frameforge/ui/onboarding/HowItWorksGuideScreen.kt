package dev.obsidian.frameforge.ui.onboarding

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.data.CommunityLinks
import dev.obsidian.frameforge.ui.components.UpdateBanner
import dev.obsidian.frameforge.ui.components.matteSurface
import dev.obsidian.frameforge.update.UpdateInfo
import dev.obsidian.frameforge.ui.components.pressable
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.GlassSurface
import dev.obsidian.frameforge.ui.theme.ObsidianVoid
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import dev.obsidian.frameforge.ui.theme.StatusLive
import kotlinx.coroutines.launch
import kotlin.math.hypot

@Composable
fun HowItWorksGuideScreen(
    onEnterGameZ: () -> Unit,
    onOpenWirelessDebugging: () -> Unit,
    onActivateEngineNow: () -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    updateLatest: UpdateInfo? = null,
    updateAvailable: Boolean = false,
    updateDismissed: Boolean = false,
    onDismissUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val pagerState = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val tick = rememberHapticTick()

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(ObsidianVoid)
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .systemBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
        ) {
            Spacer(Modifier.height(14.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "GAMEZ · FIELD GUIDE",
                    color = AccentLight,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = 10.sp,
                        letterSpacing = 2.4.sp,
                        lineHeight = 14.sp
                    ),
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                if (onClose != null) {
                    CloseMark(onClick = onClose)
                }
            }
            AnimatedVisibility(
                visible = updateAvailable && !updateDismissed && updateLatest != null,
                enter = fadeIn(tween(220)) + expandVertically(tween(220)),
                exit = fadeOut(tween(150)) + shrinkVertically(tween(180))
            ) {
                if (updateLatest != null) {
                    UpdateBanner(
                        update = updateLatest,
                        horizontalPadding = 0.dp,
                        onUpdate = {
                            val url = updateLatest.releaseUrl.ifBlank { updateLatest.apkUrl }
                            CommunityLinks.open(context, url)
                        },
                        onDismiss = onDismissUpdate
                    )
                }
            }
            Spacer(Modifier.height(4.dp))
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                pageSpacing = 20.dp
            ) { page ->
                GuidePage(
                    page = page,
                    onOpenWirelessDebugging = onOpenWirelessDebugging,
                    onActivateEngineNow = onActivateEngineNow
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 8.dp, bottom = 12.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    repeat(4) { index ->
                        val active = pagerState.currentPage == index
                        Box(
                            modifier = Modifier
                                .width(if (active) 22.dp else 8.dp)
                                .height(3.dp)
                                .clip(RoundedCornerShape(50))
                                .background(if (active) Accent else Color(0xFF26262A))
                        )
                    }
                }
                if (pagerState.currentPage > 0) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .pressable {
                                tick()
                                scope.launch {
                                    pagerState.animateScrollToPage(pagerState.currentPage - 1)
                                }
                            }
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    ) {
                        Text(
                            text = "Back",
                            color = PearlSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp
                        )
                    }
                }
            }
            val isLast = pagerState.currentPage == 3
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matteSurface(radius = 14.dp, fill = Accent)
                    .pressable {
                        tick()
                        if (isLast) {
                            onEnterGameZ()
                        } else {
                            scope.launch {
                                pagerState.animateScrollToPage(pagerState.currentPage + 1)
                            }
                        }
                    }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (isLast) "Enter GameZ" else "Next",
                    color = PearlWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.3.sp
                )
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun GuidePage(
    page: Int,
    onOpenWirelessDebugging: () -> Unit,
    onActivateEngineNow: () -> Unit
) {
    val measurer = rememberTextMeasurer()
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(top = 2.dp, bottom = 4.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(232.dp)
                .matteSurface(radius = 18.dp, fill = GlassSurface)
        ) {
            when (page) {
                0 -> drawStepOne(measurer)
                1 -> drawStepTwo(measurer)
                2 -> drawStepThree(measurer)
                else -> drawStepFour(measurer)
            }
        }
        Spacer(Modifier.height(16.dp))
        Text(
            text = "STEP ${page + 1} OF 4",
            color = AccentLight,
            fontFamily = FontFamily.Monospace,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.8.sp,
            style = TextStyle(fontFeatureSettings = "tnum")
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = guideTitle(page),
            color = PearlWhite,
            fontSize = 22.sp,
            lineHeight = 27.sp,
            fontWeight = FontWeight.Bold,
            letterSpacing = (-0.4).sp
        )
        Spacer(Modifier.height(12.dp))
        when (page) {
            0 -> StepOneBody(onOpenWirelessDebugging, onActivateEngineNow)
            1 -> StepTwoBody()
            2 -> StepThreeBody()
            else -> StepFourBody()
        }
    }
}

private fun guideTitle(page: Int): String = when (page) {
    0 -> "Activate the UID 2000 Engine"
    1 -> "How Z Frame Generator Works"
    2 -> "Edge Beacon & Command Dock"
    else -> "Auto-Pause, Vault & Focus Shield"
}

@Composable
private fun StepOneBody(
    onOpenWirelessDebugging: () -> Unit,
    onActivateEngineNow: () -> Unit
) {
    GuideInstruction(marker = "1", text = "Enable Developer Options if they are hidden: tap Build number seven times in About phone.")
    GuideInstruction(marker = "2", text = "Turn on Wireless Debugging in Settings → Developer Options.")
    GuideInstruction(marker = "3", text = "Tap Activate Engine Now in GameZ and enter the 6-digit pairing code once.")
    GuideNote(text = "The UID 2000 engine stays active automatically unless Wireless Debugging is turned off or the phone reboots.")
    Spacer(Modifier.height(16.dp))
    GuideAction(label = "Open Wireless Debugging", primary = false, onClick = onOpenWirelessDebugging)
    Spacer(Modifier.height(8.dp))
    GuideAction(label = "Activate Engine Now", primary = true, onClick = onActivateEngineNow)
}

@Composable
private fun StepTwoBody() {
    GuideInstruction(marker = "01", text = "Pick 2×, 3× or Custom (1.0×–3.0×) to choose how many frames Z Frame Generator synthesizes for each captured display frame.")
    GuideInstruction(marker = "02", text = "Frame N-1 and Frame N are read live; GPU motion vectors estimate movement and a synthesized intermediate frame is presented between them.")
    GuideInstruction(marker = "03", text = "Match Flow Scale to your GPU headroom, then tune live Sharpness and HDR Vibrance at any time. Game files are never modified.")
}

@Composable
private fun StepThreeBody() {
    GuideInstruction(marker = "01", text = "Tap or swipe inward on the matte Obsidian + Burgundy Edge Beacon to open controls mid-match.")
    GuideInstruction(marker = "02", text = "Drag the live Metrics HUD anywhere on screen and run Quick Boost without closing the game.")
    GuideInstruction(marker = "03", text = "The 4-tab command dock holds Z-FG, Metrics, Boost and Aim; drag the beacon vertically to reposition it away from fire and scope buttons.")
}

@Composable
private fun StepFourBody() {
    GuideInstruction(marker = "01", text = "Swipe Home or pull the notification shade: every overlay detaches and Z Frame Generator drops to 0% GPU, then resumes automatically when you return to the game.")
    GuideInstruction(marker = "02", text = "Per-game profiles, focus shield and refresh-rate lock stay tuned for each title.")
    GuideInstruction(marker = "03", text = "The private GameZ Vault hides selected games from your library; Restore All brings everything back in one tap.")
}

@Composable
private fun GuideInstruction(marker: String, text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp)
    ) {
        Text(
            text = marker,
            color = AccentLight,
            fontFamily = FontFamily.Monospace,
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            style = TextStyle(fontFeatureSettings = "tnum"),
            modifier = Modifier.width(24.dp)
        )
        Text(
            text = text,
            color = PearlSecondary,
            fontSize = 13.sp,
            lineHeight = 19.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun GuideNote(text: String) {
    Spacer(Modifier.height(8.dp))
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(GlassRaised)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(50))
                .background(Accent)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = text,
            color = PearlSecondary,
            fontSize = 11.sp,
            lineHeight = 16.sp
        )
    }
}

@Composable
private fun GuideAction(
    label: String,
    primary: Boolean,
    onClick: () -> Unit
) {
    val tick = rememberHapticTick()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .matteSurface(
                radius = 13.dp,
                fill = if (primary) Accent else GlassRaised,
                hairline = !primary
            )
            .pressable {
                tick()
                onClick()
            }
            .padding(vertical = 15.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = label,
            color = PearlWhite,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 0.2.sp
        )
    }
}

private class SchematicFrame(val s: Float, val ox: Float, val oy: Float) {
    fun x(value: Float): Float = ox + value * s
    fun y(value: Float): Float = oy + value * s
    fun z(value: Float): Float = value * s

    companion object {
        fun of(scope: DrawScope, designWidth: Float, designHeight: Float): SchematicFrame {
            val scale = minOf(scope.size.width / designWidth, scope.size.height / designHeight)
            return SchematicFrame(
                s = scale,
                ox = (scope.size.width - designWidth * scale) / 2f,
                oy = (scope.size.height - designHeight * scale) / 2f
            )
        }
    }
}

private fun DrawScope.label(
    measurer: TextMeasurer,
    text: String,
    x: Float,
    y: Float,
    unit: Float,
    color: Color,
    mono: Boolean = true,
    weight: FontWeight = FontWeight.Medium,
    spacing: Float = 0f,
    alignRight: Boolean = false,
    alignCenter: Boolean = false
) {
    val divisor = (density * fontScale).coerceAtLeast(0.01f)
    val style = TextStyle(
        color = color,
        fontSize = (unit / divisor).sp,
        fontWeight = weight,
        fontFamily = if (mono) FontFamily.Monospace else FontFamily.SansSerif,
        letterSpacing = (spacing / divisor).sp,
        fontFeatureSettings = "tnum"
    )
    val layout = measurer.measure(
        text = AnnotatedString(text),
        style = style,
        maxLines = 1,
        softWrap = false
    )
    val left = when {
        alignRight -> x - layout.size.width
        alignCenter -> x - layout.size.width / 2f
        else -> x
    }
    drawText(layout, topLeft = Offset(left, y))
}

private fun DrawScope.arrowHead(
    tipX: Float,
    tipY: Float,
    dirX: Float,
    dirY: Float,
    color: Color,
    width: Float,
    head: Float
) {
    val length = hypot(dirX.toDouble(), dirY.toDouble()).toFloat().coerceAtLeast(0.001f)
    val ux = dirX / length
    val uy = dirY / length
    val px = -uy
    val py = ux
    val baseX = tipX - ux * head
    val baseY = tipY - uy * head
    drawLine(
        color = color,
        start = Offset(tipX, tipY),
        end = Offset(baseX + px * head * 0.6f, baseY + py * head * 0.6f),
        strokeWidth = width,
        cap = StrokeCap.Round
    )
    drawLine(
        color = color,
        start = Offset(tipX, tipY),
        end = Offset(baseX - px * head * 0.6f, baseY - py * head * 0.6f),
        strokeWidth = width,
        cap = StrokeCap.Round
    )
}

private fun DrawScope.arrow(
    fromX: Float,
    fromY: Float,
    toX: Float,
    toY: Float,
    color: Color,
    width: Float,
    head: Float
) {
    drawLine(
        color = color,
        start = Offset(fromX, fromY),
        end = Offset(toX, toY),
        strokeWidth = width,
        cap = StrokeCap.Round
    )
    arrowHead(toX, toY, toX - fromX, toY - fromY, color, width, head)
}

private fun DrawScope.drawStepOne(measurer: TextMeasurer) {
    val f = SchematicFrame.of(this, 340f, 208f)
    val phaseFill = Color(0xFF101013)
    drawRoundRect(
        color = phaseFill,
        topLeft = Offset(f.x(16f), f.y(8f)),
        size = Size(f.z(118f), f.z(192f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.50f),
        topLeft = Offset(f.x(16f), f.y(8f)),
        size = Size(f.z(118f), f.z(192f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(1.2f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.25f),
        topLeft = Offset(f.x(63f), f.y(14f)),
        size = Size(f.z(24f), f.z(4f)),
        cornerRadius = CornerRadius(f.z(2f), f.z(2f))
    )
    label(measurer, "Settings", f.x(28f), f.y(25f), f.z(8.4f), PearlSecondary, mono = false, weight = FontWeight.SemiBold)
    drawLine(
        color = PearlWhite.copy(alpha = 0.10f),
        start = Offset(f.x(28f), f.y(40f)),
        end = Offset(f.x(122f), f.y(40f)),
        strokeWidth = f.z(0.8f)
    )
    label(measurer, "Developer options", f.x(28f), f.y(47f), f.z(7.2f), PearlWhite.copy(alpha = 0.86f), mono = false)
    label(measurer, ">", f.x(122f), f.y(47f), f.z(7f), PearlSecondary, alignRight = true)
    drawRoundRect(
        color = Accent.copy(alpha = 0.16f),
        topLeft = Offset(f.x(22f), f.y(62f)),
        size = Size(f.z(106f), f.z(22f)),
        cornerRadius = CornerRadius(f.z(6f), f.z(6f))
    )
    drawRoundRect(
        color = Accent.copy(alpha = 0.45f),
        topLeft = Offset(f.x(22f), f.y(62f)),
        size = Size(f.z(106f), f.z(22f)),
        cornerRadius = CornerRadius(f.z(6f), f.z(6f)),
        style = Stroke(f.z(0.7f))
    )
    label(measurer, "Wireless debugging", f.x(28f), f.y(69f), f.z(7.2f), PearlWhite, mono = false, weight = FontWeight.SemiBold)
    drawRoundRect(
        color = Accent,
        topLeft = Offset(f.x(103f), f.y(68f)),
        size = Size(f.z(18f), f.z(9.5f)),
        cornerRadius = CornerRadius(f.z(4.75f), f.z(4.75f))
    )
    drawCircle(color = PearlWhite, radius = f.z(3.2f), center = Offset(f.x(116f), f.y(72.75f)))
    label(measurer, "Pair device with pairing code", f.x(28f), f.y(92f), f.z(6.8f), PearlWhite.copy(alpha = 0.9f), mono = false)
    val digits = "428913"
    for (index in digits.indices) {
        val boxX = 28f + index * 16f
        drawRoundRect(
            color = Color(0xFF141417),
            topLeft = Offset(f.x(boxX), f.y(106f)),
            size = Size(f.z(13f), f.z(15f)),
            cornerRadius = CornerRadius(f.z(3f), f.z(3f))
        )
        drawRoundRect(
            color = if (index == digits.lastIndex) Accent.copy(alpha = 0.85f) else PearlWhite.copy(alpha = 0.22f),
            topLeft = Offset(f.x(boxX), f.y(106f)),
            size = Size(f.z(13f), f.z(15f)),
            cornerRadius = CornerRadius(f.z(3f), f.z(3f)),
            style = Stroke(f.z(0.7f))
        )
        label(
            measurer,
            digits[index].toString(),
            f.x(boxX + 6.5f),
            f.y(109.6f),
            f.z(7.2f),
            PearlWhite,
            weight = FontWeight.SemiBold,
            alignCenter = true
        )
    }
    label(measurer, "6-DIGIT CODE", f.x(28f), f.y(127f), f.z(5.4f), PearlSecondary, spacing = f.z(0.6f))
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.28f),
        topLeft = Offset(f.x(60f), f.y(188f)),
        size = Size(f.z(30f), f.z(2.4f)),
        cornerRadius = CornerRadius(f.z(1.2f), f.z(1.2f))
    )
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(162f), f.y(14f)),
        size = Size(f.z(164f), f.z(58f)),
        cornerRadius = CornerRadius(f.z(10f), f.z(10f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.16f),
        topLeft = Offset(f.x(162f), f.y(14f)),
        size = Size(f.z(164f), f.z(58f)),
        cornerRadius = CornerRadius(f.z(10f), f.z(10f)),
        style = Stroke(f.z(0.8f))
    )
    drawRoundRect(
        color = Accent,
        topLeft = Offset(f.x(174f), f.y(25f)),
        size = Size(f.z(12f), f.z(12f)),
        cornerRadius = CornerRadius(f.z(3f), f.z(3f))
    )
    label(measurer, "Z", f.x(180f), f.y(27f), f.z(7f), PearlWhite, weight = FontWeight.Bold, alignCenter = true)
    label(measurer, "GAMEZ", f.x(192f), f.y(24f), f.z(7.4f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.7f))
    label(
        measurer,
        "PAIRING CODE",
        f.x(314f),
        f.y(25f),
        f.z(5.8f),
        AccentLight,
        weight = FontWeight.SemiBold,
        spacing = f.z(0.6f),
        alignRight = true
    )
    label(measurer, "Enter the 6-digit code shown on screen", f.x(174f), f.y(40f), f.z(6.2f), PearlSecondary, mono = false)
    drawRoundRect(
        color = ObsidianVoid,
        topLeft = Offset(f.x(174f), f.y(50f)),
        size = Size(f.z(138f), f.z(14f)),
        cornerRadius = CornerRadius(f.z(4f), f.z(4f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.16f),
        topLeft = Offset(f.x(174f), f.y(50f)),
        size = Size(f.z(138f), f.z(14f)),
        cornerRadius = CornerRadius(f.z(4f), f.z(4f)),
        style = Stroke(f.z(0.6f))
    )
    label(measurer, "428913", f.x(181f), f.y(52.2f), f.z(7.2f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(1.4f))
    drawLine(
        color = AccentLight,
        start = Offset(f.x(220f), f.y(53f)),
        end = Offset(f.x(220f), f.y(61f)),
        strokeWidth = f.z(1f),
        cap = StrokeCap.Round
    )
    val linkColor = AccentLight.copy(alpha = 0.8f)
    drawLine(linkColor, Offset(f.x(136f), f.y(112f)), Offset(f.x(149f), f.y(112f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    drawLine(linkColor, Offset(f.x(149f), f.y(112f)), Offset(f.x(149f), f.y(57f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    drawLine(linkColor, Offset(f.x(149f), f.y(57f)), Offset(f.x(160f), f.y(57f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    arrowHead(f.x(162f), f.y(57f), 1f, 0f, linkColor, f.z(1.1f), f.z(5f))
    val arrowColor = PearlSecondary.copy(alpha = 0.55f)
    drawLine(arrowColor, Offset(f.x(244f), f.y(72f)), Offset(f.x(244f), f.y(147f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    arrowHead(f.x(244f), f.y(150f), 0f, 1f, arrowColor, f.z(1.1f), f.z(5f))
    label(measurer, "PAIR ONCE", f.x(251f), f.y(108f), f.z(6f), PearlSecondary, spacing = f.z(0.8f))
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(164f), f.y(150f)),
        size = Size(f.z(160f), f.z(28f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = Accent.copy(alpha = 0.55f),
        topLeft = Offset(f.x(164f), f.y(150f)),
        size = Size(f.z(160f), f.z(28f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(1f))
    )
    drawCircle(color = StatusLive, radius = f.z(3.4f), center = Offset(f.x(181f), f.y(164f)))
    label(measurer, "UID 2000 ACTIVE", f.x(191f), f.y(159f), f.z(8.6f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.9f))
}

private fun DrawScope.drawStepTwo(measurer: TextMeasurer) {
    val f = SchematicFrame.of(this, 340f, 208f)
    label(
        measurer,
        "GPU MOTION VECTORS",
        f.x(170f),
        f.y(4f),
        f.z(6.2f),
        PearlSecondary,
        weight = FontWeight.SemiBold,
        spacing = f.z(1.1f),
        alignCenter = true
    )
    val vectorColor = AccentLight
    arrow(f.x(142f), f.y(21f), f.x(158f), f.y(17.5f), vectorColor, f.z(0.9f), f.z(3.2f))
    arrow(f.x(164f), f.y(23f), f.x(180f), f.y(19.5f), vectorColor, f.z(0.9f), f.z(3.2f))
    arrow(f.x(186f), f.y(21f), f.x(202f), f.y(17.5f), vectorColor, f.z(0.9f), f.z(3.2f))
    val frameSpecs = listOf(10f to "FRAME N-1", 254f to "FRAME N")
    for ((x0, title) in frameSpecs) {
        drawRoundRect(
            color = GlassRaised,
            topLeft = Offset(f.x(x0), f.y(28f)),
            size = Size(f.z(76f), f.z(54f)),
            cornerRadius = CornerRadius(f.z(10f), f.z(10f))
        )
        drawRoundRect(
            color = PearlWhite.copy(alpha = 0.30f),
            topLeft = Offset(f.x(x0), f.y(28f)),
            size = Size(f.z(76f), f.z(54f)),
            cornerRadius = CornerRadius(f.z(10f), f.z(10f)),
            style = Stroke(f.z(1f))
        )
        label(measurer, title, f.x(x0 + 11f), f.y(39f), f.z(7.4f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.5f))
        drawLine(
            color = PearlWhite.copy(alpha = 0.18f),
            start = Offset(f.x(x0 + 11f), f.y(54f)),
            end = Offset(f.x(x0 + 65f), f.y(54f)),
            strokeWidth = f.z(0.8f)
        )
        drawLine(
            color = PearlWhite.copy(alpha = 0.24f),
            start = Offset(f.x(x0 + 14f), f.y(62f)),
            end = Offset(f.x(x0 + 44f), f.y(62f)),
            strokeWidth = f.z(2.2f),
            cap = StrokeCap.Round
        )
        drawLine(
            color = PearlWhite.copy(alpha = 0.12f),
            start = Offset(f.x(x0 + 22f), f.y(70f)),
            end = Offset(f.x(x0 + 56f), f.y(70f)),
            strokeWidth = f.z(2.2f),
            cap = StrokeCap.Round
        )
        arrow(f.x(x0 + 48f), f.y(73f), f.x(x0 + 64f), f.y(65f), AccentLight.copy(alpha = 0.9f), f.z(1f), f.z(3.4f))
    }
    drawRoundRect(
        color = Accent.copy(alpha = 0.14f),
        topLeft = Offset(f.x(118f), f.y(84f)),
        size = Size(f.z(104f), f.z(62f)),
        cornerRadius = CornerRadius(f.z(12f), f.z(12f))
    )
    drawRoundRect(
        color = Accent,
        topLeft = Offset(f.x(118f), f.y(84f)),
        size = Size(f.z(104f), f.z(62f)),
        cornerRadius = CornerRadius(f.z(12f), f.z(12f)),
        style = Stroke(f.z(1.2f))
    )
    label(measurer, "SYNTHESIZED", f.x(170f), f.y(96f), f.z(7.8f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.8f), alignCenter = true)
    label(measurer, "INTERMEDIATE FRAME", f.x(170f), f.y(110f), f.z(6f), AccentLight, spacing = f.z(0.5f), alignCenter = true)
    label(measurer, "Z-FG", f.x(170f), f.y(126f), f.z(6.6f), PearlWhite.copy(alpha = 0.65f), weight = FontWeight.SemiBold, spacing = f.z(1.2f), alignCenter = true)
    val wire = PearlWhite.copy(alpha = 0.45f)
    drawLine(wire, Offset(f.x(86f), f.y(55f)), Offset(f.x(100f), f.y(55f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    drawLine(wire, Offset(f.x(100f), f.y(55f)), Offset(f.x(100f), f.y(115f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    drawLine(wire, Offset(f.x(100f), f.y(115f)), Offset(f.x(115f), f.y(115f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    arrowHead(f.x(118f), f.y(115f), 1f, 0f, wire, f.z(1.1f), f.z(5f))
    drawLine(wire, Offset(f.x(254f), f.y(55f)), Offset(f.x(240f), f.y(55f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    drawLine(wire, Offset(f.x(240f), f.y(55f)), Offset(f.x(240f), f.y(115f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    drawLine(wire, Offset(f.x(240f), f.y(115f)), Offset(f.x(225f), f.y(115f)), strokeWidth = f.z(1.1f), cap = StrokeCap.Round)
    arrowHead(f.x(222f), f.y(115f), -1f, 0f, wire, f.z(1.1f), f.z(5f))
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(42f), f.y(164f)),
        size = Size(f.z(114f), f.z(28f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = Accent.copy(alpha = 0.7f),
        topLeft = Offset(f.x(42f), f.y(164f)),
        size = Size(f.z(114f), f.z(28f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(1f))
    )
    label(measurer, "30 → 90 FPS", f.x(99f), f.y(173f), f.z(8.4f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.4f), alignCenter = true)
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(184f), f.y(164f)),
        size = Size(f.z(114f), f.z(28f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = Accent.copy(alpha = 0.7f),
        topLeft = Offset(f.x(184f), f.y(164f)),
        size = Size(f.z(114f), f.z(28f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(1f))
    )
    label(measurer, "60 → 120 FPS", f.x(241f), f.y(173f), f.z(8.4f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.4f), alignCenter = true)
    label(
        measurer,
        "ZERO GAME-FILE MODIFICATION",
        f.x(170f),
        f.y(198f),
        f.z(6f),
        PearlSecondary,
        weight = FontWeight.SemiBold,
        spacing = f.z(1.2f),
        alignCenter = true
    )
}

private fun DrawScope.drawStepThree(measurer: TextMeasurer) {
    val f = SchematicFrame.of(this, 340f, 208f)
    drawRoundRect(
        color = Color(0xFF101013),
        topLeft = Offset(f.x(14f), f.y(20f)),
        size = Size(f.z(312f), f.z(150f)),
        cornerRadius = CornerRadius(f.z(18f), f.z(18f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.45f),
        topLeft = Offset(f.x(14f), f.y(20f)),
        size = Size(f.z(312f), f.z(150f)),
        cornerRadius = CornerRadius(f.z(18f), f.z(18f)),
        style = Stroke(f.z(1.3f))
    )
    drawCircle(color = PearlWhite.copy(alpha = 0.18f), radius = f.z(2.2f), center = Offset(f.x(308f), f.y(34f)))
    label(measurer, "IN GAME · 2400×1080", f.x(28f), f.y(32f), f.z(6.2f), PearlSecondary, spacing = f.z(0.5f))
    val scene = PearlWhite.copy(alpha = 0.13f)
    drawCircle(scene, f.z(20f), Offset(f.x(112f), f.y(92f)), style = Stroke(f.z(1f)))
    drawLine(scene, Offset(f.x(86f), f.y(92f)), Offset(f.x(138f), f.y(92f)), strokeWidth = f.z(1f), cap = StrokeCap.Round)
    drawLine(scene, Offset(f.x(112f), f.y(66f)), Offset(f.x(112f), f.y(118f)), strokeWidth = f.z(1f), cap = StrokeCap.Round)
    drawCircle(scene, f.z(1.6f), Offset(f.x(112f), f.y(92f)))
    drawLine(PearlWhite.copy(alpha = 0.07f), Offset(f.x(30f), f.y(114f)), Offset(f.x(310f), f.y(114f)), strokeWidth = f.z(0.8f))
    drawLine(PearlWhite.copy(alpha = 0.06f), Offset(f.x(30f), f.y(132f)), Offset(f.x(310f), f.y(132f)), strokeWidth = f.z(0.8f))
    drawRoundRect(
        color = Color(0xFF0C0C0E),
        topLeft = Offset(f.x(134f), f.y(38f)),
        size = Size(f.z(70f), f.z(22f)),
        cornerRadius = CornerRadius(f.z(11f), f.z(11f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.22f),
        topLeft = Offset(f.x(134f), f.y(38f)),
        size = Size(f.z(70f), f.z(22f)),
        cornerRadius = CornerRadius(f.z(11f), f.z(11f)),
        style = Stroke(f.z(0.8f))
    )
    drawCircle(PearlSecondary, f.z(1.2f), Offset(f.x(143f), f.y(46f)))
    drawCircle(PearlSecondary, f.z(1.2f), Offset(f.x(143f), f.y(52f)))
    label(measurer, "87 FPS", f.x(172f), f.y(43.6f), f.z(8f), PearlWhite, weight = FontWeight.SemiBold, alignCenter = true)
    label(measurer, "DRAG HUD", f.x(169f), f.y(64f), f.z(5.4f), PearlSecondary, weight = FontWeight.SemiBold, spacing = f.z(0.8f), alignCenter = true)
    drawRoundRect(
        color = Accent,
        topLeft = Offset(f.x(313f), f.y(82f)),
        size = Size(f.z(9f), f.z(50f)),
        cornerRadius = CornerRadius(f.z(4.5f), f.z(4.5f))
    )
    drawLine(
        color = PearlWhite.copy(alpha = 0.6f),
        start = Offset(f.x(317.5f), f.y(91f)),
        end = Offset(f.x(317.5f), f.y(123f)),
        strokeWidth = f.z(1.3f),
        cap = StrokeCap.Round
    )
    label(measurer, "EDGE BEACON", f.x(300f), f.y(52f), f.z(7f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.6f), alignRight = true)
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(56f), f.y(128f)),
        size = Size(f.z(196f), f.z(38f)),
        cornerRadius = CornerRadius(f.z(12f), f.z(12f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.20f),
        topLeft = Offset(f.x(56f), f.y(128f)),
        size = Size(f.z(196f), f.z(38f)),
        cornerRadius = CornerRadius(f.z(12f), f.z(12f)),
        style = Stroke(f.z(0.8f))
    )
    drawRoundRect(
        color = Accent.copy(alpha = 0.22f),
        topLeft = Offset(f.x(60f), f.y(132f)),
        size = Size(f.z(41f), f.z(30f)),
        cornerRadius = CornerRadius(f.z(9f), f.z(9f))
    )
    drawRoundRect(
        color = Accent,
        topLeft = Offset(f.x(60f), f.y(132f)),
        size = Size(f.z(41f), f.z(30f)),
        cornerRadius = CornerRadius(f.z(9f), f.z(9f)),
        style = Stroke(f.z(0.7f))
    )
    label(measurer, "Z-FG", f.x(80.5f), f.y(141.5f), f.z(7f), PearlWhite, weight = FontWeight.SemiBold, alignCenter = true)
    label(measurer, "Metrics", f.x(129.5f), f.y(141.5f), f.z(6.8f), PearlSecondary, mono = false, alignCenter = true)
    label(measurer, "Boost", f.x(178.5f), f.y(141.5f), f.z(6.8f), PearlSecondary, mono = false, alignCenter = true)
    label(measurer, "Aim", f.x(227.5f), f.y(141.5f), f.z(6.8f), PearlSecondary, mono = false, alignCenter = true)
    label(
        measurer,
        "TAP / SWIPE IN TO OPEN · DRAG VERTICALLY TO REPOSITION",
        f.x(170f),
        f.y(180f),
        f.z(6f),
        PearlSecondary,
        weight = FontWeight.SemiBold,
        spacing = f.z(0.7f),
        alignCenter = true
    )
    label(
        measurer,
        "4-TAB COMMAND DOCK · Z-FG / METRICS / BOOST / AIM",
        f.x(170f),
        f.y(192f),
        f.z(5.8f),
        AccentLight,
        weight = FontWeight.SemiBold,
        spacing = f.z(0.6f),
        alignCenter = true
    )
}

private fun DrawScope.drawStepFour(measurer: TextMeasurer) {
    val f = SchematicFrame.of(this, 340f, 208f)
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(12f), f.y(14f)),
        size = Size(f.z(128f), f.z(62f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.24f),
        topLeft = Offset(f.x(12f), f.y(14f)),
        size = Size(f.z(128f), f.z(62f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(0.9f))
    )
    label(measurer, "IN GAME", f.x(26f), f.y(26f), f.z(8f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.7f))
    drawCircle(color = StatusLive, radius = f.z(3f), center = Offset(f.x(29.5f), f.y(56f)))
    label(measurer, "ACTIVE", f.x(38f), f.y(50f), f.z(7.4f), StatusLive, weight = FontWeight.SemiBold, spacing = f.z(0.9f))
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(200f), f.y(14f)),
        size = Size(f.z(128f), f.z(62f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = Accent.copy(alpha = 0.6f),
        topLeft = Offset(f.x(200f), f.y(14f)),
        size = Size(f.z(128f), f.z(62f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(0.9f))
    )
    label(measurer, "SWIPE HOME / SHADE", f.x(214f), f.y(26f), f.z(6.8f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.4f))
    label(measurer, "0% GPU · PAUSED", f.x(214f), f.y(50f), f.z(7.6f), AccentLight, weight = FontWeight.SemiBold, spacing = f.z(0.5f))
    val arrowColor = PearlSecondary.copy(alpha = 0.8f)
    drawLine(arrowColor, Offset(f.x(148f), f.y(45f)), Offset(f.x(192f), f.y(45f)), strokeWidth = f.z(1.2f), cap = StrokeCap.Round)
    arrowHead(f.x(144f), f.y(45f), -1f, 0f, arrowColor, f.z(1.2f), f.z(5f))
    arrowHead(f.x(196f), f.y(45f), 1f, 0f, arrowColor, f.z(1.2f), f.z(5f))
    label(
        measurer,
        "AUTO-PAUSE · AUTO-RESUME",
        f.x(170f),
        f.y(88f),
        f.z(6.2f),
        PearlSecondary,
        weight = FontWeight.SemiBold,
        spacing = f.z(0.9f),
        alignCenter = true
    )
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(12f), f.y(108f)),
        size = Size(f.z(176f), f.z(82f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.18f),
        topLeft = Offset(f.x(12f), f.y(108f)),
        size = Size(f.z(176f), f.z(82f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(0.9f))
    )
    drawRoundRect(
        color = Color(0xFF0C0C0E),
        topLeft = Offset(f.x(24f), f.y(124f)),
        size = Size(f.z(36f), f.z(36f)),
        cornerRadius = CornerRadius(f.z(9f), f.z(9f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.45f),
        topLeft = Offset(f.x(24f), f.y(124f)),
        size = Size(f.z(36f), f.z(36f)),
        cornerRadius = CornerRadius(f.z(9f), f.z(9f)),
        style = Stroke(f.z(1f))
    )
    drawCircle(PearlWhite.copy(alpha = 0.65f), f.z(7.5f), Offset(f.x(42f), f.y(142f)), style = Stroke(f.z(1.1f)))
    drawLine(AccentLight, Offset(f.x(42f), f.y(142f)), Offset(f.x(47f), f.y(137f)), strokeWidth = f.z(1.2f), cap = StrokeCap.Round)
    drawCircle(Accent, f.z(2f), Offset(f.x(42f), f.y(142f)))
    label(measurer, "PRIVATE VAULT", f.x(70f), f.y(124f), f.z(7.4f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.5f))
    label(measurer, "Hidden games stay hidden", f.x(70f), f.y(139f), f.z(6.2f), PearlSecondary, mono = false)
    drawRoundRect(
        color = Accent.copy(alpha = 0.18f),
        topLeft = Offset(f.x(70f), f.y(154f)),
        size = Size(f.z(58f), f.z(16f)),
        cornerRadius = CornerRadius(f.z(8f), f.z(8f))
    )
    drawRoundRect(
        color = Accent.copy(alpha = 0.5f),
        topLeft = Offset(f.x(70f), f.y(154f)),
        size = Size(f.z(58f), f.z(16f)),
        cornerRadius = CornerRadius(f.z(8f), f.z(8f)),
        style = Stroke(f.z(0.6f))
    )
    label(measurer, "3 HIDDEN", f.x(99f), f.y(158.2f), f.z(6f), AccentLight, weight = FontWeight.SemiBold, spacing = f.z(0.8f), alignCenter = true)
    drawRoundRect(
        color = GlassRaised,
        topLeft = Offset(f.x(200f), f.y(108f)),
        size = Size(f.z(128f), f.z(82f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f))
    )
    drawRoundRect(
        color = PearlWhite.copy(alpha = 0.18f),
        topLeft = Offset(f.x(200f), f.y(108f)),
        size = Size(f.z(128f), f.z(82f)),
        cornerRadius = CornerRadius(f.z(14f), f.z(14f)),
        style = Stroke(f.z(0.9f))
    )
    drawRoundRect(
        color = Accent,
        topLeft = Offset(f.x(212f), f.y(124f)),
        size = Size(f.z(104f), f.z(28f)),
        cornerRadius = CornerRadius(f.z(9f), f.z(9f))
    )
    label(measurer, "RESTORE ALL", f.x(264f), f.y(133f), f.z(7.2f), PearlWhite, weight = FontWeight.SemiBold, spacing = f.z(0.9f), alignCenter = true)
    label(measurer, "ONE-TAP RESTORE", f.x(264f), f.y(162f), f.z(5.8f), PearlSecondary, weight = FontWeight.SemiBold, spacing = f.z(0.8f), alignCenter = true)
    label(
        measurer,
        "FOCUS SHIELD · REFRESH-RATE LOCK · PER-GAME PROFILES",
        f.x(170f),
        f.y(198f),
        f.z(5.8f),
        PearlSecondary,
        weight = FontWeight.SemiBold,
        spacing = f.z(0.8f),
        alignCenter = true
    )
}
