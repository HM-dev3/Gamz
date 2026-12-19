package dev.obsidian.frameforge.overlay

import android.content.Context
import android.util.Log
import dev.obsidian.frameforge.shizuku.IFrameForgePrivilegedService
import dev.obsidian.frameforge.shizuku.PrivilegedPayload
import org.json.JSONObject
import java.io.File

class SystemOverrideManager(context: Context) {

    private val file = File(context.applicationContext.filesDir, "pending_system_restore.json")
    private val restingFile = File(context.applicationContext.filesDir, "resting_system_snapshot.json")
    @Volatile
    private var launchGuardUntil = 0L

    fun beginLaunchGuard() {
        launchGuardUntil = android.os.SystemClock.elapsedRealtime() + LAUNCH_GUARD_MILLIS
    }

    fun endLaunchGuard() {
        launchGuardUntil = 0L
    }

    fun isLaunchGuarded(): Boolean = android.os.SystemClock.elapsedRealtime() < launchGuardUntil

    @Synchronized
    fun hasPending(): Boolean = file.exists()

    @Synchronized
    fun saveResting(snapshotPayload: String, source: String = "") {
        if (snapshotPayload.isBlank()) {
            return
        }
        runCatching {
            restingFile.writeText(snapshotPayload)
            Log.i(TAG, "resting saved source=$source snapshot=$snapshotPayload")
        }
    }

    @Synchronized
    fun readResting(): String? {
        if (!restingFile.exists()) {
            return null
        }
        return runCatching { restingFile.readText().trim().takeIf { it.isNotBlank() } }.getOrNull()
    }

    @Synchronized
    fun savePending(snapshotPayload: String, appliedFor: String) {
        runCatching {
            val json = JSONObject()
                .put("snapshot", snapshotPayload)
                .put("appliedFor", appliedFor)
                .put("at", System.currentTimeMillis())
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(json.toString())
            if (file.exists()) {
                file.delete()
            }
            if (!tmp.renameTo(file)) {
                file.writeText(json.toString())
                tmp.delete()
            }
            Log.i(TAG, "pending restore saved for=$appliedFor snapshot=$snapshotPayload")
        }
    }

    @Synchronized
    fun readPendingSnapshot(): String? {
        if (!file.exists()) {
            return null
        }
        return runCatching {
            JSONObject(file.readText()).optString("snapshot").takeIf { it.isNotBlank() }
        }.getOrNull()
    }

    @Synchronized
    fun clear() {
        runCatching { file.delete() }
    }

    fun restoreIfPending(service: IFrameForgePrivilegedService?): Boolean {
        val snapshot = readPendingSnapshot() ?: return true
        if (service == null) {
            return false
        }
        val result = runCatching { service.restoreSystemSnapshot(snapshot) }.getOrNull() ?: return false
        val ok = PrivilegedPayload.parse(result)["ok"] == "1"
        if (ok) {
            clear()
            Log.i(TAG, "pending restore applied snapshot=$snapshot")
        }
        return ok
    }

    private companion object {
        const val TAG = "GameZOverride"
        const val LAUNCH_GUARD_MILLIS = 12_000L
    }
}
