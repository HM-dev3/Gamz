package dev.obsidian.frameforge.privileged.adb

import android.util.Log
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.charset.StandardCharsets
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class ShellOutcome(
    val success: Boolean,
    val errorCode: String? = null,
    val message: String = ""
)

class AdbTlsShellClient {

    suspend fun startDaemon(
        hosts: List<String>,
        port: Int,
        secure: Boolean,
        keyManager: AdbKeyManager
    ): ShellOutcome = withContext(Dispatchers.IO) {
        val candidates = hosts.filter { it.isNotBlank() }.distinct().ifEmpty { listOf("127.0.0.1") }
        var sawConnectionFailure = false
        var lastError: Throwable? = null
        var lastSessionOutcome: ShellOutcome? = null
        for (host in candidates) {
            val socket = try {
                openSocket(host, port, secure, keyManager)
            } catch (error: Throwable) {
                Log.w("ForgeShell", "connect failed host=$host port=$port ${error.javaClass.simpleName}: ${error.message}")
                if (isCertificateRejectedError(error)) {
                    return@withContext ShellOutcome(
                        false,
                        PairingErrors.ERR_PAIRING_REVOKED,
                        "Device rejected saved pairing certificate — tap Start Pairing Notification and pair with a fresh 6-digit Wireless Debugging code."
                    )
                }
                lastError = error
                if (error is ConnectException || error is SocketTimeoutException ||
                    error is NoRouteToHostException || error is PortUnreachableException
                ) {
                    sawConnectionFailure = true
                }
                continue
            }
            val outcome = runSession(socket, keyManager)
            if (outcome.success || outcome.errorCode == PairingErrors.ERR_PAIRING_REVOKED) {
                return@withContext outcome
            }
            lastSessionOutcome = outcome
        }
        if (lastSessionOutcome != null) {
            lastSessionOutcome
        } else if (sawConnectionFailure && lastError is ConnectException) {
            ShellOutcome(
                false,
                PairingErrors.ERR_CONNECT_PORT_NOT_FOUND,
                "ADB TLS connect port $port is not reachable — keep Wireless Debugging on and tap Auto-Connect."
            )
        } else {
            ShellOutcome(
                false,
                PairingErrors.ERR_DAEMON_START_BLOCKED,
                "ADB TLS connection failed: ${lastError?.message ?: "connect port unreachable"}"
            )
        }
    }

    private fun openSocket(
        host: String,
        port: Int,
        secure: Boolean,
        keyManager: AdbKeyManager
    ): Socket {
        val plainSocket = Socket()
        try {
            plainSocket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS)
            plainSocket.soTimeout = SOCKET_TIMEOUT_MILLIS
            if (!secure) {
                return plainSocket
            }
            val request = plainSocket.getOutputStream()
            writePacket(request, A_STLS, STLS_VERSION, 0, ByteArray(0))
            request.flush()
            val sslSocket = keyManager.sslContext().socketFactory
                .createSocket(plainSocket, host, port, true) as SSLSocket
            sslSocket.soTimeout = SOCKET_TIMEOUT_MILLIS
            sslSocket.enabledProtocols = arrayOf("TLSv1.3")
            sslSocket.startHandshake()
            Log.i("ForgeShell", "TLS ready host=$host ${sslSocket.session.protocol} ${sslSocket.session.cipherSuite}")
            return sslSocket
        } catch (error: Throwable) {
            runCatching { plainSocket.close() }
            throw error
        }
    }

    private fun runSession(socket: Socket, keyManager: AdbKeyManager): ShellOutcome {
        return try {
            socket.use { activeSocket ->
                val input = activeSocket.getInputStream()
                val output = activeSocket.getOutputStream()
                writePacket(output, A_CNXN, ADB_VERSION, MAX_DATA, "host::\u0000".toByteArray())
                output.flush()

                var connected = false
                while (!connected) {
                    val packet = readPacket(input)
                    when (packet.command) {
                        A_CNXN -> connected = true
                        A_AUTH -> handleAuth(packet, output, keyManager)
                        A_STLS -> return@use ShellOutcome(
                            false,
                            PairingErrors.ERR_DAEMON_START_BLOCKED,
                            "ADB TLS upgrade was rejected by the device."
                        )
                        A_CLSE -> return@use ShellOutcome(
                            false,
                            PairingErrors.ERR_DAEMON_START_BLOCKED,
                            "ADB connection closed during authentication."
                        )
                        else -> Unit
                    }
                }

                val localId = 1
                val service = "shell:$DAEMON_COMMAND\u0000"
                writePacket(output, A_OPEN, localId, 0, service.toByteArray(StandardCharsets.UTF_8))
                output.flush()

                var gotOkay = false
                val shellOutput = StringBuilder()
                try {
                    while (true) {
                        val packet = readPacket(input)
                        when (packet.command) {
                            A_OKAY -> gotOkay = true
                            A_WRTE -> {
                                if (shellOutput.length < 240 && packet.payload.isNotEmpty()) {
                                    val chunk = String(packet.payload, StandardCharsets.UTF_8)
                                    val remaining = 240 - shellOutput.length
                                    shellOutput.append(chunk.take(remaining))
                                }
                                writePacket(output, A_OKAY, localId, packet.arg0, ByteArray(0))
                                output.flush()
                            }
                            A_CLSE -> {
                                if (!gotOkay) {
                                    return@use ShellOutcome(
                                        false,
                                        PairingErrors.ERR_DAEMON_START_BLOCKED,
                                        "ADB shell rejected — on Xiaomi/POCO/Redmi enable USB debugging (Security settings) in Developer Options"
                                    )
                                }
                                val detail = shellOutput.toString().trim()
                                if (detail.isNotEmpty()) {
                                    Log.i("ForgeShell", "shell output: $detail")
                                }
                                return@use ShellOutcome(true, null, "Daemon shell command dispatched")
                            }
                            A_AUTH -> handleAuth(packet, output, keyManager)
                            else -> Unit
                        }
                    }
                    @Suppress("UNREACHABLE_CODE")
                    ShellOutcome(true, null, "Daemon shell command dispatched")
                } catch (timeout: SocketTimeoutException) {
                    ShellOutcome(true, null, "Daemon shell command dispatched")
                } catch (closed: EOFException) {
                    ShellOutcome(true, null, "Daemon shell command dispatched")
                }
            }
        } catch (error: Throwable) {
            Log.e("ForgeShell", "adb session failed", error)
            if (isCertificateRejectedError(error)) {
                ShellOutcome(
                    false,
                    PairingErrors.ERR_PAIRING_REVOKED,
                    "Device rejected saved pairing certificate — tap Start Pairing Notification and pair with a fresh 6-digit Wireless Debugging code."
                )
            } else {
                ShellOutcome(
                    false,
                    PairingErrors.ERR_DAEMON_START_BLOCKED,
                    "ADB shell failed: ${error.message ?: error.javaClass.simpleName}"
                )
            }
        }
    }

    private fun handleAuth(
        packet: AdbPacket,
        output: OutputStream,
        keyManager: AdbKeyManager
    ) {
        when (packet.arg0) {
            AUTH_TOKEN -> {
                val signature = runCatching { keyManager.signToken(packet.payload) }.getOrNull()
                    ?: throw IllegalStateException("Unable to sign ADB token")
                writePacket(output, A_AUTH, AUTH_SIGNATURE, 0, signature)
                output.flush()
            }
            AUTH_RSAPUBLICKEY -> {
                val publicKey = keyManager.publicKeyString.toByteArray() + 0.toByte()
                writePacket(output, A_AUTH, AUTH_RSAPUBLICKEY, 0, publicKey)
                output.flush()
            }
            else -> throw IllegalStateException("Unsupported ADB auth type ${packet.arg0}")
        }
    }

    private fun writePacket(
        output: OutputStream,
        command: Int,
        arg0: Int,
        arg1: Int,
        payload: ByteArray
    ) {
        require(payload.size <= MAX_DATA)
        val checksum = payload.fold(0) { sum, byte -> sum + (byte.toInt() and 0xFF) }
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        header.putInt(command)
        header.putInt(arg0)
        header.putInt(arg1)
        header.putInt(payload.size)
        header.putInt(checksum)
        header.putInt(command.inv())
        output.write(header.array())
        if (payload.isNotEmpty()) {
            output.write(payload)
        }
    }

    private fun readPacket(input: InputStream): AdbPacket {
        val header = ByteArray(HEADER_SIZE)
        readFully(input, header)
        val buffer = ByteBuffer.wrap(header).order(ByteOrder.LITTLE_ENDIAN)
        val command = buffer.int
        val arg0 = buffer.int
        val arg1 = buffer.int
        val length = buffer.int
        val checksum = buffer.int
        val magic = buffer.int
        if (magic != command.inv()) {
            throw IllegalStateException("Invalid ADB packet magic")
        }
        if (length < 0 || length > MAX_DATA) {
            throw IllegalStateException("Invalid ADB payload length $length")
        }
        val payload = ByteArray(length)
        readFully(input, payload)
        val actualChecksum = payload.fold(0) { sum, byte -> sum + (byte.toInt() and 0xFF) }
        if (checksum != 0 && checksum != actualChecksum) {
            throw IllegalStateException("Invalid ADB packet checksum")
        }
        return AdbPacket(command, arg0, arg1, payload)
    }

    private fun readFully(input: InputStream, target: ByteArray) {
        var offset = 0
        while (offset < target.size) {
            val read = input.read(target, offset, target.size - offset)
            if (read < 0) {
                throw EOFException()
            }
            offset += read
        }
    }

    private data class AdbPacket(
        val command: Int,
        val arg0: Int,
        val arg1: Int,
        val payload: ByteArray
    )

    companion object {
        const val DAEMON_LAUNCH_ONLY =
            "APK=\$(pm path dev.obsidian.frameforge | head -n 1 | cut -d: -f2); CLASSPATH=\"\$APK\" setsid app_process /system/bin dev.obsidian.frameforge.privileged.PrivilegedDaemonMain --package dev.obsidian.frameforge </dev/null >/dev/null 2>&1 & sleep 2"
        const val DAEMON_COMMAND =
            "PID=\$(cat /data/local/tmp/frameforge_privileged.pid 2>/dev/null); if [ -n \"\$PID\" ] && [ \"\$PID\" != \"\$\$\" ]; then kill \"\$PID\" 2>/dev/null; fi; for p in \$(pidof app_process app_process64 2>/dev/null); do if grep -a -q PrivilegedDaemonMain \"/proc/\$p/cmdline\" 2>/dev/null; then kill \"\$p\" 2>/dev/null; fi; done; rm -f /data/local/tmp/frameforge_privileged.lock /data/local/tmp/frameforge_privileged.pid 2>/dev/null; sleep 0.2; $DAEMON_LAUNCH_ONLY"
        const val PC_ADB_COMMAND =
            "adb shell \"PID=\$(cat /data/local/tmp/frameforge_privileged.pid 2>/dev/null); [ -n \\\"\$PID\\\" ] && kill \\\"\$PID\\\" 2>/dev/null; for p in \$(pidof app_process app_process64 2>/dev/null); do grep -a -q PrivilegedDaemonMain /proc/\$p/cmdline 2>/dev/null && kill \$p 2>/dev/null; done; rm -f /data/local/tmp/frameforge_privileged.lock /data/local/tmp/frameforge_privileged.pid 2>/dev/null; sleep 0.2; APK=\$(pm path dev.obsidian.frameforge | head -n 1 | cut -d: -f2); CLASSPATH=\$APK setsid app_process /system/bin dev.obsidian.frameforge.privileged.PrivilegedDaemonMain --package dev.obsidian.frameforge </dev/null >/dev/null 2>&1 & sleep 2\""

        internal fun isCertificateRejectedError(error: Throwable?): Boolean {
            var current = error
            var depth = 0
            while (current != null && depth < 6) {
                val message = current.message.orEmpty().uppercase()
                if (message.contains("CERTIFICATE_UNKNOWN") ||
                    message.contains("BAD_CERTIFICATE") ||
                    message.contains("UNSUPPORTED_CERTIFICATE") ||
                    message.contains("CERT_REVOKED") ||
                    message.contains("CERTIFICATE_EXPIRED") ||
                    message.contains("SSLV3_ALERT_CERTIFICATE")
                ) {
                    return true
                }
                current = current.cause
                depth += 1
            }
            return false
        }

        private const val HEADER_SIZE = 24
        private const val MAX_DATA = 1048576
        private const val ADB_VERSION = 0x01000001
        private const val CONNECT_TIMEOUT_MILLIS = 10000
        private const val SOCKET_TIMEOUT_MILLIS = 15000
        private const val A_CNXN = 0x4e584e43
        private const val A_AUTH = 0x48545541
        private const val A_OPEN = 0x4e45504f
        private const val A_OKAY = 0x59414b4f
        private const val A_CLSE = 0x45534c43
        private const val A_WRTE = 0x45545257
        private const val A_STLS = 0x534c5453
        private const val STLS_VERSION = 0x01000000
        private const val AUTH_TOKEN = 1
        private const val AUTH_SIGNATURE = 2
        private const val AUTH_RSAPUBLICKEY = 3
    }
}
