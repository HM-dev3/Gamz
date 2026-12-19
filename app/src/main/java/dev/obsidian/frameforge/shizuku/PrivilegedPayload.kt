package dev.obsidian.frameforge.shizuku

internal object PrivilegedPayload {

    fun build(vararg entries: Pair<String, Any?>): String = entries.joinToString(" ") { (key, value) ->
        "$key=${sanitize(value?.toString().orEmpty())}"
    }

    fun parse(raw: String): Map<String, String> = raw.split(' ')
        .mapNotNull { token ->
            val separator = token.indexOf('=')
            if (separator <= 0) {
                null
            } else {
                token.substring(0, separator) to token.substring(separator + 1)
            }
        }
        .toMap()

    private fun sanitize(value: String): String =
        value.replace(Regex("\\s+"), "_").replace("=", ":").take(8000)
}
