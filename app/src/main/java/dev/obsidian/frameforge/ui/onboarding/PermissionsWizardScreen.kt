package dev.obsidian.frameforge.ui.onboarding

import android.Manifest
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.systemBarsPadding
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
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

@Composable
fun PermissionsWizardScreen(
    onContinue: () -> Unit,
    onClose: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
    updateLatest: UpdateInfo? = null,
    updateAvailable: Boolean = false,
    updateDismissed: Boolean = false,
    onDismissUpdate: () -> Unit = {}
) {
    val context = LocalContext.current
    val tick = rememberHapticTick()
    var statuses by remember { mutableStateOf(OnboardingPermissions.all(context)) }
    var notificationRequested by remember { mutableStateOf(false) }
    val refresh = { statuses = OnboardingPermissions.all(context) }
    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) {
        refresh()
    }

    LaunchedEffect(Unit) { refresh() }

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { refresh() }

    val granted = statuses.count { it.granted }
    val total = statuses.size
    val allGranted = granted == total
    val coreGranted = OnboardingPermissions.corePermissionsGranted(statuses)
    val canContinue = coreGranted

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
                    text = "SETUP",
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
            Spacer(Modifier.height(10.dp))
            Text(
                text = "Finish setup",
                color = PearlWhite,
                fontSize = 28.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.6).sp
            )
            Spacer(Modifier.height(6.dp))
            Text(
                text = "Grant the permissions GameZ needs for in-game rendering and reliable auto-pause.",
                color = PearlSecondary,
                fontSize = 13.sp,
                lineHeight = 19.sp
            )
            Spacer(Modifier.height(18.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$granted / $total GRANTED",
                    color = PearlWhite,
                    fontFamily = androidx.compose.ui.text.font.FontFamily.Monospace,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                    style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum")
                )
                Text(
                    text = if (allGranted) "READY" else if (coreGranted) "OPTIONAL" else "REQUIRED",
                    color = if (allGranted) StatusLive else PearlSecondary,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp
                )
            }
            Spacer(Modifier.height(9.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                statuses.forEach { status ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(3.dp)
                            .clip(RoundedCornerShape(50))
                            .background(if (status.granted) Accent else Color(0xFF1E1E22))
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                statuses.forEach { status ->
                    PermissionCard(
                        status = status,
                        onOpenAppInfo = {
                            tick()
                            OnboardingPermissions.openAppInfo(context)
                        },
                        onGrant = {
                            tick()
                            val permission = status.permission
                            if (permission == OnboardingPermission.Notifications) {
                                if (!notificationRequested) {
                                    notificationRequested = true
                                    runCatching {
                                        notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                                    }.onFailure {
                                        OnboardingPermissions.openNotificationSettings(context)
                                    }
                                } else {
                                    OnboardingPermissions.openNotificationSettings(context)
                                }
                            } else {
                                OnboardingPermissions.openSettings(context, permission)
                            }
                        }
                    )
                }
                Spacer(Modifier.height(4.dp))
            }
            Spacer(Modifier.height(12.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .matteSurface(
                        radius = 14.dp,
                        fill = if (canContinue) Accent else GlassRaised,
                        hairline = !canContinue
                    )
                    .pressable(enabled = canContinue) {
                        tick()
                        onContinue()
                    }
                    .padding(vertical = 16.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (allGranted) {
                        "Continue to Setup Guide"
                    } else if (coreGranted) {
                        "Continue (Battery Optional)"
                    } else {
                        "Continue to Setup Guide"
                    },
                    color = if (canContinue) PearlWhite else PearlSecondary.copy(alpha = 0.45f),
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
private fun PermissionCard(
    status: PermissionStatus,
    onOpenAppInfo: () -> Unit,
    onGrant: () -> Unit
) {
    val permission = status.permission
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .matteSurface(radius = 16.dp, fill = GlassSurface)
            .padding(16.dp)
    ) {
        Row(verticalAlignment = Alignment.Top) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = permission.title,
                    color = PearlWhite,
                    fontSize = 15.sp,
                    lineHeight = 19.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = (-0.1).sp
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = permission.description,
                    color = PearlSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
            Spacer(Modifier.width(12.dp))
            if (status.granted) {
                Row(
                    modifier = Modifier.height(32.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GrantedCheck(modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        text = "Granted",
                        color = StatusLive,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.2.sp,
                        maxLines = 1
                    )
                }
            } else {
                Box(
                    modifier = Modifier
                        .height(32.dp)
                        .clip(RoundedCornerShape(50))
                        .background(Accent)
                        .pressable {
                            onGrant()
                        }
                        .padding(horizontal = 16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Grant",
                        color = PearlWhite,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        letterSpacing = 0.3.sp,
                        maxLines = 1
                    )
                }
            }
        }
        if (permission == OnboardingPermission.Battery && !status.granted) {
            Spacer(Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(GlassRaised)
                    .padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .width(2.dp)
                            .height(28.dp)
                            .clip(RoundedCornerShape(50))
                            .background(Accent)
                    )
                    Spacer(Modifier.width(10.dp))
                    Text(
                        text = OnboardingPermissions.batteryGuidanceForDevice(),
                        color = PearlSecondary,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(50))
                        .background(GlassSurface)
                        .pressable { onOpenAppInfo() }
                        .padding(horizontal = 12.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = "Open App Info",
                        color = PearlWhite,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1
                    )
                }
            }
        }
        if (permission.reassurance.isNotEmpty()) {
            Spacer(Modifier.height(12.dp))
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
                    text = permission.reassurance,
                    color = PearlSecondary,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun GrantedCheck(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val stroke = 1.6.dp.toPx()
        val center = Offset(size.width / 2f, size.height / 2f)
        drawCircle(
            color = StatusLive,
            radius = size.minDimension / 2f - stroke / 2f,
            center = center,
            style = Stroke(stroke)
        )
        val path = Path().apply {
            moveTo(size.width * 0.28f, size.height * 0.52f)
            lineTo(size.width * 0.44f, size.height * 0.68f)
            lineTo(size.width * 0.74f, size.height * 0.34f)
        }
        drawPath(
            path = path,
            color = StatusLive,
            style = Stroke(width = stroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

@Composable
fun CloseMark(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val tick = rememberHapticTick()
    Box(
        modifier = modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(GlassRaised)
            .pressable(scaleDown = 0.92f) {
                tick()
                onClick()
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(Modifier.size(11.dp)) {
            val stroke = 1.5.dp.toPx()
            drawLine(
                color = PearlWhite.copy(alpha = 0.85f),
                start = Offset(0f, 0f),
                end = Offset(size.width, size.height),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = PearlWhite.copy(alpha = 0.85f),
                start = Offset(size.width, 0f),
                end = Offset(0f, size.height),
                strokeWidth = stroke,
                cap = StrokeCap.Round
            )
        }
    }
}
