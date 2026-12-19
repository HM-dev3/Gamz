package dev.obsidian.frameforge.shizuku

import androidx.compose.runtime.Immutable

@Immutable
data class SystemMetrics(
    val cpuPct: Float = 0f,
    val ramPct: Float = 0f,
    val ramUsedMb: Int = 0,
    val ramTotalMb: Int = 0,
    val gpuPct: Float = -1f,
    val gpuNode: String = "--",
    val tempC: Float = -1f,
    val tempNode: String = "--",
    val powerW: Float = -1f,
    val powerNode: String = "--"
) {
    companion object {
        fun parse(payload: String): SystemMetrics? {
            val values = PrivilegedPayload.parse(payload)
            if (values["ok"] != "1") {
                return null
            }
            val gpuText = values["gpu"].orEmpty()
            val gpu = if (gpuText == "--" || gpuText.isBlank()) -1f else gpuText.toFloatOrNull() ?: -1f
            val tempText = values["temp"].orEmpty()
            val temp = if (tempText == "--" || tempText.isBlank()) -1f else tempText.toFloatOrNull() ?: -1f
            val powerText = values["power"].orEmpty()
            val power = if (powerText == "--" || powerText.isBlank()) -1f else powerText.toFloatOrNull() ?: -1f
            return SystemMetrics(
                cpuPct = values["cpu"]?.toFloatOrNull() ?: 0f,
                ramPct = values["ramPct"]?.toFloatOrNull() ?: 0f,
                ramUsedMb = values["ramUsedMb"]?.toIntOrNull() ?: 0,
                ramTotalMb = values["ramTotalMb"]?.toIntOrNull() ?: 0,
                gpuPct = gpu,
                gpuNode = values["gpuNode"].orEmpty().ifBlank { "--" },
                tempC = temp,
                tempNode = values["tempNode"].orEmpty().ifBlank { "--" },
                powerW = power,
                powerNode = values["powerNode"].orEmpty().ifBlank { "--" }
            )
        }
    }
}
