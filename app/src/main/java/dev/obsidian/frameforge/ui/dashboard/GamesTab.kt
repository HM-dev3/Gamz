package dev.obsidian.frameforge.ui.dashboard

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.data.GameProfile
import dev.obsidian.frameforge.data.LibraryApp
import dev.obsidian.frameforge.overlay.SessionRecord
import dev.obsidian.frameforge.overlay.formatMultiplier
import dev.obsidian.frameforge.ui.components.CachedAppIcon
import dev.obsidian.frameforge.ui.components.LineIcons
import dev.obsidian.frameforge.ui.components.LiquidGlassPill
import dev.obsidian.frameforge.ui.components.MicroHeader
import dev.obsidian.frameforge.ui.components.PrecisionDivider
import dev.obsidian.frameforge.ui.components.pressable
import dev.obsidian.frameforge.ui.components.primaryPill
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentInk
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.NumericStyle
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import kotlin.math.abs

@Composable
fun GamesTab(
    games: List<LibraryApp>,
    loading: Boolean,
    hiddenCount: Int,
    latestSession: SessionRecord?,
    profiles: Map<String, GameProfile>,
    message: String,
    engineConnected: Boolean,
    onOpenEngine: () -> Unit,
    onLaunch: (LibraryApp) -> Unit,
    onOpenProfile: (LibraryApp) -> Unit,
    onOpenAdd: () -> Unit,
    onRestoreHidden: () -> Unit,
    onOpenHistory: () -> Unit
) {
    val tick = rememberHapticTick()
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 6.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        MicroHeader("GAMES")
                        Text(
                            text = "Library",
                            color = PearlWhite,
                            fontWeight = FontWeight.SemiBold,
                            fontSize = 23.sp,
                            letterSpacing = (-0.3).sp
                        )
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (hiddenCount > 0) {
                            Text(
                                text = "Restore $hiddenCount",
                                color = AccentLight,
                                style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold),
                                modifier = Modifier
                                    .pressable(scaleDown = 0.96f) {
                                        tick()
                                        onRestoreHidden()
                                    }
                                    .padding(horizontal = 6.dp, vertical = 8.dp)
                            )
                        }
                        LiquidGlassPill(
                            text = "+ Add",
                            selected = true,
                            fontSize = 11.sp,
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 9.dp),
                            onClick = {
                                tick()
                                onOpenAdd()
                            }
                        )
                    }
                }
                if (message.isNotBlank()) {
                    GamesNoticeCard(
                        message = message,
                        showActivate = !engineConnected,
                        onActivate = {
                            tick()
                            onOpenEngine()
                        }
                    )
                }
                if (latestSession != null) {
                    LatestSessionCard(record = latestSession, onOpen = onOpenHistory)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    MicroHeader("TITLES")
                    Text(
                        text = "${games.size} in library",
                        color = PearlSecondary,
                        style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    )
                }
                PrecisionDivider()
            }
        }
        if (!loading && games.isEmpty()) {
            item {
                Text(
                    text = "Library is empty · tap + Add to pick games and apps",
                    color = PearlSecondary,
                    fontSize = 12.sp,
                    modifier = Modifier.padding(vertical = 20.dp)
                )
            }
        }
        items(games, key = { it.packageName }) { game ->
            GameRow(
                game = game,
                profile = profiles[game.packageName],
                onLaunch = {
                    tick()
                    onLaunch(game)
                },
                onProfile = {
                    tick()
                    onOpenProfile(game)
                }
            )
        }
        item { Spacer(Modifier.height(24.dp)) }
    }
}

@Composable
private fun GamesNoticeCard(
    message: String,
    showActivate: Boolean,
    onActivate: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFF141417))
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(2.dp)
                .height(28.dp)
                .background(Accent)
        )
        Text(
            text = message,
            color = PearlWhite,
            fontSize = 12.sp,
            modifier = Modifier.weight(1f)
        )
        if (showActivate) {
            LiquidGlassPill(
                text = "Activate",
                selected = true,
                fontSize = 11.sp,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 7.dp),
                onClick = onActivate
            )
        }
    }
}

@Composable
private fun GameRow(
    game: LibraryApp,
    profile: GameProfile?,
    onLaunch: () -> Unit,
    onProfile: () -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            CachedAppIcon(packageName = game.packageName, versionCode = game.versionCode, label = game.label, size = 44.dp)
            Spacer(Modifier.width(13.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = game.label,
                    color = PearlWhite,
                    fontSize = 16.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = profileChipLine(profile, game.hidden),
                    color = PearlSecondary,
                    style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.Medium),
                    maxLines = 1
                )
            }
            Spacer(Modifier.width(8.dp))
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(Color(0xFF101116))
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = onProfile
                    ),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = LineIcons.Settings,
                    contentDescription = "Profile",
                    tint = PearlSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(Modifier.width(6.dp))
            Box(
                modifier = Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(11.dp))
                    .primaryPill()
                    .pressable(onClick = onLaunch)
                    .padding(horizontal = 15.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = "LAUNCH",
                    color = AccentInk,
                    style = NumericStyle.copy(fontSize = 10.sp, fontWeight = FontWeight.SemiBold)
                )
            }
        }
        PrecisionDivider(color = androidx.compose.ui.graphics.Color(0xFF18181D))
    }
}

private fun profileChipLine(profile: GameProfile?, hidden: Boolean): String {
    val parts = ArrayList<String>()
    if (profile != null) {
        parts += profileMultiplierLabel(profile)
        if (profile.refreshRateLock.hz > 0) {
            parts += "${profile.refreshRateLock.hz}Hz"
        }
        if (profile.hdrEnabled) {
            parts += "HDR"
        }
        if (profile.focus.anyEnabled) {
            parts += "Focus"
        }
    } else {
        parts += "Global"
    }
    if (hidden) {
        parts += "Hidden"
    }
    return parts.joinToString("  ·  ")
}

private fun profileMultiplierLabel(profile: GameProfile): String = when {
    profile.multiplier <= 1.001f -> "OFF"
    profile.customMultiplier -> formatMultiplier(profile.multiplier)
    abs(profile.multiplier - 2f) <= 0.01f -> "2×"
    abs(profile.multiplier - 3f) <= 0.01f -> "3×"
    else -> formatMultiplier(profile.multiplier)
}
