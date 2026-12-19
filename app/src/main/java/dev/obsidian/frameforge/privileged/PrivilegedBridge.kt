package dev.obsidian.frameforge.privileged

import android.content.Context
import android.os.IBinder
import android.os.SystemClock
import android.util.Log
import dev.obsidian.frameforge.BuildConfig
import dev.obsidian.frameforge.core.ShizukuManager
import dev.obsidian.frameforge.core.ShizukuServiceStatus
import dev.obsidian.frameforge.privileged.adb.AdbEndpoint
import dev.obsidian.frameforge.privileged.adb.AdbKeyManager
import dev.obsidian.frameforge.privileged.adb.AdbPairingClient
import dev.obsidian.frameforge.privileged.adb.AdbTlsShellClient
import dev.obsidian.frameforge.privileged.adb.PairingErrors
import dev.obsidian.frameforge.privileged.adb.PairingInputParser
import dev.obsidian.frameforge.privileged.adb.PairingOutcome
import dev.obsidian.frameforge.privileged.adb.ShellOutcome
import dev.obsidian.frameforge.privileged.adb.WirelessAdbDiscovery
import dev.obsidian.frameforge.shizuku.IFrameForgePrivilegedService
import java.io.File
import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class PrivilegedTransport {
    NONE,
    WIRELESS_ADB,
    LOCAL_ADB,
    ROOT,
    SHIZUKU
}

enum class EngineConnectionStatus {
    IDLE,
    DISCOVERING,
    PAIRING,
    CONNECTING,
    CONNECTED,
    ERROR
}

data class PrivilegedEngineState(
    val connectionStatus: EngineConnectionStatus = EngineConnectionStatus.IDLE,
    val transport: PrivilegedTransport = PrivilegedTransport.NONE,
    val privilegedUid: Int = -1,
    val message: String = "Activate Engine",
    val pairingEndpoint: AdbEndpoint? = null,
    val connectEndpoint: AdbEndpoint? = null,
    val paired: Boolean = false,
    val rootAvailable: Boolean = false,
    val lastError: String = "",
    val daemonVersionCode: Int = 0,
    val daemonOutdated: Boolean = false
) {
    val connected: Boolean
        get() = connectionStatus == EngineConnectionStatus.CONNECTED

    val busy: Boolean
        get() = connectionStatus == EngineConnectionStatus.PAIRING ||
            connectionStatus == EngineConnectionStatus.CONNECTING

    val engineLabel: String
        get() = when {
            !connected -> "Activate Engine"
            transport == PrivilegedTransport.ROOT || privilegedUid == 0 -> "Engine • Root"
            privilegedUid == 2000 -> "Engine • ADB 2000"
            else -> "Engine • Active"
        }
}

class PrivilegedBridge(
    context: Context,
    private val shizukuManager: ShizukuManager,
    val keyManager: AdbKeyManager,
    private val discovery: WirelessAdbDiscovery,
    private val notificationHelper: PairingNotificationHelper
) {

    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val serviceReference = AtomicReference<IFrameForgePrivilegedService?>(null)
    private val autoConnectGuard = AtomicBoolean(false)
    private val pairingClient = AdbPairingClient()
    private val shellClient = AdbTlsShellClient()
    private val statePreferences = appContext.getSharedPreferences("gamez_engine_state", Context.MODE_PRIVATE)
    private val mutableState = MutableStateFlow(PrivilegedEngineState())
    val state: StateFlow<PrivilegedEngineState> = mutableState.asStateFlow()

    private var pendingTransport = PrivilegedTransport.NONE
    private var autoAttemptKey: String? = null
    private var lastNotifiedPairingKey: String? = null
    private var lastDiscoveryRestartAt = 0L
    @Volatile
    private var pairingSuppressAuto = false
    @Volatile
    private var staleUpgradeLastAttemptAtMs = 0L
    @Volatile
    private var localStaleUpgradeAttempted = false

    var armed: Boolean
        get() = statePreferences.getBoolean(KEY_ARMED, false)
        private set(value) {
            statePreferences.edit().putBoolean(KEY_ARMED, value).apply()
        }

    val pcAdbCommand: String
        get() = AdbTlsShellClient.PC_ADB_COMMAND

    val wirelessSupported: Boolean
        get() = android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.R

    init {
        scope.launch {
            discovery.state.collect { discoveryState ->
                val pairingEndpoint = discoveryState.pairingEndpoint
                val pairingKey = pairingEndpoint?.let { it.host + ":" + it.port }
                val freshPairing = pairingKey != null && pairingKey != lastNotifiedPairingKey
                mutableState.update { current ->
                    val status = when {
                        current.connected -> current.connectionStatus
                        current.busy -> current.connectionStatus
                        freshPairing -> EngineConnectionStatus.DISCOVERING
                        current.connectionStatus == EngineConnectionStatus.ERROR -> EngineConnectionStatus.ERROR
                        else -> EngineConnectionStatus.DISCOVERING
                    }
                    current.copy(
                        connectionStatus = status,
                        pairingEndpoint = pairingEndpoint,
                        connectEndpoint = discoveryState.connectEndpoint,
                        paired = keyManager.isPaired,
                        message = when {
                            current.connected -> current.message
                            current.busy -> current.message
                            current.connectionStatus == EngineConnectionStatus.ERROR && !freshPairing -> current.message
                            pairingEndpoint != null -> "Pairing port detected"
                            discoveryState.connectEndpoint != null -> "Connect port detected"
                            else -> discoveryState.message
                        }
                    )
                }
                if (pairingEndpoint != null && pairingKey != null) {
                    if (freshPairing) {
                        lastNotifiedPairingKey = pairingKey
                        notificationHelper.showPairingCodeNotification(pairingEndpoint)
                    }
                } else if (lastNotifiedPairingKey != null) {
                    lastNotifiedPairingKey = null
                    val current = mutableState.value
                    if (!current.connected && !current.busy && !keyManager.isPaired) {
                        notificationHelper.showPairingClosedNotification()
                    }
                }
                val connectEndpoint = discoveryState.connectEndpoint
                if (connectEndpoint != null &&
                    !pairingSuppressAuto &&
                    keyManager.isPaired &&
                    mutableState.value.connected &&
                    mutableState.value.daemonOutdated
                ) {
                    tryUpgradeStaleDaemon(connectEndpoint)
                } else if (connectEndpoint != null &&
                    !pairingSuppressAuto &&
                    !autoConnectGuard.get() &&
                    keyManager.isPaired &&
                    serviceReference.get() == null &&
                    !mutableState.value.busy &&
                    !mutableState.value.connected
                ) {
                    val key = connectEndpoint.host + ":" + connectEndpoint.port
                    if (key != autoAttemptKey) {
                        autoAttemptKey = key
                        autoConnect()
                    }
                }
            }
        }
        scope.launch {
            shizukuManager.state.collect { shizukuState ->
                val local = serviceReference.get()
                if (local == null &&
                    shizukuState.serviceStatus == ShizukuServiceStatus.CONNECTED &&
                    pendingTransport != PrivilegedTransport.WIRELESS_ADB &&
                    pendingTransport != PrivilegedTransport.ROOT &&
                    pendingTransport != PrivilegedTransport.LOCAL_ADB
                ) {
                    val service = shizukuManager.service()
                    if (service != null) {
                        mutableState.update {
                            it.copy(
                                connectionStatus = EngineConnectionStatus.CONNECTED,
                                transport = PrivilegedTransport.SHIZUKU,
                                privilegedUid = shizukuState.privilegedUid,
                                message = "Shizuku privileged service connected",
                                paired = keyManager.isPaired
                            )
                        }
                    }
                }
            }
        }
        scope.launch {
            val root = detectRoot()
            mutableState.update { it.copy(rootAvailable = root) }
        }
        scope.launch {
            while (isActive) {
                delay(RECONNECT_WATCHDOG_MILLIS)
                if (!armed) {
                    continue
                }
                if (pairingSuppressAuto) {
                    continue
                }
                val current = mutableState.value
                if (current.connected && current.daemonOutdated && keyManager.isPaired && !autoConnectGuard.get()) {
                    val endpoint = discovery.state.value.connectEndpoint ?: current.connectEndpoint
                    if (endpoint == null) {
                        val now = SystemClock.elapsedRealtime()
                        if (now - lastDiscoveryRestartAt >= DISCOVERY_RESTART_MILLIS) {
                            lastDiscoveryRestartAt = now
                            runCatching { discovery.restart() }
                        }
                    } else {
                        tryUpgradeStaleDaemon(endpoint)
                    }
                    continue
                }
                if (current.connected || current.busy || !keyManager.isPaired) {
                    continue
                }
                val endpoint = discovery.state.value.connectEndpoint
                if (endpoint == null) {
                    val now = SystemClock.elapsedRealtime()
                    if (now - lastDiscoveryRestartAt >= DISCOVERY_RESTART_MILLIS) {
                        lastDiscoveryRestartAt = now
                        runCatching { discovery.restart() }
                    }
                    continue
                }
                runCatching { autoConnect() }
            }
        }
    }

    fun onAppForeground() {
        scope.launch {
            runCatching { discovery.start() }
            if (!armed) {
                return@launch
            }
            if (mutableState.value.connected || mutableState.value.busy || !keyManager.isPaired) {
                if (mutableState.value.connected && mutableState.value.daemonOutdated && keyManager.isPaired) {
                    val endpoint = discovery.state.value.connectEndpoint ?: mutableState.value.connectEndpoint
                    if (endpoint != null) {
                        tryUpgradeStaleDaemon(endpoint)
                    }
                }
                if (serviceReference.get() != null) {
                    runCatching { applyPersistence(serviceReference.get()) }
                }
                return@launch
            }
            val endpoint = discovery.state.value.connectEndpoint
            if (endpoint != null) {
                runCatching { autoConnect() }
            }
        }
    }

    fun disarm() {
        armed = false
        autoAttemptKey = null
    }

    private fun arm() {
        if (!armed) {
            armed = true
        }
    }

    private fun applyPersistence(service: IFrameForgePrivilegedService?) {
        if (service == null) {
            return
        }
        runCatching { service.applyPersistence() }
            .onFailure { error -> Log.w("ForgeEngine", "persistence apply failed: ${error.message}") }
    }

    fun startDiscovery() {
        if (!mutableState.value.connected &&
            !mutableState.value.busy &&
            mutableState.value.connectionStatus != EngineConnectionStatus.ERROR
        ) {
            mutableState.update {
                it.copy(connectionStatus = EngineConnectionStatus.DISCOVERING)
            }
        }
        scope.launch { runCatching { discovery.start() } }
    }

    fun stopDiscovery() {
        scope.launch { runCatching { discovery.stop() } }
    }

    fun startPairingNotification() {
        notificationHelper.startPairingFlow()
        val endpoint = discovery.state.value.pairingEndpoint ?: mutableState.value.pairingEndpoint
        if (endpoint != null) {
            lastNotifiedPairingKey = endpoint.host + ":" + endpoint.port
            notificationHelper.showPairingCodeNotification(endpoint)
        } else {
            lastNotifiedPairingKey = null
            notificationHelper.showPairingClosedNotification()
        }
        scope.launch {
            runCatching { discovery.restart() }
            delay(1200L)
            val fresh = discovery.state.value.pairingEndpoint ?: mutableState.value.pairingEndpoint
            if (fresh != null) {
                val key = fresh.host + ":" + fresh.port
                if (key != lastNotifiedPairingKey) {
                    lastNotifiedPairingKey = key
                    notificationHelper.showPairingCodeNotification(fresh)
                }
            }
        }
    }

    fun submitNotificationReply(rawInput: String) {
        notificationHelper.ensureForeground()
        handlePairingInput(rawInput, fromNotification = true)
    }

    fun pairAndActivate(pairingCode: String) {
        handlePairingInput(pairingCode, fromNotification = false)
    }

    fun pairWithManualPort(port: Int, codeInput: String) {
        if (!wirelessSupported) {
            reportFailure(null, "Wireless Debugging requires Android 11 or newer.", notificationHelper.isShown())
            return
        }
        if (mutableState.value.busy) {
            return
        }
        val parsed = PairingInputParser.parse(codeInput)
        if (!parsed.valid) {
            reportFailure(
                parsed.errorCode ?: PairingErrors.ERR_INVALID_CODE_FORMAT,
                parsed.errorDetail ?: "Invalid code format.",
                notificationHelper.isShown()
            )
            return
        }
        val effectivePort = parsed.port ?: port
        if (effectivePort !in 1..65535) {
            reportFailure(
                PairingErrors.ERR_INVALID_CODE_FORMAT,
                "Enter a valid port (1-65535) and 6-digit code.",
                notificationHelper.isShown()
            )
            return
        }
        val endpoint = AdbEndpoint(
            name = "manual",
            address = manualFallbackAddress(),
            port = effectivePort
        )
        startPairing(endpoint, parsed.code, notificationHelper.isShown())
    }

    private fun handlePairingInput(rawInput: String, fromNotification: Boolean) {
        if (!wirelessSupported) {
            reportFailure(null, "Wireless Debugging requires Android 11 or newer.", fromNotification)
            return
        }
        if (mutableState.value.busy) {
            return
        }
        val notify = fromNotification || notificationHelper.isShown()
        val parsed = PairingInputParser.parse(rawInput)
        if (!parsed.valid) {
            reportFailure(
                parsed.errorCode ?: PairingErrors.ERR_INVALID_CODE_FORMAT,
                parsed.errorDetail ?: "Invalid code format.",
                notify
            )
            return
        }
        val endpoint = if (parsed.port != null) {
            AdbEndpoint(
                name = "manual",
                address = manualFallbackAddress(),
                port = parsed.port
            )
        } else {
            discovery.state.value.pairingEndpoint ?: mutableState.value.pairingEndpoint
        }
        if (endpoint == null) {
            if (fromNotification) {
                reportFailure(
                    PairingErrors.ERR_DIALOG_CLOSED_CONN_REFUSED,
                    PairingErrors.CLOSED_DIALOG_GUIDANCE,
                    true
                )
            } else {
                reportFailure(
                    PairingErrors.ERR_NO_PAIRING_PORT,
                    "No fresh pairing port found — open Wireless Debugging → Pair device with pairing code and try again.",
                    notify
                )
            }
            return
        }
        startPairing(endpoint, parsed.code, notify)
    }

    private fun startPairing(endpoint: AdbEndpoint, code: String, notify: Boolean) {
        Log.i("ForgeEngine", "pair requested endpoint=${endpoint.host}:${endpoint.port} notify=$notify")
        pairingSuppressAuto = true
        pendingTransport = PrivilegedTransport.WIRELESS_ADB
        mutableState.update {
            it.copy(
                connectionStatus = EngineConnectionStatus.PAIRING,
                pairingEndpoint = endpoint,
                message = "Pairing on port ${endpoint.port}..."
            )
        }
        if (notify) {
            notificationHelper.showProgress("Pairing on port ${endpoint.port}...")
        }
        scope.launch {
            val outcome = runCatching {
                pairingClient.pair(endpoint.connectHosts(), endpoint.port, code, keyManager)
            }.getOrElse { error ->
                PairingOutcome(false, PairingErrors.ERR_UNKNOWN, error.message ?: "Pairing failed")
            }
            Log.i("ForgeEngine", "pair result=${outcome.success} code=${outcome.errorCode} msg=${outcome.message}")
            if (!outcome.success) {
                reportFailure(outcome.errorCode ?: PairingErrors.ERR_UNKNOWN, outcome.message, notify)
                return@launch
            }
            autoAttemptKey = null
            pairingSuppressAuto = false
            if (notify) {
                notificationHelper.showPairedStartingEngine()
            }
            mutableState.update {
                it.copy(
                    connectionStatus = EngineConnectionStatus.DISCOVERING,
                    paired = true,
                    message = "Paired · connecting to ADB TLS port"
                )
            }
            awaitConnectEndpointAndStart(notify)
        }
    }

    private suspend fun awaitConnectEndpointAndStart(notify: Boolean) {
        val activeService = serviceReference.get()
        if (activeService != null) {
            val uid = runCatching { activeService.privilegedUid }.getOrDefault(-1)
            mutableState.update {
                it.copy(
                    connectionStatus = EngineConnectionStatus.CONNECTED,
                    transport = PrivilegedTransport.WIRELESS_ADB,
                    privilegedUid = if (uid >= 0) uid else it.privilegedUid,
                    message = "Privileged engine connected",
                    paired = true
                )
            }
            arm()
            if (notify || notificationHelper.isShown()) {
                notificationHelper.showEngineActive()
            }
            return
        }
        val startedAt = SystemClock.elapsedRealtime()
        var endpoint = discovery.state.value.connectEndpoint ?: mutableState.value.connectEndpoint
        var restarts = 0
        while (endpoint == null && SystemClock.elapsedRealtime() - startedAt < CONNECT_ENDPOINT_TIMEOUT_MILLIS) {
            delay(400L)
            endpoint = discovery.state.value.connectEndpoint ?: mutableState.value.connectEndpoint
            val elapsed = SystemClock.elapsedRealtime() - startedAt
            if (endpoint == null && restarts == 0 && elapsed >= 3000L) {
                restarts = 1
                runCatching { discovery.restart() }
            } else if (endpoint == null && restarts == 1 && elapsed >= 7000L) {
                restarts = 2
                runCatching { discovery.restart() }
            }
        }
        if (endpoint == null) {
            reportFailure(
                PairingErrors.ERR_CONNECT_PORT_NOT_FOUND,
                "Paired, but no Wireless Debugging connect port was found — keep Wireless Debugging on and tap Auto-Connect.",
                notify
            )
            return
        }
        autoConnect()
    }

    fun autoConnect() {
        pairingSuppressAuto = false
        if (!wirelessSupported) {
            fail("Wireless Debugging requires Android 11 or newer")
            return
        }
        if (!keyManager.isPaired) {
            reportFailure(
                PairingErrors.ERR_CONNECT_PORT_NOT_FOUND,
                "Pair with Wireless Debugging first.",
                notificationHelper.isShown()
            )
            return
        }
        if (mutableState.value.busy || mutableState.value.connected) {
            return
        }
        val endpoint = mutableState.value.connectEndpoint ?: discovery.state.value.connectEndpoint
        if (endpoint == null) {
            runCatching { discovery.restart() }
            mutableState.update {
                it.copy(message = "Searching for Wireless Debugging connect port — or enter the port manually below")
            }
            return
        }
        connectToEndpoint(endpoint)
    }

    fun connectWithManualPort(rawInput: String) {
        pairingSuppressAuto = false
        if (!wirelessSupported) {
            fail("Wireless Debugging requires Android 11 or newer")
            return
        }
        if (!keyManager.isPaired) {
            reportFailure(
                PairingErrors.ERR_CONNECT_PORT_NOT_FOUND,
                "Pair with Wireless Debugging first.",
                notificationHelper.isShown()
            )
            return
        }
        if (mutableState.value.busy || mutableState.value.connected) {
            return
        }
        val parsed = parseManualConnectInput(rawInput)
        if (parsed == null) {
            reportFailure(
                PairingErrors.ERR_INVALID_CODE_FORMAT,
                "Enter a valid connect port (e.g. 41823) or IP:PORT from the Wireless Debugging screen.",
                notificationHelper.isShown()
            )
            return
        }
        val host = parsed.first
        val port = parsed.second
        val address = if (host != null) {
            runCatching { InetAddress.getByName(host) }.getOrNull() ?: manualFallbackAddress()
        } else {
            manualFallbackAddress()
        }
        val endpoint = AdbEndpoint(name = "manual-connect", address = address, port = port)
        connectToEndpoint(endpoint)
    }

    private fun connectToEndpoint(endpoint: AdbEndpoint) {
        if (!autoConnectGuard.compareAndSet(false, true)) {
            return
        }
        val notify = notificationHelper.isShown()
        pendingTransport = PrivilegedTransport.WIRELESS_ADB
        mutableState.update {
            it.copy(
                connectionStatus = EngineConnectionStatus.CONNECTING,
                connectEndpoint = endpoint,
                message = "Starting privileged daemon over ADB TLS"
            )
        }
        scope.launch {
            try {
                val outcome = runCatching {
                    shellClient.startDaemon(endpoint.connectHosts(), endpoint.port, true, keyManager)
                }.getOrElse { error ->
                    ShellOutcome(
                        false,
                        PairingErrors.ERR_DAEMON_START_BLOCKED,
                        error.message ?: "ADB shell failed"
                    )
                }
                if (!outcome.success) {
                    pendingTransport = PrivilegedTransport.NONE
                    autoAttemptKey = null
                    if (outcome.errorCode == PairingErrors.ERR_PAIRING_REVOKED) {
                        keyManager.clearPaired()
                        mutableState.update { it.copy(paired = false) }
                    }
                    reportFailure(
                        outcome.errorCode ?: PairingErrors.ERR_DAEMON_START_BLOCKED,
                        outcome.message,
                        notify
                    )
                    scheduleDiscoveryRefresh()
                    return@launch
                }
                awaitDaemonRegistration()
            } finally {
                autoConnectGuard.set(false)
            }
        }
    }

    private fun scheduleDiscoveryRefresh() {
        scope.launch {
            delay(DISCOVERY_REFRESH_DELAY_MILLIS)
            if (!mutableState.value.connected) {
                lastDiscoveryRestartAt = SystemClock.elapsedRealtime()
                runCatching { discovery.restart() }
            }
        }
    }

    fun activateLocalAdb() {
        if (mutableState.value.busy) {
            return
        }
        pendingTransport = PrivilegedTransport.LOCAL_ADB
        mutableState.update {
            it.copy(
                connectionStatus = EngineConnectionStatus.CONNECTING,
                message = "Starting privileged daemon over localhost ADB"
            )
        }
        scope.launch {
            val outcome = shellClient.startDaemon(listOf("127.0.0.1"), 5555, false, keyManager)
            if (!outcome.success) {
                pendingTransport = PrivilegedTransport.NONE
                fail(outcome.message)
                return@launch
            }
            awaitDaemonRegistration()
        }
    }

    fun activateRoot() {
        if (mutableState.value.busy) {
            return
        }
        pendingTransport = PrivilegedTransport.ROOT
        mutableState.update {
            it.copy(
                connectionStatus = EngineConnectionStatus.CONNECTING,
                message = "Starting privileged daemon with su"
            )
        }
        scope.launch {
            val started = startRootDaemon()
            if (!started) {
                pendingTransport = PrivilegedTransport.NONE
                fail("Root daemon launch failed")
                return@launch
            }
            awaitDaemonRegistration()
        }
    }

    private fun tryUpgradeStaleDaemon(endpoint: AdbEndpoint) {
        val now = SystemClock.elapsedRealtime()
        if (staleUpgradeLastAttemptAtMs > 0L && now - staleUpgradeLastAttemptAtMs < STALE_UPGRADE_COOLDOWN_MILLIS) {
            return
        }
        if (!autoConnectGuard.compareAndSet(false, true)) {
            return
        }
        staleUpgradeLastAttemptAtMs = now
        val key = endpoint.host + ":" + endpoint.port
        Log.i("ForgeEngine", "upgrading outdated daemon via $key")
        scope.launch {
            try {
                val outcome = runCatching {
                    shellClient.startDaemon(endpoint.connectHosts(), endpoint.port, true, keyManager)
                }.getOrElse { error ->
                    ShellOutcome(false, PairingErrors.ERR_DAEMON_START_BLOCKED, error.message ?: "ADB shell failed")
                }
                if (!outcome.success && outcome.errorCode == PairingErrors.ERR_PAIRING_REVOKED) {
                    keyManager.clearPaired()
                    mutableState.update { it.copy(paired = false, lastError = outcome.message) }
                }
            } finally {
                autoConnectGuard.set(false)
            }
        }
    }

    fun registerDaemon(binder: IBinder, daemonVersion: Int = 0) {
        val service = IFrameForgePrivilegedService.Stub.asInterface(binder)
        val uid = runCatching { service.privilegedUid }.getOrDefault(-1)
        if (uid < 0) {
            reportFailure(
                PairingErrors.ERR_DAEMON_START_BLOCKED,
                "Daemon binder did not report a privileged UID.",
                notificationHelper.isShown()
            )
            return
        }
        serviceReference.set(service)
        pairingSuppressAuto = false
        val outdated = daemonVersion < BuildConfig.VERSION_CODE
        if (!outdated) {
            staleUpgradeLastAttemptAtMs = 0L
            localStaleUpgradeAttempted = false
        }
        val transport = when {
            pendingTransport != PrivilegedTransport.NONE -> pendingTransport
            keyManager.isPaired -> PrivilegedTransport.WIRELESS_ADB
            else -> PrivilegedTransport.LOCAL_ADB
        }
        mutableState.update {
            it.copy(
                connectionStatus = EngineConnectionStatus.CONNECTED,
                transport = transport,
                privilegedUid = uid,
                message = if (outdated) "Engine updated — upgrading background daemon" else "Privileged engine connected",
                paired = keyManager.isPaired,
                lastError = "",
                daemonVersionCode = daemonVersion,
                daemonOutdated = outdated
            )
        }
        if (outdated) {
            if (keyManager.isPaired) {
                val endpoint = discovery.state.value.connectEndpoint ?: mutableState.value.connectEndpoint
                if (endpoint != null) {
                    tryUpgradeStaleDaemon(endpoint)
                }
            } else if (!localStaleUpgradeAttempted) {
                localStaleUpgradeAttempted = true
                scope.launch {
                    val outcome = runCatching {
                        shellClient.startDaemon(listOf("127.0.0.1"), 5555, false, keyManager)
                    }.getOrNull()
                    if (outcome == null || !outcome.success) {
                        mutableState.update { current ->
                            if (current.daemonOutdated && !keyManager.isPaired) {
                                current.copy(
                                    message = "Engine updated — re-run PC ADB command (or pair Wireless Debugging) to update daemon"
                                )
                            } else {
                                current
                            }
                        }
                    }
                }
            } else {
                mutableState.update { current ->
                    current.copy(
                        message = "Engine updated — re-run PC ADB command (or pair Wireless Debugging) to update daemon"
                    )
                }
            }
        }
        if (notificationHelper.isShown()) {
            notificationHelper.showEngineActive()
        }
        scope.launch {
            applyPersistence(service)
        }
        runCatching {
            binder.linkToDeath({
                if (serviceReference.compareAndSet(service, null)) {
                    pendingTransport = PrivilegedTransport.NONE
                    autoAttemptKey = null
                    mutableState.update { current ->
                        current.copy(
                            connectionStatus = if (armed) EngineConnectionStatus.DISCOVERING else EngineConnectionStatus.IDLE,
                            transport = PrivilegedTransport.NONE,
                            privilegedUid = -1,
                            message = if (armed) "Reattaching privileged daemon" else "Privileged daemon exited"
                        )
                    }
                    if (armed) {
                        lastDiscoveryRestartAt = 0L
                        runCatching { discovery.restart() }
                    }
                }
            }, 0)
        }
    }

    fun service(): IFrameForgePrivilegedService? =
        serviceReference.get() ?: shizukuManager.service()

    private suspend fun awaitDaemonRegistration() {
        delay(DAEMON_REGISTRATION_TIMEOUT_MILLIS)
        if (serviceReference.get() == null &&
            mutableState.value.connectionStatus == EngineConnectionStatus.CONNECTING
        ) {
            pendingTransport = PrivilegedTransport.NONE
            autoAttemptKey = null
            reportFailure(
                PairingErrors.ERR_DAEMON_START_BLOCKED,
                "Paired, but the UID 2000 daemon did not start — keep Wireless Debugging on and tap Auto-Connect.",
                notificationHelper.isShown()
            )
            scheduleDiscoveryRefresh()
        } else if (serviceReference.get() != null) {
            arm()
            if (notificationHelper.isShown()) {
                notificationHelper.showEngineActive()
            }
        }
    }

    fun armEngine() {
        arm()
    }

    private fun startRootDaemon(): Boolean {
        return runCatching {
            val process = ProcessBuilder("su", "-c", AdbTlsShellClient.DAEMON_COMMAND)
                .redirectErrorStream(true)
                .start()
            process.inputStream.bufferedReader().use { reader ->
                reader.readText()
            }
            process.waitFor(6, TimeUnit.SECONDS)
            true
        }.getOrDefault(false)
    }

    private suspend fun detectRoot(): Boolean {
        val candidates = listOf("/system/bin/su", "/system/xbin/su", "/sbin/su", "/su/bin/su")
        if (candidates.none { File(it).exists() }) {
            return false
        }
        return runCatching {
            val process = ProcessBuilder("su", "-c", "id").start()
            val completed = process.waitFor(3, TimeUnit.SECONDS)
            completed && process.exitValue() == 0
        }.getOrDefault(false)
    }

    private fun manualFallbackAddress(): InetAddress {
        val discovered = listOfNotNull(
            discovery.state.value.pairingEndpoint?.address,
            discovery.state.value.connectEndpoint?.address,
            mutableState.value.pairingEndpoint?.address,
            mutableState.value.connectEndpoint?.address
        ).firstOrNull { it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress }
        if (discovered != null) {
            return discovered
        }
        val interfaceAddress = runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return@runCatching null
            var fallback: InetAddress? = null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) {
                    continue
                }
                val addresses = iface.inetAddresses
                while (addresses.hasMoreElements()) {
                    val addr = addresses.nextElement()
                    if (addr is Inet4Address && addr.isSiteLocalAddress && !addr.isLoopbackAddress) {
                        fallback = addr
                        break
                    }
                }
                if (fallback != null) {
                    break
                }
            }
            fallback
        }.getOrNull()
        return interfaceAddress ?: LOOPBACK_V4
    }

    private fun reportFailure(code: String?, detail: String, notify: Boolean) {
        val formatted = PairingErrors.format(code, detail)
        Log.w("ForgeEngine", "engine failure: $formatted")
        pendingTransport = PrivilegedTransport.NONE
        pairingSuppressAuto = true
        mutableState.update {
            it.copy(
                connectionStatus = EngineConnectionStatus.ERROR,
                transport = PrivilegedTransport.NONE,
                privilegedUid = -1,
                message = formatted,
                lastError = formatted
            )
        }
        if (notify || notificationHelper.isShown()) {
            notificationHelper.showError(formatted)
        }
    }

    private fun fail(message: String) {
        Log.w("ForgeEngine", "engine failure: $message")
        mutableState.update {
            it.copy(
                connectionStatus = EngineConnectionStatus.ERROR,
                transport = PrivilegedTransport.NONE,
                privilegedUid = -1,
                message = message,
                lastError = message
            )
        }
    }

    companion object {
        internal fun parseManualConnectInput(raw: String): Pair<String?, Int>? {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) {
                return null
            }
            val hostPart: String?
            val portPart: String
            if (trimmed.contains(':')) {
                val idx = trimmed.lastIndexOf(':')
                hostPart = trimmed.substring(0, idx).trim().takeIf { it.isNotEmpty() }
                portPart = trimmed.substring(idx + 1).trim()
            } else {
                hostPart = null
                portPart = trimmed
            }
            val port = portPart.toIntOrNull() ?: return null
            if (port !in 1..65535 || !portPart.all { it.isDigit() }) {
                return null
            }
            if (hostPart != null) {
                val octets = hostPart.split('.')
                if (octets.size != 4) {
                    return null
                }
                val valid = octets.all { part ->
                    part.isNotEmpty() && part.all { it.isDigit() } && (part.toIntOrNull() ?: -1) in 0..255
                }
                if (!valid) {
                    return null
                }
            }
            return hostPart to port
        }

        private const val DAEMON_REGISTRATION_TIMEOUT_MILLIS = 12000L
        private const val STALE_UPGRADE_COOLDOWN_MILLIS = 8000L
        private const val RECONNECT_WATCHDOG_MILLIS = 3000L
        private const val DISCOVERY_RESTART_MILLIS = 12000L
        private const val DISCOVERY_REFRESH_DELAY_MILLIS = 1500L
        private const val CONNECT_ENDPOINT_TIMEOUT_MILLIS = 12000L
        private const val KEY_ARMED = "engine_armed"
        private val LOOPBACK_V4: InetAddress = InetAddress.getByAddress(byteArrayOf(127.toByte(), 0, 0, 1))
    }
}
