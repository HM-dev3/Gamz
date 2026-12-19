package dev.obsidian.frameforge.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.obsidian.frameforge.data.AppIconCache
import dev.obsidian.frameforge.ui.theme.GlassRaised
import dev.obsidian.frameforge.ui.theme.PearlWhite

@Composable
fun AppIcon(
    bitmap: ImageBitmap?,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp
) {
    val shape = RoundedCornerShape(14.dp)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            contentScale = ContentScale.Crop,
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(GlassRaised)
        )
    } else {
        Box(
            modifier = modifier
                .size(size)
                .clip(shape)
                .background(GlassRaised)
                .obsidianGlass(radius = 14.dp, fill = androidx.compose.ui.graphics.Color.Transparent),
            contentAlignment = Alignment.Center
        ) {
            Text(
                text = label.trim().firstOrNull()?.uppercase() ?: "?",
                color = PearlWhite,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun CachedAppIcon(
    packageName: String,
    versionCode: Long,
    label: String,
    modifier: Modifier = Modifier,
    size: Dp = 46.dp
) {
    val context = LocalContext.current
    val bitmap by produceState<ImageBitmap?>(
        initialValue = AppIconCache.peek(packageName, versionCode),
        packageName,
        versionCode
    ) {
        value = AppIconCache.load(context, packageName, versionCode)
    }
    AppIcon(bitmap = bitmap, label = label, modifier = modifier, size = size)
}
