package dev.obsidian.frameforge.ui.dashboard

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.overlay.HudModel
import dev.obsidian.frameforge.overlay.SessionRecord
import dev.obsidian.frameforge.ui.components.MicroHeader
import dev.obsidian.frameforge.ui.components.ObsidianGlassCard
import dev.obsidian.frameforge.ui.components.PrecisionDivider
import dev.obsidian.frameforge.ui.components.pressable
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.CrispWhite
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.RaisedBlack
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

fun formatDuration(durationMs: Long): String {
    val totalSeconds = (durationMs / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60
    val seconds = totalSeconds % 60
    return "%d:%02d".format(minutes, seconds)
}

fun formatSessionStats(record: SessionRecord): String {
    val temp = if (record.peakTempC >= 0f) "${record.peakTempC.roundToInt()}°C" else "--"
    val powerPeak = if (record.peakPowerW >= 0f) HudModel.formatPower(record.peakPowerW) else "--"
    val powerAvg = if (record.avgPowerW >= 0f) HudModel.formatPower(record.avgPowerW) else "--"
    return String.format(
        Locale.US,
        "PEAK %s · PWR %s AVG / %s PEAK · BAT %s · %s",
        temp,
        powerAvg,
        powerPeak,
        if (record.batteryUsedPct > 0) "-${record.batteryUsedPct}%" else "0%",
        record.modeLabel
    )
}

fun formatSessionSummary(record: SessionRecord): String {
    val temp = if (record.peakTempC >= 0f) "${record.peakTempC.roundToInt()}°C" else "--"
    val powerAvg = if (record.avgPowerW >= 0f) HudModel.formatPower(record.avgPowerW) else "--"
    return String.format(
        Locale.US,
        "PEAK %s · %s AVG · %s · %s",
        temp,
        powerAvg,
        formatDuration(record.durationMs),
        record.gameLabel.ifBlank { record.packageName }.uppercase()
    )
}

@Composable
fun LatestSessionCard(
    record: SessionRecord?,
    modifier: Modifier = Modifier,
    onOpen: (() -> Unit)? = null
) {
    if (record == null) {
        return
    }
    Column(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (onOpen != null) {
                    Modifier.pressable(scaleDown = 0.995f) { onOpen() }
                } else {
                    Modifier
                }
            )
    ) {
        PrecisionDivider()
        Spacer(Modifier.height(14.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            MicroHeader("LAST SESSION")
            Text(
                text = if (onOpen != null) "HISTORY ›" else record.modeLabel,
                color = if (onOpen != null) AccentLight else PearlSecondary,
                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
            )
        }
        Spacer(Modifier.height(6.dp))
        Row(verticalAlignment = Alignment.Bottom) {
            Text(
                text = "${record.avgFps.roundToInt()}",
                color = CrispWhite,
                style = NumericStyle.copy(fontSize = 40.sp, fontWeight = FontWeight.Bold)
            )
            Spacer(Modifier.width(6.dp))
            Text(
                text = "AVG FPS",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 10.sp),
                modifier = Modifier.padding(bottom = 7.dp)
            )
            Spacer(Modifier.width(20.dp))
            Text(
                text = "${record.low1Fps.roundToInt()}",
                color = CrispWhite.copy(alpha = 0.86f),
                style = NumericStyle.copy(fontSize = 22.sp, fontWeight = FontWeight.Bold),
                modifier = Modifier.padding(bottom = 4.dp)
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = "1%L",
                color = PearlSecondary,
                style = NumericStyle.copy(fontSize = 10.sp),
                modifier = Modifier.padding(bottom = 6.dp)
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = formatSessionSummary(record),
            color = PearlSecondary,
            style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            lineHeight = 14.sp
        )
        Spacer(Modifier.height(14.dp))
        PrecisionDivider()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SessionHistorySheet(
    sessions: List<SessionRecord>,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val formatter = SimpleDateFormat("MMM d · HH:mm", Locale.US)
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
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            MicroHeader("SESSION HISTORY")
            Text(
                text = "Recent sessions",
                color = CrispWhite,
                fontWeight = FontWeight.SemiBold,
                fontSize = 23.sp,
                letterSpacing = (-0.3).sp
            )
            if (sessions.isEmpty()) {
                Text(
                    text = "No sessions recorded yet · play for 30 s or more with the engine active",
                    color = PearlSecondary,
                    fontSize = 12.sp
                )
            }
            sessions.forEach { record ->
                ObsidianGlassCard(
                    radius = 14.dp,
                    contentPadding = PaddingValues(14.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = record.gameLabel.ifBlank { record.packageName }.uppercase(),
                            color = CrispWhite,
                            style = NumericStyle.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                        )
                        Text(
                            text = formatter.format(Date(record.startedAt)),
                            color = PearlSecondary,
                            style = NumericStyle.copy(fontSize = 9.sp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(
                            text = "${record.avgFps.roundToInt()}",
                            color = CrispWhite,
                            style = NumericStyle.copy(fontSize = 26.sp, fontWeight = FontWeight.Bold)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "AVG FPS",
                            color = PearlSecondary,
                            style = NumericStyle.copy(fontSize = 9.sp),
                            modifier = Modifier.padding(bottom = 4.dp)
                        )
                        Spacer(Modifier.width(12.dp))
                        Text(
                            text = "${record.low1Fps.roundToInt()}",
                            color = CrispWhite.copy(alpha = 0.86f),
                            style = NumericStyle.copy(fontSize = 16.sp, fontWeight = FontWeight.Bold),
                            modifier = Modifier.padding(bottom = 2.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = "1%L",
                            color = PearlSecondary,
                            style = NumericStyle.copy(fontSize = 9.sp),
                            modifier = Modifier.padding(bottom = 3.dp)
                        )
                        Spacer(Modifier.weight(1f))
                        Text(
                            text = formatDuration(record.durationMs),
                            color = CrispWhite.copy(alpha = 0.76f),
                            style = NumericStyle.copy(fontSize = 12.sp)
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        text = formatSessionStats(record),
                        color = PearlSecondary,
                        style = NumericStyle.copy(fontSize = 9.sp),
                        lineHeight = 14.sp
                    )
                }
            }
        }
    }
}
