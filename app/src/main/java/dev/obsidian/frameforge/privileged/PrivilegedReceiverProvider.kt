package dev.obsidian.frameforge.privileged

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.net.Uri
import android.os.Binder
import android.os.Bundle
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.FrameForgeApp

class PrivilegedReceiverProvider : ContentProvider() {

    override fun onCreate(): Boolean = true

    override fun call(method: String, arg: String?, extras: Bundle?): Bundle? {
        val callerUid = Binder.getCallingUid()
        if (callerUid != 0 && callerUid != 2000) {
            throw SecurityException("Untrusted privileged daemon caller")
        }
        if (method != METHOD_REGISTER_DAEMON) {
            throw IllegalArgumentException("Unsupported provider method")
        }
        val daemon = extras?.getBinder(KEY_DAEMON_BINDER)
            ?: throw IllegalArgumentException("Missing daemon binder")
        val daemonVersion = extras.getInt(KEY_DAEMON_VERSION, 0)
        val application = context?.applicationContext as? FrameForgeApp
            ?: throw IllegalStateException("Application not initialized")
        application.container.privilegedBridge.registerDaemon(daemon, daemonVersion)
        return Bundle().apply {
            putBinder(KEY_HOST_CALLBACK, Binder())
            putInt(KEY_HOST_VERSION, BuildConfig.VERSION_CODE)
        }
    }

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?
    ): Cursor? = null

    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?
    ): Int = 0

    companion object {
        const val METHOD_REGISTER_DAEMON = "register_daemon"
        const val KEY_DAEMON_BINDER = "daemon_binder"
        const val KEY_HOST_CALLBACK = "host_callback"
        const val KEY_DAEMON_VERSION = "daemon_version_code"
        const val KEY_HOST_VERSION = "host_version_code"
    }
}
