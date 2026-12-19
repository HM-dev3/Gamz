package dev.obsidian.frameforge.nativebridge

import android.hardware.HardwareBuffer
import android.view.Surface

object NativeProbe {

    val loaded: Boolean = runCatching { System.loadLibrary("native_probe") }.isSuccess

    external fun createSpake2ClientMessage(
        pairingCode: String,
        exportedKeyingMaterial: ByteArray
    ): ByteArray

    external fun finalizeSpake2AndEncryptPeerInfo(
        serverSpake2Message: ByteArray,
        rsaPublicKeyPayload: ByteArray
    ): ByteArray

    external fun decryptPeerInfo(encryptedPeerInfo: ByteArray): ByteArray

    external fun nativeInitCompositor(
        surface: Surface,
        width: Int,
        height: Int,
        shaderDir: String,
        cachePath: String
    ): Long

    external fun nativeCreateCompositor(
        surface: Surface,
        width: Int,
        height: Int,
        shaderDir: String,
        cachePath: String
    ): Long

    external fun nativeSubmitHardwareBuffer(
        handle: Long,
        buffer: HardwareBuffer,
        timestampNs: Long,
        token: Long
    )

    external fun nativeCompletedCopyToken(handle: Long): Long


    external fun nativeUpdateLiveConfig(
        handle: Long,
        multiplier: Float,
        sharpness: Float,
        flowScale: Float,
        hdrIntensity: Float
    )

    external fun nativeSetSharpness(handle: Long, sharpness: Float)

    external fun nativeSetHdrVibrance(handle: Long, enabled: Boolean, intensity: Float)

    external fun nativeSetPaused(handle: Long, paused: Boolean)

    external fun nativePauseSurface(handle: Long)

    external fun nativeResumeSurface(
        handle: Long,
        surface: Surface,
        width: Int,
        height: Int
    ): Boolean

    external fun nativeResizeCompositor(
        handle: Long,
        surface: Surface,
        width: Int,
        height: Int
    ): Boolean

    external fun nativeGetLastPresentMs(handle: Long): Long

    external fun nativeGetTelemetry(handle: Long): FloatArray

    external fun nativeGetFrameIntervals(handle: Long, maxSamples: Int): FloatArray


    external fun nativeImportLosslessDll(dllPath: String, outDir: String): String


    external fun nativeDestroyCompositor(handle: Long)

    external fun nativeGetGpuInfo(width: Int, height: Int): String

    external fun nativeGetDeviceReport(): String
}
