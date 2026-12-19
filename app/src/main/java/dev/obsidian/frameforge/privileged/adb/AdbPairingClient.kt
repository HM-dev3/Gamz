package dev.obsidian.frameforge.privileged.adb

import android.util.Log
import dev.obsidian.frameforge.nativebridge.NativeProbe
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.ConnectException
import java.net.InetSocketAddress
import java.net.NoRouteToHostException
import java.net.PortUnreachableException
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import javax.net.ssl.SSLException
import javax.net.ssl.SSLSocket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PairingOutcome(
    val success: Boolean,
    val errorCode: String? = null,
    val message: String = ""
)

class AdbPairingClient {

    suspend fun pair(
        hosts: List<String>,
        port: Int,
        pairingCode: String,
        keyManager: AdbKeyManager
    ): PairingOutcome = withContext(Dispatchers.IO) {
        if (pairingCode.length != 6 || pairingCode.any { it !in '0'..'9' }) {
            return@withContext PairingOutcome(
                false,
                PairingErrors.ERR_INVALID_CODE_FORMAT,
                "Invalid code format — enter the 6-digit code, or PORT CODE (e.g. 37421 123456)."
            )
        }
        val candidates = hosts.filter { it.isNotBlank() }.distinct().ifEmpty { listOf("127.0.0.1") }
        var sawConnectionFailure = false
        var handshakeError: Throwable? = null
        for (host in candidates) {
            val socket = try {
                openSocket(host, port, keyManager)
            } catch (error: Throwable) {
                Log.w("ForgePair", "connect failed host=$host port=$port ${error.javaClass.simpleName}: ${error.message}")
                if (error is ConnectException || error is SocketTimeoutException ||
                    error is NoRouteToHostException || error is PortUnreachableException
                ) {
                    sawConnectionFailure = true
                } else if (error is SSLException || error is EOFException) {
                    handshakeError = error
                } else {
                    sawConnectionFailure = true
                }
                continue
            }
            return@withContext exchange(socket, pairingCode, keyManager)
        }
        if (sawConnectionFailure && handshakeError == null) {
            PairingOutcome(
                false,
                PairingErrors.ERR_DIALOG_CLOSED_CONN_REFUSED,
                PairingErrors.CLOSED_DIALOG_GUIDANCE
            )
        } else {
            PairingOutcome(
                false,
                PairingErrors.ERR_TLS_HANDSHAKE_FAILED,
                "TLS handshake with pairing port failed: ${handshakeError?.message ?: "connection closed"}"
            )
        }
    }

    private fun openSocket(host: String, port: Int, keyManager: AdbKeyManager): SSLSocket {
        val sslSocket = keyManager.sslContext().socketFactory.createSocket() as SSLSocket
        try {
            sslSocket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MILLIS)
            sslSocket.soTimeout = SOCKET_TIMEOUT_MILLIS
            sslSocket.enabledProtocols = arrayOf("TLSv1.3")
            sslSocket.startHandshake()
            Log.i("ForgePair", "TLS ready host=$host port=$port ${sslSocket.session.protocol}")
            return sslSocket
        } catch (error: Throwable) {
            runCatching { sslSocket.close() }
            throw error
        }
    }

    private fun exchange(
        socket: SSLSocket,
        pairingCode: String,
        keyManager: AdbKeyManager
    ): PairingOutcome {
        return try {
            socket.use { activeSocket ->
                val exported = try {
                    AdbTlsSupport.exportKeyingMaterial(activeSocket, "adb-label\u0000", EXPORTED_KEY_LENGTH)
                } catch (error: Throwable) {
                    Log.e("ForgePair", "TLS exporter exception", error)
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_TLS_EXPORT_FAILED,
                        "TLS exporter unavailable: ${error.message ?: "exporter exception"}"
                    )
                }
                Log.i("ForgePair", "exporter=${exported.size}")
                if (exported.size != EXPORTED_KEY_LENGTH) {
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_TLS_EXPORT_FAILED,
                        "TLS exporter unavailable (${exported.size}/$EXPORTED_KEY_LENGTH bytes)."
                    )
                }
                val clientMessage = try {
                    NativeProbe.createSpake2ClientMessage(pairingCode, exported)
                } catch (error: Throwable) {
                    Log.e("ForgePair", "create spake threw ${error.javaClass.name}: ${error.message}")
                    ByteArray(0)
                }
                Log.i("ForgePair", "client spake=${clientMessage.size}")
                if (clientMessage.size != SPAKE2_MESSAGE_SIZE) {
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_SPAKE2_FAILED,
                        "SPAKE2 client message could not be created."
                    )
                }

                val input = BufferedInputStream(activeSocket.getInputStream())
                val output = BufferedOutputStream(activeSocket.getOutputStream())
                runCatching {
                    writePacket(output, TYPE_SPAKE2, clientMessage)
                    output.flush()
                }.onFailure { error ->
                    Log.e("ForgePair", "SPAKE2 send failed", error)
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_SPAKE2_WRONG_CODE,
                        PairingErrors.WRONG_CODE_GUIDANCE
                    )
                }

                val serverMessage = try {
                    val serverHeader = readHeader(input)
                    if (serverHeader.type != TYPE_SPAKE2) {
                        return@use PairingOutcome(
                            false,
                            PairingErrors.ERR_SPAKE2_FAILED,
                            "Unexpected SPAKE2 packet type ${serverHeader.type}."
                        )
                    }
                    readPayload(input, serverHeader.payloadSize)
                } catch (error: Throwable) {
                    Log.w("ForgePair", "SPAKE2 response read failed: ${error.javaClass.simpleName}: ${error.message}")
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_SPAKE2_WRONG_CODE,
                        PairingErrors.WRONG_CODE_GUIDANCE
                    )
                }
                Log.i("ForgePair", "server spake=${serverMessage.size}")

                val publicKeyText = keyManager.publicKeyString.toByteArray(Charsets.UTF_8)
                Log.i("ForgePair", "peerinfo public key bytes=${publicKeyText.size}")
                val encryptedPeerInfo = try {
                    NativeProbe.finalizeSpake2AndEncryptPeerInfo(serverMessage, publicKeyText)
                } catch (error: Throwable) {
                    Log.e("ForgePair", "finalize native threw ${error.javaClass.name}: ${error.message}")
                    ByteArray(0)
                }
                Log.i("ForgePair", "peerinfo cipher=${encryptedPeerInfo.size}")
                if (encryptedPeerInfo.size != PEER_INFO_CIPHERTEXT_SIZE) {
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_SPAKE2_FAILED,
                        "SPAKE2 key agreement failed."
                    )
                }

                runCatching {
                    writePacket(output, TYPE_PEER_INFO, encryptedPeerInfo)
                    output.flush()
                }.onFailure { error ->
                    Log.e("ForgePair", "peerinfo send failed", error)
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_SPAKE2_WRONG_CODE,
                        PairingErrors.WRONG_CODE_GUIDANCE
                    )
                }

                val encryptedResponse = try {
                    val responseHeader = readHeader(input)
                    if (responseHeader.type != TYPE_PEER_INFO) {
                        return@use PairingOutcome(
                            false,
                            PairingErrors.ERR_SPAKE2_WRONG_CODE,
                            PairingErrors.WRONG_CODE_GUIDANCE
                        )
                    }
                    readPayload(input, responseHeader.payloadSize)
                } catch (error: Throwable) {
                    Log.w("ForgePair", "peerinfo response failed: ${error.javaClass.simpleName}: ${error.message}")
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_SPAKE2_WRONG_CODE,
                        PairingErrors.WRONG_CODE_GUIDANCE
                    )
                }
                Log.i("ForgePair", "peerinfo response=${encryptedResponse.size}")

                val decrypted = runCatching {
                    NativeProbe.decryptPeerInfo(encryptedResponse)
                }.getOrNull()
                val peerType = if (decrypted != null && decrypted.size == PEER_INFO_SIZE) {
                    decrypted[0].toInt() and 0xFF
                } else {
                    -1
                }
                val deviceGuid = if (peerType == PEER_INFO_TYPE_DEVICE_GUID && decrypted != null) {
                    decodeGuid(decrypted)
                } else {
                    ""
                }
                Log.i("ForgePair", "peerinfo decrypt=${decrypted?.size ?: 0} type=$peerType guid=$deviceGuid")
                if (decrypted == null || decrypted.size != PEER_INFO_SIZE ||
                    (peerType != PEER_INFO_TYPE_RSA && peerType != PEER_INFO_TYPE_DEVICE_GUID)
                ) {
                    return@use PairingOutcome(
                        false,
                        PairingErrors.ERR_SPAKE2_WRONG_CODE,
                        PairingErrors.WRONG_CODE_GUIDANCE
                    )
                }

                keyManager.markPaired()
                PairingOutcome(true, null, "Paired OK")
            }
        } catch (error: Throwable) {
            Log.e("ForgePair", "pairing exception", error)
            PairingOutcome(false, PairingErrors.ERR_UNKNOWN, error.message ?: "Pairing failed")
        }
    }

    private fun decodeGuid(peerInfo: ByteArray): String {
        var end = 1
        while (end < peerInfo.size && peerInfo[end] != 0.toByte()) {
            end++
        }
        return String(peerInfo, 1, end - 1, Charsets.UTF_8)
    }

    private fun writePacket(output: OutputStream, type: Int, payload: ByteArray) {
        val header = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.BIG_ENDIAN)
        header.put(PAIRING_VERSION.toByte())
        header.put(type.toByte())
        header.putInt(payload.size)
        output.write(header.array())
        output.write(payload)
    }

    private fun readHeader(input: InputStream): PairingHeader {
        val header = ByteArray(HEADER_SIZE)
        readFully(input, header)
        val version = header[0].toInt() and 0xFF
        if (version != PAIRING_VERSION) {
            throw IllegalStateException("Unsupported pairing packet version $version")
        }
        val type = header[1].toInt() and 0xFF
        if (type != TYPE_SPAKE2 && type != TYPE_PEER_INFO) {
            throw IllegalStateException("Unsupported pairing packet type $type")
        }
        val size = ByteBuffer.wrap(header, 2, 4).order(ByteOrder.BIG_ENDIAN).int
        if (size <= 0 || size > MAX_PAYLOAD_SIZE) {
            throw IllegalStateException("Invalid pairing payload size $size")
        }
        return PairingHeader(type, size)
    }

    private fun readPayload(input: InputStream, size: Int): ByteArray {
        val payload = ByteArray(size)
        readFully(input, payload)
        return payload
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

    private data class PairingHeader(val type: Int, val payloadSize: Int)

    companion object {
        private const val HEADER_SIZE = 6
        private const val PAIRING_VERSION = 1
        private const val TYPE_SPAKE2 = 0
        private const val TYPE_PEER_INFO = 1
        private const val MAX_PAYLOAD_SIZE = 16384
        private const val SPAKE2_MESSAGE_SIZE = 32
        private const val EXPORTED_KEY_LENGTH = 64
        private const val PEER_INFO_SIZE = 8192
        private const val PEER_INFO_TYPE_RSA = 0
        private const val PEER_INFO_TYPE_DEVICE_GUID = 1
        private const val PEER_INFO_CIPHERTEXT_SIZE = 8208
        private const val CONNECT_TIMEOUT_MILLIS = 10000
        private const val SOCKET_TIMEOUT_MILLIS = 12000
    }
}
