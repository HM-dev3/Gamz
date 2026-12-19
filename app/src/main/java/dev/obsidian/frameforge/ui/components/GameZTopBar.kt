package dev.obsidian.frameforge.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.R
import dev.obsidian.frameforge.privileged.PrivilegedEngineState
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import dev.obsidian.frameforge.ui.theme.StatusLive

@Composable
fun GameZTopBar(
    engineState: PrivilegedEngineState,
    modifier: Modifier = Modifier,
    onOpenEngine: () -> Unit,
    onOpenGuide: () -> Unit = {},
    onOpenSettings: () -> Unit = {}
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .statusBarsPadding()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Image(
                painter = painterResource(R.drawable.gamez_logo),
                contentDescription = null,
                modifier = Modifier.size(24.dp)
            )
            Spacer(Modifier.width(9.dp))
            Text(
                text = "GameZ",
                color = PearlWhite,
                fontWeight = FontWeight.SemiBold,
                fontSize = 18.sp,
                letterSpacing = (-0.2).sp
            )
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .matteSurface(radius = 4.dp, fill = GlassRaised, hairline = true, hairlineWidth = 0.75.dp)
                    .padding(horizontal = 6.dp, vertical = 3.dp)
            ) {
                Text(
                    text = "BETA",
                    color = PearlSecondary,
                    fontSize = 8.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.1.sp,
                    lineHeight = 9.sp
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            GuideAction(label = "?") { onOpenGuide() }
            GuideAction { onOpenSettings() }
            Spacer(Modifier.width(6.dp))
            EngineStatusPill(state = engineState, onClick = onOpenEngine)
        }
    }
}

@Composable
private fun GuideAction(
    label: String? = null,
    onClick: () -> Unit
) {
    val tick = rememberHapticTick()
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .pressable(scaleDown = 0.9f) {
                tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        if (label != null) {
            Text(
                text = label,
                color = PearlWhite.copy(alpha = 0.82f),
                fontSize = 17.sp,
                fontWeight = FontWeight.Medium,
                lineHeight = 17.sp
            )
        } else {
            Icon(
                imageVector = LineIcons.Settings,
                contentDescription = "Settings",
                tint = PearlWhite.copy(alpha = 0.78f),
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
fun EngineStatusPill(
    state: PrivilegedEngineState,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val tick = rememberHapticTick()
    val label = when {
        state.connected -> "Active"
        state.busy -> "Connecting"
        else -> "Connect"
    }
    Row(
        modifier = modifier
            .pressable(scaleDown = 0.96f) {
                tick()
                onClick()
            }
            .padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (state.connected) StatusLive else Color(0xFF4E4E56))
        )
        Spacer(Modifier.width(7.dp))
        Text(
            text = label,
            color = PearlSecondary,
            style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
            maxLines = 1
        )
    }
}
