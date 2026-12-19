package dev.obsidian.frameforge.overlay

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color as PlatformColor
import android.graphics.Paint as PlatformPaint
import android.graphics.PixelFormat
import android.graphics.PorterDuff as PlatformPorterDuff
import android.view.MotionEvent
import android.view.SurfaceHolder
import android.view.SurfaceView
import android.view.View
import kotlin.math.ceil
import kotlin.math.max

object CrosshairPainter {

    fun windowPixels(density: Float): Int = ceil(WINDOW_DP * density).toInt().coerceAtLeast(32)

    fun draw(canvas: Canvas, settings: CrosshairSettings, density: Float) {
        val width = canvas.width.toFloat()
        val height = canvas.height.toFloat()
        if (width <= 0f || height <= 0f) {
            return
        }
        val cx = width / 2f
        val cy = height / 2f
        val baseColor = settings.colorArgb or 0xFF000000.toInt()
        val alpha = (settings.opacity.coerceIn(0.25f, 1f) * 255f).toInt()
        val color = PlatformColor.argb(
            alpha,
            PlatformColor.red(baseColor),
            PlatformColor.green(baseColor),
            PlatformColor.blue(baseColor)
        )
        val stroke = settings.thicknessDp.coerceIn(1f, 4f) * density
        val outlinePx = max(1f, density * 0.5f)
        val paint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
            style = PlatformPaint.Style.STROKE
            strokeCap = PlatformPaint.Cap.ROUND
            strokeJoin = PlatformPaint.Join.ROUND
            strokeWidth = stroke
            this.color = color
        }
        val outlinePaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
            style = PlatformPaint.Style.STROKE
            strokeCap = PlatformPaint.Cap.ROUND
            strokeJoin = PlatformPaint.Join.ROUND
            strokeWidth = stroke + outlinePx * 2f
            this.color = PlatformColor.argb(alpha, 0, 0, 0)
        }
        val fillPaint = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
            style = PlatformPaint.Style.FILL
            this.color = color
        }
        val outlineFill = PlatformPaint(PlatformPaint.ANTI_ALIAS_FLAG).apply {
            style = PlatformPaint.Style.FILL
            this.color = PlatformColor.argb(alpha, 0, 0, 0)
        }
        val size = settings.sizeDp.coerceIn(4f, 32f) * density
        val half = size / 2f
        val gap = settings.gapDp.coerceIn(0f, 14f) * density
        when (settings.shape) {
            CrosshairShape.DOT -> {
                val radius = max(stroke * 0.75f, size * 0.15f)
                if (settings.outline) {
                    canvas.drawCircle(cx, cy, radius + outlinePx, outlineFill)
                }
                canvas.drawCircle(cx, cy, radius, fillPaint)
            }
            CrosshairShape.CROSS -> {
                drawLines(canvas, settings, outlinePaint, paint, cx, cy, half, 0f)
            }
            CrosshairShape.OPEN -> {
                val inner = gap / 2f
                val outer = max(half, inner + stroke + 1f)
                drawLines(canvas, settings, outlinePaint, paint, cx, cy, outer, inner)
            }
            CrosshairShape.CHEVRON -> {
                val apexY = cy - half * 0.6f
                val armY = cy + half * 0.1f
                val armHalf = half * 0.9f
                val stemTop = cy + max(gap / 2f, half * 0.18f)
                val stemBottom = cy + half
                if (settings.outline) {
                    canvas.drawLine(cx - armHalf, armY, cx, apexY, outlinePaint)
                    canvas.drawLine(cx + armHalf, armY, cx, apexY, outlinePaint)
                    canvas.drawLine(cx, stemTop, cx, stemBottom, outlinePaint)
                }
                canvas.drawLine(cx - armHalf, armY, cx, apexY, paint)
                canvas.drawLine(cx + armHalf, armY, cx, apexY, paint)
                canvas.drawLine(cx, stemTop, cx, stemBottom, paint)
            }
        }
    }

    private fun drawLines(
        canvas: Canvas,
        settings: CrosshairSettings,
        outlinePaint: PlatformPaint,
        paint: PlatformPaint,
        cx: Float,
        cy: Float,
        outer: Float,
        inner: Float
    ) {
        val segments = listOf(
            floatArrayOf(cx - outer, cy, cx - inner, cy),
            floatArrayOf(cx + inner, cy, cx + outer, cy),
            floatArrayOf(cx, cy - outer, cx, cy - inner),
            floatArrayOf(cx, cy + inner, cx, cy + outer)
        )
        if (settings.outline) {
            segments.forEach { s ->
                canvas.drawLine(s[0], s[1], s[2], s[3], outlinePaint)
            }
        }
        segments.forEach { s ->
            canvas.drawLine(s[0], s[1], s[2], s[3], paint)
        }
    }

    private const val WINDOW_DP = 52f
}

class CrosshairSurfaceView(
    context: Context,
    private val density: Float,
    initial: CrosshairSettings,
    private val onSurfaceReady: (View) -> Unit
) : SurfaceView(context) {
    private var settings = initial
    private var surfaceReady = false

    init {
        setZOrderOnTop(true)
        holder.setFormat(PixelFormat.TRANSLUCENT)
        holder.addCallback(object : SurfaceHolder.Callback {
            override fun surfaceCreated(h: SurfaceHolder) {
                surfaceReady = true
                onSurfaceReady(this@CrosshairSurfaceView)
                redraw()
            }

            override fun surfaceChanged(h: SurfaceHolder, format: Int, width: Int, height: Int) {
                onSurfaceReady(this@CrosshairSurfaceView)
                redraw()
            }

            override fun surfaceDestroyed(h: SurfaceHolder) {
                surfaceReady = false
            }
        })
    }

    fun apply(updated: CrosshairSettings) {
        settings = updated
        redraw()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean = false

    private fun redraw() {
        if (!surfaceReady) {
            return
        }
        val canvas = runCatching { holder.lockCanvas() }.getOrNull() ?: return
        try {
            canvas.drawColor(PlatformColor.TRANSPARENT, PlatformPorterDuff.Mode.CLEAR)
            CrosshairPainter.draw(canvas, settings, density)
        } finally {
            runCatching { holder.unlockCanvasAndPost(canvas) }
        }
    }
}
