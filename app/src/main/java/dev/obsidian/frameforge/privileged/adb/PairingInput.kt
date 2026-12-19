package dev.obsidian.frameforge.privileged.adb

object PairingErrors {
    const val ERR_NO_PAIRING_PORT = "ERR_NO_PAIRING_PORT"
    const val ERR_DIALOG_CLOSED_CONN_REFUSED = "ERR_DIALOG_CLOSED_CONN_REFUSED"
    const val ERR_INVALID_CODE_FORMAT = "ERR_INVALID_CODE_FORMAT"
    const val ERR_TLS_EXPORT_FAILED = "ERR_TLS_EXPORT_FAILED"
    const val ERR_TLS_HANDSHAKE_FAILED = "ERR_TLS_HANDSHAKE_FAILED"
    const val ERR_SPAKE2_WRONG_CODE = "ERR_SPAKE2_WRONG_CODE"
    const val ERR_SPAKE2_FAILED = "ERR_SPAKE2_FAILED"
    const val ERR_CONNECT_PORT_NOT_FOUND = "ERR_CONNECT_PORT_NOT_FOUND"
    const val ERR_DAEMON_START_BLOCKED = "ERR_DAEMON_START_BLOCKED"
    const val ERR_PAIRING_REVOKED = "ERR_PAIRING_REVOKED"
    const val ERR_UNKNOWN = "ERR_UNKNOWN"

    const val CLOSED_DIALOG_GUIDANCE =
        "Pairing dialog closed — keep 'Pair device with pairing code' open and reply in this notification (or use Split Screen)."

    const val WRONG_CODE_GUIDANCE =
        "Wrong 6-digit pairing code. Reply again with the code shown in Developer Options."

    fun format(code: String?, detail: String): String {
        val clean = detail.trim()
        return when {
            code.isNullOrBlank() -> clean
            clean.startsWith("$code:") -> clean
            clean.isEmpty() -> "$code: Pairing failed"
            else -> "$code: $clean"
        }
    }
}

data class PairingInput(
    val code: String,
    val port: Int?,
    val errorCode: String? = null,
    val errorDetail: String? = null
) {
    val valid: Boolean
        get() = errorCode == null && code.length == 6
}

object PairingInputParser {

    private const val MAX_INPUT_LENGTH = 64

    fun normalize(raw: String): String {
        val builder = StringBuilder()
        val text = raw.take(MAX_INPUT_LENGTH)
        var index = 0
        while (index < text.length) {
            val codePoint = text.codePointAt(index)
            index += Character.charCount(codePoint)
            if (isIgnorable(codePoint)) {
                continue
            }
            if (isColon(codePoint)) {
                builder.append(':')
                continue
            }
            val digit = Character.digit(codePoint, 10)
            if (digit in 0..9) {
                builder.append(('0' + digit))
                continue
            }
            if (codePoint in 0x21..0x7E) {
                builder.append(codePoint.toChar().lowercaseChar())
            } else {
                builder.append('?')
            }
        }
        return builder.toString()
    }

    private fun isColon(codePoint: Int): Boolean =
        codePoint == 0x003A || codePoint == 0xFF1A || codePoint == 0xFE55 || codePoint == 0x2236

    private fun isIgnorable(codePoint: Int): Boolean {
        if (Character.isWhitespace(codePoint) || Character.isSpaceChar(codePoint)) {
            return true
        }
        return when (codePoint) {
            0x00AD, 0x034F, 0x061C, 0x180E, 0x200B, 0x200C, 0x200D, 0x200E, 0x200F,
            0x202A, 0x202B, 0x202C, 0x202D, 0x202E, 0x2060, 0x2061, 0x2062, 0x2063, 0x2064,
            0x2066, 0x2067, 0x2068, 0x2069, 0xFEFF,
            0x002D, 0x058A, 0x1806, 0x2010, 0x2011, 0x2012, 0x2013, 0x2014, 0x2015,
            0x2212, 0x2E3A, 0x2E3B, 0xFE58, 0xFE63, 0xFF0D -> true
            else -> codePoint in 0xFE00..0xFE0F || codePoint in 0xE0100..0xE01EF
        }
    }

    fun digitsOnly(raw: String): String {
        val normalized = normalize(raw)
        return if (normalized.isNotEmpty() && normalized.all { it in '0'..'9' }) normalized else ""
    }

    fun parse(raw: String): PairingInput {
        val normalized = normalize(raw)
        if (normalized.isEmpty()) {
            return invalid()
        }
        if (normalized.contains(':')) {
            val parts = normalized.split(':')
            if (parts.size != 2) {
                return invalid()
            }
            val portText = parts[0]
            val codeText = parts[1]
            if (portText.isEmpty() || portText.any { it !in '0'..'9' }) {
                return invalid()
            }
            if (codeText.length != 6 || codeText.any { it !in '0'..'9' }) {
                return invalid()
            }
            val port = portText.toIntOrNull() ?: return invalid()
            if (port !in 1..65535) {
                return invalid()
            }
            return PairingInput(code = codeText, port = port)
        }
        if (normalized.any { it !in '0'..'9' }) {
            return invalid()
        }
        return when (normalized.length) {
            6 -> PairingInput(code = normalized, port = null)
            in 7..11 -> {
                val port = normalized.dropLast(6).toIntOrNull() ?: return invalid()
                if (port !in 1..65535) {
                    return invalid()
                }
                PairingInput(code = normalized.takeLast(6), port = port)
            }
            else -> invalid()
        }
    }

    private fun invalid(): PairingInput = PairingInput(
        code = "",
        port = null,
        errorCode = PairingErrors.ERR_INVALID_CODE_FORMAT,
        errorDetail = "Invalid code format — enter the 6-digit code, or PORT CODE (e.g. 37421 123456)."
    )
}
