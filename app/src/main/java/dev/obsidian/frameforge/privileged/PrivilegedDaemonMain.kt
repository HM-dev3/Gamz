package dev.obsidian.frameforge.privileged

import android.os.Bundle
import android.os.IBinder
import android.os.Looper
import android.util.Log
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.privileged.adb.AdbTlsShellClient
import dev.obsidian.frameforge.shizuku.FrameForgeUserService
import java.io.File
import java.io.RandomAccessFile
import java.lang.reflect.Field
import java.lang.reflect.InvocationTargetException

object PrivilegedDaemonMain {

    private const val TAG = "FrameForgeDaemon"
    private const val AUTHORITY = "dev.obsidian.frameforge.privileged"
    private const val RETRY_INTERVAL_MILLIS = 500L
    private const val LOCK_PATH = "/data/local/tmp/frameforge_privileged.lock"
    private const val PID_PATH = "/data/local/tmp/frameforge_privileged.pid"

    @Volatile
    private var hostCallback: IBinder? = null
    private var lockHandle: RandomAccessFile? = null

    @JvmStatic
    fun main(args: Array<String>) {
        if (!acquireSingletonLock()) {
            Log.i(TAG, "Privileged daemon already resident; exiting duplicate")
            return
        }
        runCatching { File(PID_PATH).writeText(android.os.Process.myPid().toString()) }
        Looper.prepareMainLooper()
        runCatching { DeviceCapabilities.probeOnce() }
            .onFailure { error -> Log.w(TAG, "capability probe failed: ${error.message}") }
        Log.i(TAG, "capabilities ${DeviceCapabilities.describe()}")
        val service = FrameForgeUserService()
        Thread({ registerLoop(service) }, "frameforge-register").start()
        Looper.loop()
    }

    private fun acquireSingletonLock(): Boolean {
        return runCatching {
            val file = RandomAccessFile(File(LOCK_PATH), "rw")
            val lock = file.channel.tryLock()
            if (lock == null) {
                file.close()
                false
            } else {
                lockHandle = file
                true
            }
        }.getOrDefault(true)
    }

    private fun registerLoop(daemonBinder: IBinder) {
        var attempt = 0
        while (true) {
            val registered = runCatching { registerWithApp(daemonBinder) }
                .onFailure { error -> Log.e(TAG, "Provider registration failed", error) }
                .getOrDefault(false)
            if (registered) {
                Log.i(TAG, "Privileged daemon registered with UID ${android.os.Process.myUid()}")
                return
            }
            attempt += 1
            if (attempt == 1 || attempt % 20 == 0) {
                Log.w(TAG, "Waiting for GameZ host process attempt=$attempt")
            }
            runCatching { Thread.sleep(RETRY_INTERVAL_MILLIS) }
        }
    }

    private fun registerWithApp(daemonBinder: IBinder): Boolean {
        val handle = externalProvider() ?: return false
        try {
            val extras = Bundle().apply {
                putBinder(PrivilegedReceiverProvider.KEY_DAEMON_BINDER, daemonBinder)
                putInt(PrivilegedReceiverProvider.KEY_DAEMON_VERSION, BuildConfig.VERSION_CODE)
            }
            val attributionSource = buildAttributionSource()
            val call = handle.provider.javaClass.methods.firstOrNull { method ->
                method.name == "call" &&
                    method.parameterTypes.size == 5 &&
                    method.parameterTypes[0].name == "android.content.AttributionSource" &&
                    method.parameterTypes[1] == String::class.java &&
                    method.parameterTypes[2] == String::class.java &&
                    method.parameterTypes[3] == String::class.java &&
                    method.parameterTypes[4] == Bundle::class.java
            } ?: return false
            val result = call.invoke(
                handle.provider,
                attributionSource,
                AUTHORITY,
                PrivilegedReceiverProvider.METHOD_REGISTER_DAEMON,
                null,
                extras
            ) as? Bundle ?: return false
            val hostVersion = result.getInt(PrivilegedReceiverProvider.KEY_HOST_VERSION, 0)
            if (hostVersion > BuildConfig.VERSION_CODE) {
                Log.i(TAG, "Host version $hostVersion newer than daemon ${BuildConfig.VERSION_CODE}; handing off")
                runCatching { lockHandle?.close() }
                lockHandle = null
                runCatching { File(LOCK_PATH).delete() }
                runCatching { File(PID_PATH).delete() }
                runCatching {
                    ProcessBuilder("sh", "-c", AdbTlsShellClient.DAEMON_LAUNCH_ONLY).start()
                }.onFailure { error ->
                    Log.w(TAG, "daemon handoff launch failed: ${error.message}")
                }
                handle.close()
                System.exit(0)
            }
            val callback = result.getBinder(PrivilegedReceiverProvider.KEY_HOST_CALLBACK)
                ?: return false
            hostCallback = callback
            callback.linkToDeath(object : IBinder.DeathRecipient {
                override fun binderDied() {
                    Log.i(TAG, "Host process released; staying resident for re-registration")
                    hostCallback = null
                    Thread({ registerLoop(daemonBinder) }, "frameforge-reregister").start()
                }
            }, 0)
            return true
        } catch (error: InvocationTargetException) {
            throw error.targetException
        } finally {
            handle.close()
        }
    }

    private fun buildAttributionSource(): Any {
        val builderClass = Class.forName("android.content.AttributionSource\$Builder")
        val builder = builderClass
            .getConstructor(Int::class.javaPrimitiveType)
            .newInstance(android.os.Process.myUid())
        val packageName = if (android.os.Process.myUid() == 2000) {
            "com.android.shell"
        } else {
            "android"
        }
        builderClass.getMethod("setPackageName", String::class.java)
            .invoke(builder, packageName)
        return builderClass.getMethod("build").invoke(builder)
    }

    private fun externalProvider(): ProviderHandle? {
        return runCatching {
            val serviceManagerClass = Class.forName("android.os.ServiceManager")
            val getService = serviceManagerClass.getDeclaredMethod("getService", String::class.java)
            val activityBinder = getService.invoke(null, "activity") as IBinder
            val activityManagerClass = Class.forName("android.app.IActivityManager")
            val stubClass = Class.forName("android.app.IActivityManager\$Stub")
            val activityManager = stubClass
                .getMethod("asInterface", IBinder::class.java)
                .invoke(null, activityBinder) ?: return null
            val getContentProvider = activityManagerClass.getMethod(
                "getContentProviderExternal",
                String::class.java,
                Int::class.javaPrimitiveType,
                IBinder::class.java,
                String::class.java
            )
            val holder = getContentProvider.invoke(activityManager, AUTHORITY, 0, null, "frameforge")
                ?: return null
            val providerField: Field = holder.javaClass.getField("provider")
            val provider = providerField.get(holder) ?: return null
            ProviderHandle(activityManager, provider)
        }.onFailure { error ->
            Log.e(TAG, "Unable to acquire external provider", error)
        }.getOrNull()
    }

    private data class ProviderHandle(
        val activityManager: Any,
        val provider: Any
    ) {
        fun close() {
            runCatching {
                val remove = activityManager.javaClass.getMethod(
                    "removeContentProviderExternalAsUser",
                    String::class.java,
                    IBinder::class.java,
                    Int::class.javaPrimitiveType
                )
                remove.invoke(activityManager, AUTHORITY, null, 0)
            }
        }
    }
}
