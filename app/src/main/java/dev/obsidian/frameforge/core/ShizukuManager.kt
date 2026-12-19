package dev.obsidian.frameforge.core

import android.content.ComponentName
import android.content.Context
import android.content.ServiceConnection
import android.content.pm.PackageManager
import android.os.IBinder
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.shizuku.FrameForgeUserService
import dev.obsidian.frameforge.shizuku.IFrameForgePrivilegedService
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import rikka.shizuku.Shizuku
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

enum class ShizukuPermission {
    GRANTED,
    NOT_REQUESTED,
    DENIED,
    UNAVAILABLE
}

enum class ShizukuServiceStatus {
    UNAVAILABLE,
    PERMISSION_REQUIRED,
    BINDING,
    CONNECTED,
    DISCONNECTED,
    ERROR
}

data class ShizukuConnectionState(
    val installed: Boolean = false,
    val running: Boolean = false,
    val permission: ShizukuPermission = ShizukuPermission.UNAVAILABLE,
    val serviceStatus: ShizukuServiceStatus = ShizukuServiceStatus.UNAVAILABLE,
    val privilegedUid: Int = -1
) {
    val ready: Boolean
        get() = serviceStatus == ShizukuServiceStatus.CONNECTED

    val privilegeLabel: String
        get() = when (privilegedUid) {
            0 -> "Root"
            2000 -> "ADB 2000"
            else -> "Service"
        }
}

class ShizukuManager(
    context: Context
) {

    private val appContext = context.applicationContext
    private val mutableState = MutableStateFlow(ShizukuConnectionState())
    val state: StateFlow<ShizukuConnectionState> = mutableState.asStateFlow()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serviceReference = AtomicReference<IFrameForgePrivilegedService?>(null)
    private val binding = AtomicBoolean(false)
    private var permissionDenied = false

    private val userServiceArgs = Shizuku.UserServiceArgs(
        ComponentName(appContext, FrameForgeUserService::class.java)
    )
        .daemon(false)
        .tag(SERVICE_TAG)
        .processNameSuffix(PROCESS_SUFFIX)
        .debuggable(BuildConfig.DEBUG)
        .version(BuildConfig.VERSION_CODE)

    private val serviceConnection = object : ServiceConnection {
        override fun onServiceConnected(name: ComponentName?, service: IBinder?) {
            binding.set(false)
            val remote = service?.let { IFrameForgePrivilegedService.Stub.asInterface(it) }
            if (remote == null) {
                serviceReference.set(null)
                mutableState.update {
                    it.copy(serviceStatus = ShizukuServiceStatus.ERROR, privilegedUid = -1)
                }
                return
            }
            val uid = runCatching { remote.privilegedUid }.getOrNull()
            if (uid == null) {
                serviceReference.set(null)
                mutableState.update {
                    it.copy(serviceStatus = ShizukuServiceStatus.ERROR, privilegedUid = -1)
                }
                return
            }
            serviceReference.set(remote)
            mutableState.update {
                it.copy(
                    serviceStatus = ShizukuServiceStatus.CONNECTED,
                    privilegedUid = uid
                )
            }
        }

        override fun onServiceDisconnected(name: ComponentName?) {
            binding.set(false)
            serviceReference.set(null)
            mutableState.update {
                it.copy(
                    serviceStatus = ShizukuServiceStatus.DISCONNECTED,
                    privilegedUid = -1
                )
            }
        }
    }

    private val binderReceivedListener = Shizuku.OnBinderReceivedListener {
        permissionDenied = false
        refresh()
    }

    private val binderDeadListener = Shizuku.OnBinderDeadListener {
        permissionDenied = false
        serviceReference.set(null)
        binding.set(false)
        runCatching {
            Shizuku.unbindUserService(userServiceArgs, serviceConnection, true)
        }
        mutableState.update {
            it.copy(
                running = false,
                permission = ShizukuPermission.UNAVAILABLE,
                serviceStatus = ShizukuServiceStatus.UNAVAILABLE,
                privilegedUid = -1
            )
        }
    }

    private val permissionResultListener = Shizuku.OnRequestPermissionResultListener { requestCode, grantResult ->
        if (requestCode == REQUEST_CODE) {
            permissionDenied = grantResult != PackageManager.PERMISSION_GRANTED
            refresh()
        }
    }

    init {
        Shizuku.addBinderReceivedListenerSticky(binderReceivedListener)
        Shizuku.addBinderDeadListener(binderDeadListener)
        Shizuku.addRequestPermissionResultListener(permissionResultListener)
        refresh()
    }

    fun refresh() {
        scope.launch { refreshNow() }
    }

    private fun refreshNow() {
        val installed = isInstalled()
        val running = runCatching { Shizuku.pingBinder() }.getOrDefault(false)
        val preV11 = running && runCatching { Shizuku.isPreV11() }.getOrDefault(false)
        val granted = running && (
            preV11 || runCatching {
                Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
            )
        val permission = when {
            !running -> ShizukuPermission.UNAVAILABLE
            granted -> ShizukuPermission.GRANTED
            permissionDenied -> ShizukuPermission.DENIED
            else -> ShizukuPermission.NOT_REQUESTED
        }
        val remote = serviceReference.get()
        val status = when {
            !running -> ShizukuServiceStatus.UNAVAILABLE
            !granted -> ShizukuServiceStatus.PERMISSION_REQUIRED
            remote != null -> ShizukuServiceStatus.CONNECTED
            binding.get() -> ShizukuServiceStatus.BINDING
            else -> ShizukuServiceStatus.DISCONNECTED
        }
        mutableState.update { current ->
            current.copy(
                installed = installed,
                running = running,
                permission = permission,
                serviceStatus = status,
                privilegedUid = if (remote != null) current.privilegedUid else -1
            )
        }
        if (running && granted) {
            ensureServiceBound()
        }
    }

    fun requestPermission() {
        scope.launch {
            if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
                refreshNow()
                return@launch
            }
            if (runCatching { Shizuku.isPreV11() }.getOrDefault(false)) {
                refreshNow()
                return@launch
            }
            if (hasPermission()) {
                refreshNow()
                return@launch
            }
            runCatching { Shizuku.requestPermission(REQUEST_CODE) }
        }
    }

    fun service(): IFrameForgePrivilegedService? = serviceReference.get()

    private fun ensureServiceBound() {
        if (serviceReference.get() != null || binding.get()) {
            return
        }
        if (!runCatching { Shizuku.pingBinder() }.getOrDefault(false)) {
            return
        }
        if (runCatching { Shizuku.isPreV11() }.getOrDefault(false)) {
            mutableState.update { it.copy(serviceStatus = ShizukuServiceStatus.ERROR) }
            return
        }
        if (!hasPermission()) {
            return
        }

        binding.set(true)
        mutableState.update { it.copy(serviceStatus = ShizukuServiceStatus.BINDING) }
        runCatching {
            Shizuku.bindUserService(userServiceArgs, serviceConnection)
        }.onFailure {
            binding.set(false)
            mutableState.update { it.copy(serviceStatus = ShizukuServiceStatus.ERROR) }
        }
    }

    private fun hasPermission(): Boolean = runCatching {
        Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED
    }.getOrDefault(false)

    private fun isInstalled(): Boolean = runCatching {
        appContext.packageManager.getPackageInfo(SHIZUKU_PACKAGE, 0)
    }.isSuccess

    companion object {
        const val REQUEST_CODE = 4213
        private const val SHIZUKU_PACKAGE = "moe.shizuku.privileged.api"
        private const val SERVICE_TAG = "frameforge.privileged.v2"
        private const val PROCESS_SUFFIX = "privileged"
    }
}
