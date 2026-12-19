package dev.obsidian.frameforge.overlay

import android.content.Context
import java.io.File

object LsfgAssets {
    private const val ASSET_ROOT = "lsfg_perf"
    private const val TARGET_NAME = "lsfg_shaders"
    private val PRECISION_DIRS = listOf("fp16_spv", "fp32_spv")
    private val LOCK = Any()
    @Volatile
    private var verifiedTarget: String? = null

    fun targetDirectory(context: Context): File =
        File(context.applicationContext.filesDir, TARGET_NAME)

    fun ensureSynced(context: Context): Boolean = synchronized(LOCK) {
        val app = context.applicationContext
        val target = File(app.filesDir, TARGET_NAME)
        if (verifiedTarget == target.absolutePath && File(target, "manifest.txt").exists()) {
            return true
        }
        val synced = syncInternal(app, target)
        if (synced) {
            verifiedTarget = target.absolutePath
        }
        synced
    }

    private fun syncInternal(app: Context, target: File): Boolean {
        val assets = app.assets
        val manifest = runCatching {
            assets.open("$ASSET_ROOT/manifest.txt").use { it.readBytes() }
        }.getOrNull() ?: return false
        if (isCurrent(assets, target, manifest)) {
            return true
        }
        val staging = File(app.filesDir, ".$TARGET_NAME.stage")
        if (staging.exists()) {
            staging.deleteRecursively()
        }
        if (!staging.mkdirs()) {
            return false
        }
        val copied = runCatching {
            File(staging, "manifest.txt").writeBytes(manifest)
            for (dir in PRECISION_DIRS) {
                val assetDir = "$ASSET_ROOT/$dir"
                val names = assets.list(assetDir)?.filter { it.isNotBlank() }.orEmpty()
                if (names.isEmpty()) {
                    error("missing asset directory $assetDir")
                }
                val outDir = File(staging, dir)
                if (!outDir.mkdirs()) {
                    error("unable to create $outDir")
                }
                for (name in names) {
                    assets.open("$assetDir/$name").use { input ->
                        File(outDir, name).outputStream().use { output ->
                            input.copyTo(output)
                        }
                    }
                }
            }
            true
        }.getOrDefault(false)
        if (!copied) {
            staging.deleteRecursively()
            return false
        }
        val backup = File(app.filesDir, ".$TARGET_NAME.old")
        if (backup.exists()) {
            backup.deleteRecursively()
        }
        if (target.exists() && !target.renameTo(backup)) {
            staging.deleteRecursively()
            return false
        }
        if (!staging.renameTo(target)) {
            if (backup.exists()) {
                backup.renameTo(target)
            }
            staging.deleteRecursively()
            return false
        }
        backup.deleteRecursively()
        return true
    }

    private fun isCurrent(assets: android.content.res.AssetManager, target: File, manifest: ByteArray): Boolean {
        val localManifest = File(target, "manifest.txt")
        if (!localManifest.exists()) {
            return false
        }
        val existing = runCatching { localManifest.readBytes() }.getOrNull() ?: return false
        if (!existing.contentEquals(manifest)) {
            return false
        }
        for (dir in PRECISION_DIRS) {
            val names = assets.list("$ASSET_ROOT/$dir")?.filter { it.isNotBlank() }.orEmpty()
            if (names.isEmpty()) {
                return false
            }
            val outDir = File(target, dir)
            for (name in names) {
                val file = File(outDir, name)
                if (!file.exists() || file.length() <= 0L) {
                    return false
                }
                val assetBytes = runCatching {
                    assets.open("$ASSET_ROOT/$dir/$name").use { it.readBytes() }
                }.getOrNull() ?: return false
                val localBytes = runCatching { file.readBytes() }.getOrNull() ?: return false
                if (!assetBytes.contentEquals(localBytes)) {
                    return false
                }
            }
        }
        return true
    }
}
