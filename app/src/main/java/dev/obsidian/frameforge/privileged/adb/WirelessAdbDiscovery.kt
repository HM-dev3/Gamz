package dev.obsidian.frameforge.privileged.adb

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.util.Log
import java.net.Inet4Address
import java.net.InetAddress
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class AdbEndpoint(
    val name: String,
    val address: InetAddress,
    val port: Int
) {
    val host: String
        get() = address.hostAddress ?: address.toString()

    fun connectHosts(): List<String> {
        val hosts = ArrayList<String>(2)
        hosts.add("127.0.0.1")
        val candidate = address
        if (candidate is Inet4Address && !candidate.isLoopbackAddress && !candidate.isLinkLocalAddress) {
            val raw = candidate.hostAddress
            if (!raw.isNullOrBlank() && raw != "127.0.0.1") {
                hosts.add(raw)
            }
        }
        return hosts
    }
}

data class WirelessDiscoveryState(
    val searching: Boolean = false,
    val pairingEndpoint: AdbEndpoint? = null,
    val connectEndpoint: AdbEndpoint? = null,
    val message: String = "Idle"
)

class WirelessAdbDiscovery(context: Context) {

    private val appContext = context.applicationContext
    private val nsdManager = appContext.getSystemService(NsdManager::class.java)
    private val wifiManager = appContext.getSystemService(WifiManager::class.java)
    private val mutableState = MutableStateFlow(WirelessDiscoveryState())
    val state: StateFlow<WirelessDiscoveryState> = mutableState.asStateFlow()

    private val lock = Any()
    private var started = false
    private var multicastLock: WifiManager.MulticastLock? = null
    private val pairingEndpoints = mutableMapOf<String, AdbEndpoint>()
    private val connectEndpoints = mutableMapOf<String, AdbEndpoint>()
    private val pairingSeen = mutableMapOf<String, Long>()
    private val connectSeen = mutableMapOf<String, Long>()
    private val resolving = mutableSetOf<String>()
    private val serviceCallbacks = mutableMapOf<String, NsdManager.ServiceInfoCallback>()

    private var pairingListener: NsdManager.DiscoveryListener? = null
    private var connectListener: NsdManager.DiscoveryListener? = null

    fun start() {
        synchronized(lock) {
            if (started) {
                return
            }
            if (nsdManager == null) {
                mutableState.update { it.copy(searching = false, message = "NSD unavailable") }
                return
            }
            started = true
            acquireMulticastLock()
            mutableState.update {
                it.copy(searching = true, message = "Searching for Wireless Debugging")
            }
            val pairing = discoveryListener(PAIRING_SERVICE_TYPE, isPairing = true)
            val connect = discoveryListener(CONNECT_SERVICE_TYPE, isPairing = false)
            pairingListener = pairing
            connectListener = connect
            runCatching { nsdManager.discoverServices(PAIRING_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, pairing) }
                .onFailure { Log.e(TAG, "pairing discovery failed", it) }
            runCatching { nsdManager.discoverServices(CONNECT_SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, connect) }
                .onFailure { Log.e(TAG, "connect discovery failed", it) }
        }
    }

    fun restart() {
        stop()
        start()
    }

    fun stop() {
        synchronized(lock) {
            if (!started) {
                return
            }
            started = false
            pairingListener?.let { listener -> runCatching { nsdManager?.stopServiceDiscovery(listener) } }
            connectListener?.let { listener -> runCatching { nsdManager?.stopServiceDiscovery(listener) } }
            pairingListener = null
            connectListener = null
            serviceCallbacks.values.forEach { callback ->
                runCatching { nsdManager?.unregisterServiceInfoCallback(callback) }
            }
            serviceCallbacks.clear()
            pairingEndpoints.clear()
            connectEndpoints.clear()
            pairingSeen.clear()
            connectSeen.clear()
            resolving.clear()
            multicastLock?.let { lockObject ->
                runCatching {
                    if (lockObject.isHeld) {
                        lockObject.release()
                    }
                }
            }
            multicastLock = null
            mutableState.value = WirelessDiscoveryState(searching = false, message = "Idle")
        }
    }

    private fun discoveryListener(serviceType: String, isPairing: Boolean) = object : NsdManager.DiscoveryListener {
        override fun onDiscoveryStarted(serviceType: String) {
            Log.i(TAG, "discovery started $serviceType $isPairing")
            updateState()
        }

        override fun onServiceFound(serviceInfo: NsdServiceInfo) {
            val name = serviceInfo.serviceName ?: return
            Log.i(TAG, "found $serviceType $name pairing=$isPairing")
            val key = resolveKey(serviceType, name)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                registerInfoCallback(key, serviceInfo, isPairing)
                return
            }
            synchronized(lock) {
                if (!resolving.add(key)) {
                    return
                }
            }
            runCatching {
                nsdManager.resolveService(serviceInfo, object : NsdManager.ResolveListener {
                    override fun onResolveFailed(serviceInfo: NsdServiceInfo, errorCode: Int) {
                        Log.e(TAG, "resolve failed ${serviceInfo.serviceName} $errorCode")
                        synchronized(lock) { resolving.remove(key) }
                        updateState()
                    }

                    override fun onServiceResolved(resolvedInfo: NsdServiceInfo) {
                        val address = pickAddress(resolvedInfo)
                        Log.i(TAG, "resolved ${resolvedInfo.serviceName} host=$address port=${resolvedInfo.port}")
                        if (address != null && resolvedInfo.port > 0) {
                            storeEndpoint(
                                isPairing = isPairing,
                                name = resolvedInfo.serviceName,
                                address = address,
                                port = resolvedInfo.port
                            )
                        }
                        synchronized(lock) { resolving.remove(key) }
                        updateState()
                    }
                })
            }.onFailure {
                synchronized(lock) { resolving.remove(key) }
                updateState()
            }
        }

        override fun onServiceLost(serviceInfo: NsdServiceInfo) {
            val name = serviceInfo.serviceName ?: return
            Log.i(TAG, "lost $serviceType $name pairing=$isPairing")
            synchronized(lock) {
                evictEndpoint(isPairing, name)
            }
            updateState()
        }

        override fun onDiscoveryStopped(serviceType: String) {
            updateState()
        }

        override fun onStartDiscoveryFailed(serviceType: String, errorCode: Int) {
            Log.e(TAG, "start failed $serviceType $errorCode")
            synchronized(lock) {
                resolving.clear()
            }
            mutableState.update {
                it.copy(searching = false, message = "mDNS discovery failed ($errorCode)")
            }
        }

        override fun onStopDiscoveryFailed(serviceType: String, errorCode: Int) {
            updateState()
        }
    }

    private fun registerInfoCallback(key: String, serviceInfo: NsdServiceInfo, isPairing: Boolean) {
        val manager = nsdManager ?: return
        val name = serviceInfo.serviceName ?: return
        synchronized(lock) {
            if (serviceCallbacks.containsKey(key)) {
                return
            }
        }
        val callback = object : NsdManager.ServiceInfoCallback {
            override fun onServiceInfoCallbackRegistrationFailed(errorCode: Int) {
                Log.e(TAG, "service info callback failed $name $errorCode")
                synchronized(lock) {
                    serviceCallbacks.remove(key)
                    resolving.remove(key)
                }
                updateState()
            }

            override fun onServiceUpdated(info: NsdServiceInfo) {
                val address = pickAddress(info)
                val port = info.port
                if (address != null && port > 0) {
                    storeEndpoint(isPairing = isPairing, name = name, address = address, port = port)
                }
                updateState()
            }

            override fun onServiceLost() {
                Log.i(TAG, "service lost via callback $name pairing=$isPairing")
                synchronized(lock) {
                    evictEndpoint(isPairing, name)
                    serviceCallbacks.remove(key)
                }
                runCatching { manager.unregisterServiceInfoCallback(this) }
                updateState()
            }

            override fun onServiceInfoCallbackUnregistered() {
                synchronized(lock) {
                    serviceCallbacks.remove(key)
                }
            }
        }
        val registered = runCatching {
            manager.registerServiceInfoCallback(serviceInfo, appContext.mainExecutor, callback)
        }.isSuccess
        if (!registered) {
            Log.e(TAG, "registerServiceInfoCallback threw for $name")
            updateState()
            return
        }
        synchronized(lock) {
            serviceCallbacks[key] = callback
        }
        updateState()
    }

    private fun pickAddress(info: NsdServiceInfo): InetAddress? {
        val addresses = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            runCatching { info.hostAddresses }.getOrDefault(emptyList())
        } else {
            emptyList()
        }
        val preferredV4 = addresses.firstOrNull {
            it is Inet4Address && !it.isLoopbackAddress && !it.isLinkLocalAddress
        }
        if (preferredV4 != null) {
            return preferredV4
        }
        val nonLinkLocal = addresses.firstOrNull { !it.isLinkLocalAddress && !it.isAnyLocalAddress }
        if (nonLinkLocal != null) {
            return nonLinkLocal
        }
        val legacy = runCatching { info.host }.getOrNull()
        if (legacy != null && !legacy.isLinkLocalAddress) {
            return legacy
        }
        return legacy ?: addresses.firstOrNull()
    }

    private fun storeEndpoint(isPairing: Boolean, name: String, address: InetAddress, port: Int) {
        val now = System.nanoTime()
        val endpoint = AdbEndpoint(name = name, address = address, port = port)
        synchronized(lock) {
            if (isPairing) {
                pairingEndpoints[name] = endpoint
                pairingSeen[name] = now
            } else {
                connectEndpoints[name] = endpoint
                connectSeen[name] = now
            }
            resolving.remove(resolveKey(if (isPairing) PAIRING_SERVICE_TYPE else CONNECT_SERVICE_TYPE, name))
        }
    }

    private fun evictEndpoint(isPairing: Boolean, name: String) {
        if (isPairing) {
            pairingEndpoints.remove(name)
            pairingSeen.remove(name)
        } else {
            connectEndpoints.remove(name)
            connectSeen.remove(name)
        }
    }

    private fun resolveKey(serviceType: String, serviceName: String): String =
        serviceType + "|" + serviceName

    private fun latestEndpoint(
        endpoints: Map<String, AdbEndpoint>,
        seen: Map<String, Long>
    ): AdbEndpoint? {
        if (endpoints.isEmpty()) {
            return null
        }
        return endpoints.entries.maxByOrNull { entry -> seen[entry.key] ?: 0L }?.value
    }

    private fun updateState() {
        val pairing: AdbEndpoint?
        val connect: AdbEndpoint?
        synchronized(lock) {
            pairing = latestEndpoint(pairingEndpoints, pairingSeen)
            connect = latestEndpoint(connectEndpoints, connectSeen)
        }
        val message = when {
            pairing != null && connect != null -> "Pairing and connect ports detected"
            pairing != null -> "Pairing port detected"
            connect != null -> "Connect port detected"
            else -> "Searching for Wireless Debugging"
        }
        mutableState.update {
            it.copy(
                searching = true,
                pairingEndpoint = pairing,
                connectEndpoint = connect,
                message = message
            )
        }
    }

    private fun acquireMulticastLock() {
        runCatching {
            val lock = wifiManager.createMulticastLock(MULTICAST_LOCK_TAG)
            lock.setReferenceCounted(false)
            lock.acquire()
            multicastLock = lock
        }
    }

    companion object {
        const val PAIRING_SERVICE_TYPE = "_adb-tls-pairing._tcp."
        const val CONNECT_SERVICE_TYPE = "_adb-tls-connect._tcp."
        private const val MULTICAST_LOCK_TAG = "frameforge-adb-mdns"
        private const val TAG = "ForgeMdns"
    }
}
