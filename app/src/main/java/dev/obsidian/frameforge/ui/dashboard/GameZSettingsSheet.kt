package dev.obsidian.frameforge.ui.dashboard

import android.util.Log
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.FrameForgeApp
import dev.obsidian.frameforge.data.CommunityLinks
import dev.obsidian.frameforge.data.DeviceReport
import dev.obsidian.frameforge.ui.components.LineIcons
import dev.obsidian.frameforge.ui.components.matteSurface
import dev.obsidian.frameforge.ui.components.pressable
import dev.obsidian.frameforge.ui.components.rememberHapticTick
import dev.obsidian.frameforge.ui.onboarding.OnboardingPermission
import dev.obsidian.frameforge.ui.onboarding.OnboardingPermissions
import dev.obsidian.frameforge.ui.theme.Accent
import dev.obsidian.frameforge.ui.theme.AccentLight
import dev.obsidian.frameforge.ui.theme.AccentTint
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.GlassSurface
import dev.obsidian.frameforge.ui.theme.PearlSecondary
import dev.obsidian.frameforge.ui.theme.PearlWhite
import dev.obsidian.frameforge.ui.theme.StatusLive
import dev.obsidian.frameforge.update.UpdateInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private data class SocialLink(
    val label: String,
    val handle: String,
    val icon: ImageVector,
    val url: String
)

private val SocialLinks = listOf(
    SocialLink("Website", "hasibm.com", LineIcons.Globe, CommunityLinks.WEBSITE),
    SocialLink("GitHub", "@HM-dev3", LineIcons.GitHub, CommunityLinks.GITHUB_PROFILE),
    SocialLink("Instagram", "@hasib_on_", LineIcons.Instagram, CommunityLinks.INSTAGRAM),
    SocialLink("TikTok", "@hasib_on", LineIcons.TikTok, CommunityLinks.TIKTOK),
    SocialLink("X", "@hasib_on", LineIcons.XSocial, CommunityLinks.X),
    SocialLink("Facebook", "Profile", LineIcons.Facebook, CommunityLinks.FACEBOOK)
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameZSettingsSheet(
    onDismiss: () -> Unit,
    onOpenGuide: () -> Unit,
    onOpenPermissions: () -> Unit,
    updateLatest: UpdateInfo? = null,
    updateAvailable: Boolean = false,
    updateChecking: Boolean = false,
    updateMessage: String = "",
    onCheckUpdates: () -> Unit = {}
) {
    val context = LocalContext.current
    val tick = rememberHapticTick()
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()
    var reportCopied by remember { mutableStateOf(false) }
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val granted = remember { OnboardingPermissions.grantedCount(context) }
    val total = OnboardingPermission.entries.size
    val installed = BuildConfig.VERSION_NAME

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = GlassSurface,
        contentColor = PearlWhite,
        dragHandle = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Box(
                    modifier = Modifier
                        .width(42.dp)
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(PearlWhite.copy(alpha = 0.20f))
                )
            }
        }
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Settings",
                    color = PearlWhite,
                    style = MaterialTheme.typography.headlineMedium
                )
                Text(
                    text = "v$installed",
                    color = PearlSecondary,
                    fontSize = 11.sp,
                    letterSpacing = 0.3.sp,
                    modifier = Modifier.padding(bottom = 4.dp)
                )
            }
            Spacer(Modifier.height(14.dp))
            SettingsRow(
                title = "How GameZ Works",
                subtitle = "Engine activation, Z Frame Generator modes and in-game controls",
                trailing = "OPEN",
                onClick = {
                    tick()
                    onOpenGuide()
                }
            )
            Spacer(Modifier.height(10.dp))
            SettingsRow(
                title = "Permissions Setup",
                subtitle = "$granted of $total granted",
                trailing = "REVIEW",
                onClick = {
                    tick()
                    onOpenPermissions()
                }
            )

            SectionHeader("GITHUB & BUG REPORTS")
            LinkRow(
                icon = LineIcons.GitHub,
                title = "GameZ on GitHub",
                subtitle = "github.com/HM-dev3/Gamz",
                trailing = "OPEN",
                onClick = {
                    tick()
                    CommunityLinks.open(context, CommunityLinks.GITHUB_REPO)
                }
            )
            Spacer(Modifier.height(10.dp))
            ReportBugCard(
                copied = reportCopied,
                onCopy = {
                    scope.launch {
                        val report = withContext(Dispatchers.IO) {
                            runCatching {
                                val app = context.applicationContext as FrameForgeApp
                                DeviceReport.build(app, app.container.privilegedBridge.service())
                            }.getOrDefault("GameZ device report unavailable")
                        }
                        Log.i("GameZDeviceReport", report)
                        clipboard.setText(AnnotatedString(report))
                        reportCopied = true
                    }
                },
                onReport = {
                    tick()
                    CommunityLinks.open(context, CommunityLinks.GITHUB_NEW_ISSUE)
                }
            )

            SectionHeader("FOLLOW & CONNECT")
            SocialLinks.chunked(2).forEachIndexed { index, rowLinks ->
                if (index > 0) {
                    Spacer(Modifier.height(10.dp))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    rowLinks.forEach { link ->
                        SocialPill(
                            link = link,
                            modifier = Modifier.weight(1f),
                            onClick = {
                                tick()
                                CommunityLinks.open(context, link.url)
                            }
                        )
                    }
                    if (rowLinks.size == 1) {
                        Spacer(Modifier.weight(1f))
                    }
                }
            }

            SectionHeader("SUPPORT DEVELOPMENT")
            SupportCard {
                tick()
                CommunityLinks.open(context, CommunityLinks.BUY_ME_A_COFFEE)
            }

            SectionHeader("UPDATES")
            UpdateRow(
                installed = installed,
                latest = updateLatest,
                available = updateAvailable,
                checking = updateChecking,
                message = updateMessage,
                onClick = {
                    tick()
                    val target = updateLatest
                    val url = target?.releaseUrl.orEmpty().ifBlank { target?.apkUrl.orEmpty() }
                    if (updateAvailable && target != null && url.isNotBlank()) {
                        CommunityLinks.open(context, url)
                    } else if (!updateChecking) {
                        onCheckUpdates()
                    }
                }
            )

            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "GameZ Beta  ·  v$installed",
                    color = PearlSecondary,
                    fontSize = 11.sp,
                    letterSpacing = 0.2.sp
                )
                Text(
                    text = "hasibm.com",
                    color = PearlSecondary,
                    fontSize = 11.sp,
                    letterSpacing = 0.2.sp,
                    modifier = Modifier
                        .pressable(scaleDown = 0.96f) {
                            tick()
                            CommunityLinks.open(context, CommunityLinks.WEBSITE)
                        }
                        .padding(vertical = 4.dp, horizontal = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun SectionHeader(text: String) {
    Text(
        text = text,
        color = PearlSecondary,
        fontSize = 10.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.4.sp,
        modifier = Modifier.padding(top = 20.dp, bottom = 9.dp)
    )
}

@Composable
private fun SettingsRow(
    title: String,
    subtitle: String,
    trailing: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .matteSurface(radius = 16.dp, fill = GlassRaised)
            .pressable(scaleDown = 0.992f) { onClick() }
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = PearlWhite,
                fontSize = 15.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp
            )
            Spacer(Modifier.height(3.dp))
            Text(
                text = subtitle,
                color = PearlSecondary,
                fontSize = 12.sp,
                lineHeight = 17.sp
            )
        }
        Spacer(Modifier.width(12.dp))
        Text(
            text = trailing,
            color = AccentLight,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun IconBadge(icon: ImageVector, tint: androidx.compose.ui.graphics.Color = PearlWhite) {
    Box(
        modifier = Modifier
            .size(34.dp)
            .clip(CircleShape)
            .background(GlassSurface),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(17.dp)
        )
    }
}

@Composable
private fun LinkRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    trailing: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .matteSurface(radius = 16.dp, fill = GlassRaised)
            .pressable(scaleDown = 0.992f) { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = title,
                color = PearlWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = PearlSecondary,
                fontSize = 11.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = trailing,
            color = AccentLight,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            maxLines = 1
        )
    }
}

@Composable
private fun ReportBugCard(
    copied: Boolean,
    onCopy: () -> Unit,
    onReport: () -> Unit
) {
    val tick = rememberHapticTick()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .matteSurface(radius = 16.dp, fill = GlassRaised)
            .padding(14.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconBadge(LineIcons.Bug)
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Report a Bug / Issue",
                    color = PearlWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Copy your device report, then open a GitHub issue",
                    color = PearlSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp
                )
            }
        }
        Spacer(Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .matteSurface(radius = 11.dp, fill = GlassSurface)
                    .pressable(scaleDown = 0.97f) {
                        tick()
                        onCopy()
                    }
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Icon(
                    imageVector = if (copied) LineIcons.Check else LineIcons.Copy,
                    contentDescription = null,
                    tint = if (copied) StatusLive else PearlWhite,
                    modifier = Modifier.size(14.dp)
                )
                Spacer(Modifier.width(7.dp))
                Text(
                    text = if (copied) "Report Copied" else "Copy Device Report",
                    color = if (copied) StatusLive else PearlWhite,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
            Row(
                modifier = Modifier
                    .weight(1f)
                    .clip(RoundedCornerShape(11.dp))
                    .background(Accent)
                    .pressable(scaleDown = 0.97f) {
                        tick()
                        onReport()
                    }
                    .padding(vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.Center
            ) {
                Text(
                    text = "Report Issue",
                    color = PearlWhite,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
                Spacer(Modifier.width(6.dp))
                Icon(
                    imageVector = LineIcons.ArrowUpRight,
                    contentDescription = null,
                    tint = PearlWhite,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}

@Composable
private fun SocialPill(
    link: SocialLink,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .matteSurface(radius = 12.dp, fill = GlassRaised)
            .pressable(scaleDown = 0.97f) { onClick() }
            .padding(horizontal = 12.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = link.icon,
            contentDescription = null,
            tint = PearlWhite.copy(alpha = 0.92f),
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(9.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = link.label,
                color = PearlWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1
            )
            Text(
                text = link.handle,
                color = PearlSecondary,
                fontSize = 9.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Icon(
            imageVector = LineIcons.ArrowUpRight,
            contentDescription = null,
            tint = PearlSecondary,
            modifier = Modifier.size(12.dp)
        )
    }
}

@Composable
private fun SupportCard(onClick: () -> Unit) {
    val tick = rememberHapticTick()
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(18.dp))
            .matteSurface(radius = 18.dp, fill = GlassSurface)
            .border(0.75.dp, Accent.copy(alpha = 0.9f), RoundedCornerShape(18.dp))
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(CircleShape)
                    .background(AccentTint),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = LineIcons.Coffee,
                    contentDescription = null,
                    tint = AccentLight,
                    modifier = Modifier.size(19.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = "Support GameZ · Buy Me a Coffee",
                    color = PearlWhite,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "GameZ is built independently and completely free. If you enjoy it, support future updates with a coffee.",
                    color = PearlSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }
        }
        Spacer(Modifier.height(13.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .background(Accent)
                .pressable(scaleDown = 0.98f) {
                    tick()
                    onClick()
                }
                .padding(vertical = 12.dp),
            horizontalArrangement = Arrangement.Center,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = LineIcons.Coffee,
                contentDescription = null,
                tint = PearlWhite,
                modifier = Modifier.size(15.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Buy Me a Coffee",
                color = PearlWhite,
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun UpdateRow(
    installed: String,
    latest: UpdateInfo?,
    available: Boolean,
    checking: Boolean,
    message: String,
    onClick: () -> Unit
) {
    val subtitle = when {
        checking -> "Installed v$installed  ·  Checking GitHub..."
        available && latest != null -> "Installed v$installed  ·  v${latest.versionName} available"
        latest != null -> "Installed v$installed  ·  Latest v${latest.versionName}"
        message.isNotBlank() -> message
        else -> "Installed v$installed  ·  Tap to check GitHub"
    }
    val trailing = when {
        checking -> "..."
        available -> "GET"
        else -> "CHECK"
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .matteSurface(radius = 16.dp, fill = GlassRaised)
            .pressable(scaleDown = 0.992f) { onClick() }
            .padding(horizontal = 14.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        IconBadge(
            icon = LineIcons.Update,
            tint = if (available) AccentLight else PearlWhite
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                text = "Check for Updates",
                color = PearlWhite,
                fontSize = 14.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = (-0.1).sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                color = if (available) AccentLight else PearlSecondary,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(10.dp))
        Text(
            text = trailing,
            color = AccentLight,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            letterSpacing = 1.2.sp,
            maxLines = 1
        )
    }
}
