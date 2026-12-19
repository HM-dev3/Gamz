package dev.obsidian.frameforge.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathBuilder
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.unit.dp

private fun lineIcon(name: String, build: PathBuilder.() -> Unit): ImageVector =
    ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        path(
            fill = null,
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.6f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = build
        )
    }.build()

private fun PathBuilder.circle(cx: Float, cy: Float, r: Float) {
    val k = r * 0.5523f
    moveTo(cx - r, cy)
    curveTo(cx - r, cy - k, cx - k, cy - r, cx, cy - r)
    curveTo(cx + k, cy - r, cx + r, cy - k, cx + r, cy)
    curveTo(cx + r, cy + k, cx + k, cy + r, cx, cy + r)
    curveTo(cx - k, cy + r, cx - r, cy + k, cx - r, cy)
    close()
}

object LineIcons {

    val Engine: ImageVector by lazy {
        lineIcon("Engine") {
            moveTo(13.2f, 3.2f)
            lineTo(5.2f, 13.6f)
            lineTo(11.1f, 13.6f)
            lineTo(10.2f, 20.8f)
            lineTo(18.8f, 10.4f)
            lineTo(12.8f, 10.4f)
            close()
        }
    }

    val Booster: ImageVector by lazy {
        lineIcon("Booster") {
            moveTo(4f, 16f)
            curveTo(4f, 8.5f, 20f, 8.5f, 20f, 16f)
            moveTo(12f, 16f)
            lineTo(16.2f, 10.6f)
            moveTo(6.2f, 17.5f)
            lineTo(6.9f, 16.2f)
            moveTo(17.1f, 16.2f)
            lineTo(17.8f, 17.5f)
        }
    }

    val Metrics: ImageVector by lazy {
        lineIcon("Metrics") {
            moveTo(3f, 12f)
            lineTo(6.8f, 12f)
            lineTo(9.4f, 6.2f)
            lineTo(13.2f, 17.8f)
            lineTo(15.6f, 10.2f)
            lineTo(17.6f, 12f)
            lineTo(21f, 12f)
        }
    }

    val Games: ImageVector by lazy {
        lineIcon("Games") {
            moveTo(4f, 4.8f)
            lineTo(10f, 4.8f)
            lineTo(10f, 10.8f)
            lineTo(4f, 10.8f)
            close()
            moveTo(14f, 4.8f)
            lineTo(20f, 4.8f)
            lineTo(20f, 10.8f)
            lineTo(14f, 10.8f)
            close()
            moveTo(4f, 13.2f)
            lineTo(10f, 13.2f)
            lineTo(10f, 19.2f)
            lineTo(4f, 19.2f)
            close()
            moveTo(14f, 13.2f)
            lineTo(20f, 13.2f)
            lineTo(20f, 19.2f)
            lineTo(14f, 19.2f)
            close()
        }
    }

    val Settings: ImageVector by lazy {
        lineIcon("Settings") {
            moveTo(4f, 6.5f)
            lineTo(20f, 6.5f)
            moveTo(4f, 12f)
            lineTo(20f, 12f)
            moveTo(4f, 17.5f)
            lineTo(20f, 17.5f)
            moveTo(9f, 4.5f)
            lineTo(9f, 8.5f)
            moveTo(15f, 10f)
            lineTo(15f, 14f)
            moveTo(7f, 15.5f)
            lineTo(7f, 19.5f)
        }
    }

    val Close: ImageVector by lazy {
        lineIcon("Close") {
            moveTo(6.4f, 6.4f)
            lineTo(17.6f, 17.6f)
            moveTo(17.6f, 6.4f)
            lineTo(6.4f, 17.6f)
        }
    }

    val ArrowUpRight: ImageVector by lazy {
        lineIcon("ArrowUpRight") {
            moveTo(7f, 17f)
            lineTo(17f, 7f)
            moveTo(9.6f, 7f)
            lineTo(17f, 7f)
            lineTo(17f, 14.4f)
        }
    }

    val Check: ImageVector by lazy {
        lineIcon("Check") {
            moveTo(5.2f, 12.4f)
            lineTo(9.8f, 17f)
            lineTo(18.8f, 7.4f)
        }
    }

    val GitHub: ImageVector by lazy {
        lineIcon("GitHub") {
            circle(6.4f, 4.8f, 1.7f)
            circle(6.4f, 16.6f, 1.7f)
            circle(17.2f, 17f, 1.7f)
            moveTo(6.4f, 6.5f)
            lineTo(6.4f, 14.9f)
            moveTo(6.4f, 8.6f)
            curveTo(6.4f, 10.3f, 7.7f, 11.4f, 9.6f, 11.4f)
            lineTo(13.4f, 11.4f)
            curveTo(15.6f, 11.4f, 17.2f, 12.5f, 17.2f, 15.3f)
        }
    }

    val Globe: ImageVector by lazy {
        lineIcon("Globe") {
            circle(12f, 12f, 8.6f)
            moveTo(3.6f, 12f)
            lineTo(20.4f, 12f)
            moveTo(12f, 3.4f)
            curveTo(9.5f, 6.2f, 8.5f, 9f, 8.5f, 12f)
            curveTo(8.5f, 15f, 9.5f, 17.8f, 12f, 20.6f)
            moveTo(12f, 3.4f)
            curveTo(14.5f, 6.2f, 15.5f, 9f, 15.5f, 12f)
            curveTo(15.5f, 15f, 14.5f, 17.8f, 12f, 20.6f)
        }
    }

    val Instagram: ImageVector by lazy {
        lineIcon("Instagram") {
            moveTo(7.6f, 3.6f)
            lineTo(16.4f, 3.6f)
            curveTo(18.6f, 3.6f, 20.4f, 5.4f, 20.4f, 7.6f)
            lineTo(20.4f, 16.4f)
            curveTo(20.4f, 18.6f, 18.6f, 20.4f, 16.4f, 20.4f)
            lineTo(7.6f, 20.4f)
            curveTo(5.4f, 20.4f, 3.6f, 18.6f, 3.6f, 16.4f)
            lineTo(3.6f, 7.6f)
            curveTo(3.6f, 5.4f, 5.4f, 3.6f, 7.6f, 3.6f)
            close()
            circle(12f, 12f, 4.2f)
            moveTo(17.2f, 6.8f)
            lineTo(17.24f, 6.8f)
        }
    }

    val TikTok: ImageVector by lazy {
        lineIcon("TikTok") {
            circle(10.2f, 15.6f, 4f)
            moveTo(14.2f, 3.6f)
            lineTo(14.2f, 15.4f)
            moveTo(14.2f, 3.8f)
            curveTo(14.8f, 6.6f, 16.8f, 8.4f, 19.4f, 8.8f)
        }
    }

    val Telegram: ImageVector by lazy {
        lineIcon("Telegram") {
            moveTo(3.6f, 11.2f)
            lineTo(20.4f, 4.2f)
            lineTo(17.4f, 19.8f)
            lineTo(12.4f, 15.2f)
            lineTo(9.4f, 17.8f)
            lineTo(9.4f, 13.2f)
            lineTo(17.2f, 6.8f)
            lineTo(6.8f, 12.4f)
            close()
        }
    }

    val XSocial: ImageVector by lazy {
        lineIcon("XSocial") {
            moveTo(5.4f, 5.4f)
            lineTo(18.6f, 18.6f)
            moveTo(18.6f, 5.4f)
            lineTo(5.4f, 18.6f)
        }
    }

    val Facebook: ImageVector by lazy {
        lineIcon("Facebook") {
            moveTo(16f, 4.2f)
            lineTo(14f, 4.2f)
            curveTo(12.1f, 4.2f, 11.2f, 5.4f, 11.2f, 7.4f)
            lineTo(11.2f, 19.8f)
            moveTo(7.8f, 10.2f)
            lineTo(15.6f, 10.2f)
        }
    }

    val Coffee: ImageVector by lazy {
        lineIcon("Coffee") {
            moveTo(5.2f, 9.2f)
            lineTo(15.8f, 9.2f)
            lineTo(15.8f, 14.2f)
            curveTo(15.8f, 16.8f, 13.8f, 18.6f, 11.2f, 18.6f)
            lineTo(9.8f, 18.6f)
            curveTo(7.2f, 18.6f, 5.2f, 16.8f, 5.2f, 14.2f)
            close()
            moveTo(15.8f, 10.6f)
            curveTo(18.4f, 10.6f, 19.6f, 11.8f, 19.6f, 13.4f)
            curveTo(19.6f, 15f, 18.4f, 16.2f, 15.8f, 16.2f)
            moveTo(8.4f, 6.6f)
            curveTo(8f, 5.8f, 8.8f, 5.4f, 8.4f, 4.4f)
            moveTo(11.6f, 6.6f)
            curveTo(11.2f, 5.8f, 12f, 5.4f, 11.6f, 4.4f)
        }
    }

    val Bug: ImageVector by lazy {
        lineIcon("Bug") {
            moveTo(12f, 7.6f)
            curveTo(15f, 7.6f, 17f, 10.2f, 17f, 13.4f)
            curveTo(17f, 16.8f, 14.8f, 19.4f, 12f, 19.4f)
            curveTo(9.2f, 19.4f, 7f, 16.8f, 7f, 13.4f)
            curveTo(7f, 10.2f, 9f, 7.6f, 12f, 7.6f)
            close()
            moveTo(9.4f, 7.8f)
            lineTo(8f, 4.8f)
            moveTo(14.6f, 7.8f)
            lineTo(16f, 4.8f)
            moveTo(7f, 11.4f)
            lineTo(4f, 10.4f)
            moveTo(7f, 14.2f)
            lineTo(4f, 14.8f)
            moveTo(7.4f, 16.8f)
            lineTo(4.8f, 18.4f)
            moveTo(17f, 11.4f)
            lineTo(20f, 10.4f)
            moveTo(17f, 14.2f)
            lineTo(20f, 14.8f)
            moveTo(16.6f, 16.8f)
            lineTo(19.2f, 18.4f)
        }
    }

    val Copy: ImageVector by lazy {
        lineIcon("Copy") {
            moveTo(8.4f, 8.4f)
            lineTo(17.2f, 8.4f)
            curveTo(18f, 8.4f, 18.6f, 9f, 18.6f, 9.8f)
            lineTo(18.6f, 18.6f)
            curveTo(18.6f, 19.4f, 18f, 20f, 17.2f, 20f)
            lineTo(9.8f, 20f)
            curveTo(9f, 20f, 8.4f, 19.4f, 8.4f, 18.6f)
            close()
            moveTo(5.4f, 15.4f)
            lineTo(5.4f, 5.8f)
            curveTo(5.4f, 5f, 6f, 4.4f, 6.8f, 4.4f)
            lineTo(15.4f, 4.4f)
        }
    }

    val Update: ImageVector by lazy {
        lineIcon("Update") {
            moveTo(19.4f, 12f)
            curveTo(19.4f, 16.1f, 16.1f, 19.4f, 12f, 19.4f)
            curveTo(7.9f, 19.4f, 4.6f, 16.1f, 4.6f, 12f)
            curveTo(4.6f, 7.9f, 7.9f, 4.6f, 12f, 4.6f)
            curveTo(14.4f, 4.6f, 16.6f, 5.7f, 18f, 7.4f)
            moveTo(18.2f, 4.2f)
            lineTo(18.2f, 7.8f)
            lineTo(14.6f, 7.8f)
            moveTo(12f, 8.4f)
            lineTo(12f, 15.6f)
            moveTo(9f, 12.8f)
            lineTo(12f, 15.8f)
            lineTo(15f, 12.8f)
        }
    }
}
