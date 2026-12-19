package dev.obsidian.frameforge.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.drawable.Drawable
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

object AppIconCache {
    private const val ICON_SIZE = 96
    private const val MEMORY_ENTRIES = 160
    private val memory = LruCache<String, ImageBitmap>(MEMORY_ENTRIES)
    private val lock = Any()

    fun key(packageName: String, versionCode: Long): String = "$packageName@$versionCode"

    fun peek(packageName: String, versionCode: Long): ImageBitmap? =
        memory.get(key(packageName, versionCode))

    suspend fun load(context: Context, packageName: String, versionCode: Long): ImageBitmap? =
        withContext(Dispatchers.IO) {
            loadBlocking(context.applicationContext, packageName, versionCode)
        }

    fun loadBlocking(context: Context, packageName: String, versionCode: Long): ImageBitmap? {
        val cacheKey = key(packageName, versionCode)
        memory.get(cacheKey)?.let { return it }
        synchronized(lock) {
            memory.get(cacheKey)?.let { return it }
            val directory = File(context.filesDir, "icon_cache")
            val file = iconFile(directory, packageName, versionCode)
            val bitmap = decode(file) ?: runCatching {
                val drawable = context.packageManager.getApplicationIcon(packageName)
                drawableToBitmap(drawable)
            }.getOrNull()?.also { persist(directory, packageName, versionCode, it) }
            if (bitmap == null) {
                return null
            }
            val image = bitmap.asImageBitmap()
            memory.put(cacheKey, image)
            return image
        }
    }

    private fun iconFile(directory: File, packageName: String, versionCode: Long): File =
        File(directory, "$packageName-$versionCode.webp")

    private fun decode(file: File): Bitmap? {
        if (!file.exists() || file.length() <= 0L) {
            return null
        }
        return runCatching { BitmapFactory.decodeFile(file.absolutePath) }.getOrNull()
    }

    private fun drawableToBitmap(drawable: Drawable): Bitmap {
        val bitmap = Bitmap.createBitmap(ICON_SIZE, ICON_SIZE, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        drawable.setBounds(0, 0, ICON_SIZE, ICON_SIZE)
        drawable.draw(canvas)
        return bitmap
    }

    private fun persist(directory: File, packageName: String, versionCode: Long, bitmap: Bitmap) {
        runCatching {
            directory.mkdirs()
            val target = iconFile(directory, packageName, versionCode)
            val prefix = "$packageName-"
            directory.listFiles()?.filter { it.name.startsWith(prefix) && it.name != target.name }
                ?.forEach { runCatching { it.delete() } }
            val format = if (bitmap.hasAlpha()) {
                Bitmap.CompressFormat.WEBP_LOSSLESS
            } else {
                Bitmap.CompressFormat.WEBP_LOSSY
            }
            target.outputStream().use { output -> bitmap.compress(format, 90, output) }
        }
    }
}
