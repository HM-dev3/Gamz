package dev.obsidian.frameforge.privileged.adb

import android.util.Log
import java.security.SecureRandom
import javax.net.ssl.KeyManager
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager
import org.conscrypt.Conscrypt

object AdbTlsSupport {

    private const val TAG = "ForgeTls"

    fun newContext(): SSLContext {
        runCatching {
            return SSLContext.getInstance("TLS", Conscrypt.newProvider())
        }.onFailure { Log.w(TAG, "bundled Conscrypt provider unavailable", it) }
        runCatching {
            return SSLContext.getInstance("TLS", "Conscrypt")
        }.onFailure { Log.w(TAG, "system Conscrypt provider unavailable", it) }
        return SSLContext.getInstance("TLS")
    }

    fun contextFor(keyManager: KeyManager, trustManager: X509TrustManager): SSLContext {
        val context = newContext()
        context.init(arrayOf(keyManager), arrayOf(trustManager), SecureRandom())
        return context
    }

    fun exportKeyingMaterial(socket: SSLSocket, label: String, length: Int): ByteArray {
        runCatching {
            val exported = Conscrypt.exportKeyingMaterial(socket, label, null, length)
            if (exported != null && exported.size == length) {
                return exported
            }
        }.onFailure { Log.w(TAG, "bundled Conscrypt exporter failed", it) }
        exportViaMethod(socket, label, length)?.let { return it }
        exportViaReflection(socket, label, length)?.let { return it }
        return ByteArray(0)
    }

    private fun exportViaMethod(socket: SSLSocket, label: String, length: Int): ByteArray? {
        val method = runCatching {
            socket.javaClass.getMethod(
                "exportKeyingMaterial",
                String::class.java,
                ByteArray::class.java,
                Integer.TYPE
            )
        }.getOrNull() ?: return null
        val result = runCatching {
            method.invoke(socket, label, null, length) as? ByteArray
        }.getOrNull()
        return if (result != null && result.size == length) result else null
    }

    private fun exportViaReflection(socket: SSLSocket, label: String, length: Int): ByteArray? {
        val loaders = listOf(socket.javaClass.classLoader, AdbTlsSupport::class.java.classLoader)
        for (loader in loaders) {
            val clazz = runCatching {
                Class.forName("com.android.org.conscrypt.Conscrypt", true, loader)
            }.getOrNull() ?: continue
            val method = clazz.methods.firstOrNull { candidate ->
                candidate.name == "exportKeyingMaterial" &&
                    candidate.parameterTypes.size == 4 &&
                    candidate.parameterTypes[0] == SSLSocket::class.java
            } ?: continue
            val result = runCatching {
                method.invoke(null, socket, label, null, length) as? ByteArray
            }.getOrNull()
            if (result != null && result.size == length) {
                return result
            }
        }
        return null
    }
}
