package dev.obsidian.frameforge.shizuku

import java.io.File
import java.io.FileInputStream
import java.util.Locale

class HardwareTelemetry {

    private val buffer = ByteArray(8192)
    private var cpuPreviousTotal = -1L
    private var cpuPreviousIdle = -1L
    private val powerWindow = FloatArray(2)
    private val parsedValues = FloatArray(4)
    private var powerSamples = 0
    private var powerIndex = 0

    private var gpuResolved = false
    private var gpuNode: String? = null
    private var gpuKind: GpuKind = GpuKind.NONE

    private var tempResolved = false
    private var tempNode: String? = null
    private var tempScale = 1f

    private var powerResolved = false
    private var currentNode: String? = null
    private var voltageNode: String? = null

    @Volatile
    var gpuNodeName: String = "--"
        private set

    @Volatile
    var tempNodeName: String = "--"
        private set

    @Volatile
    var powerNodeName: String = "--"
        private set

    class Snapshot {
        var cpuPct: Float = 0f
        var ramTotalKb: Long = 0L
        var ramAvailableKb: Long = 0L
        var gpuPct: Float = -1f
        var tempC: Float = -1f
        var powerW: Float = -1f
    }

    private val reusableSnapshot = Snapshot()

    fun snapshot(): Snapshot {
        val snapshot = reusableSnapshot
        snapshot.cpuPct = readCpuPercent()
        readMemory(snapshot)
        snapshot.gpuPct = readGpu()
        snapshot.tempC = readTemperature()
        snapshot.powerW = readPower()
        return snapshot
    }

    private enum class GpuKind {
        NONE,
        PERCENT,
        RATIO,
        DEV_FREQ
    }

    private fun readRaw(path: String): Int {
        val stream = try {
            FileInputStream(path)
        } catch (_: Throwable) {
            return -1
        }
        return try {
            val count = stream.read(buffer, 0, buffer.size - 1)
            count
        } catch (_: Throwable) {
            -1
        } finally {
            runCatching { stream.close() }
        }
    }

    private fun parseLong(start: Int, end: Int): Long {
        var index = start
        while (index < end && (buffer[index].toInt() == 32 || buffer[index].toInt() == 9 || buffer[index].toInt() == 10 || buffer[index].toInt() == 13)) {
            index += 1
        }
        var negative = false
        if (index < end && buffer[index].toInt() == 45) {
            negative = true
            index += 1
        }
        var value = 0L
        var digits = 0
        while (index < end) {
            val code = buffer[index].toInt()
            if (code < 48 || code > 57) {
                break
            }
            value = value * 10L + (code - 48)
            digits += 1
            index += 1
        }
        if (digits == 0) {
            return Long.MIN_VALUE
        }
        return if (negative) -value else value
    }

    private fun indexOfByte(limit: Int, target: Int, from: Int = 0): Int {
        var index = from
        while (index < limit) {
            if (buffer[index].toInt() == target) {
                return index
            }
            index += 1
        }
        return limit
    }

    private fun matches(limit: Int, offset: Int, text: String): Boolean {
        if (offset + text.length > limit) {
            return false
        }
        for (position in text.indices) {
            if (buffer[offset + position].toInt() != text[position].code) {
                return false
            }
        }
        return true
    }

    private fun readCpuPercent(): Float {
        val count = readRaw("/proc/stat")
        if (count <= 0) {
            return 0f
        }
        val lineEnd = indexOfByte(count, 10)
        var cursor = indexOfByte(count, 32, 0).let { if (it >= lineEnd) return 0f else it }
        var values = LongArray(8)
        var parsed = 0
        while (parsed < 8 && cursor < lineEnd) {
            while (cursor < lineEnd && buffer[cursor].toInt() == 32) {
                cursor += 1
            }
            val nextSpace = indexOfByte(lineEnd, 32, cursor)
            val value = parseLong(cursor, nextSpace)
            if (value == Long.MIN_VALUE) {
                break
            }
            values[parsed] = value
            parsed += 1
            cursor = nextSpace
        }
        if (parsed < 8) {
            return 0f
        }
        var total = 0L
        for (value in values) {
            total += value
        }
        val idle = values[3] + values[4]
        val previousTotal = cpuPreviousTotal
        val previousIdle = cpuPreviousIdle
        cpuPreviousTotal = total
        cpuPreviousIdle = idle
        if (previousTotal < 0L || total <= previousTotal) {
            return 0f
        }
        val totalDelta = (total - previousTotal).toDouble()
        val idleDelta = (idle - previousIdle).coerceAtLeast(0L).toDouble()
        return ((totalDelta - idleDelta) / totalDelta * 100.0).coerceIn(0.0, 100.0).toFloat()
    }

    private fun readMemory(snapshot: Snapshot) {
        val count = readRaw("/proc/meminfo")
        if (count <= 0) {
            return
        }
        var totalKb = 0L
        var availableKb = 0L
        var freeKb = 0L
        var buffersKb = 0L
        var cachedKb = 0L
        var cursor = 0
        while (cursor < count) {
            val lineEnd = indexOfByte(count, 10, cursor)
            when {
                matches(lineEnd, cursor, "MemTotal:") -> totalKb = parseLong(cursor + 9, lineEnd).coerceAtLeast(0L)
                matches(lineEnd, cursor, "MemAvailable:") -> availableKb = parseLong(cursor + 13, lineEnd).coerceAtLeast(0L)
                matches(lineEnd, cursor, "MemFree:") -> freeKb = parseLong(cursor + 8, lineEnd).coerceAtLeast(0L)
                matches(lineEnd, cursor, "Buffers:") -> buffersKb = parseLong(cursor + 8, lineEnd).coerceAtLeast(0L)
                matches(lineEnd, cursor, "Cached:") -> cachedKb = parseLong(cursor + 7, lineEnd).coerceAtLeast(0L)
            }
            cursor = lineEnd + 1
        }
        if (availableKb <= 0L) {
            availableKb = freeKb + buffersKb + cachedKb
        }
        snapshot.ramTotalKb = totalKb
        snapshot.ramAvailableKb = availableKb.coerceAtMost(totalKb)
    }

    private fun resolveGpu() {
        gpuResolved = true
        val candidates = ArrayList<Pair<String, GpuKind>>()
        candidates += "/sys/class/kgsl/kgsl-3d0/gpu_busy_percentage" to GpuKind.PERCENT
        candidates += "/sys/class/kgsl/kgsl-3d0/gpubusy" to GpuKind.RATIO
        val soc = File("/sys/devices/platform/soc")
        soc.listFiles()?.forEach { entry ->
            val name = entry.name.lowercase(Locale.US)
            if (name.contains("kgsl")) {
                candidates += File(entry, "kgsl/kgsl-3d0/gpubusy").absolutePath to GpuKind.RATIO
                candidates += File(entry, "kgsl/kgsl-3d0/gpu_busy_percentage").absolutePath to GpuKind.PERCENT
            }
        }
        candidates += "/sys/module/ged/parameters/gpu_loading" to GpuKind.PERCENT
        candidates += "/sys/kernel/ged/hal/gpu_utilization" to GpuKind.PERCENT
        candidates += "/sys/class/misc/mali0/device/utilization" to GpuKind.PERCENT
        File("/sys/class/devfreq").listFiles()?.forEach { entry ->
            val name = entry.name.lowercase(Locale.US)
            if (name.contains("mali")) {
                candidates += File(entry, "load").absolutePath to GpuKind.DEV_FREQ
            }
        }
        candidates += "/sys/devices/platform/gpusysfs/gpu_busy" to GpuKind.PERCENT
        candidates += "/sys/kernel/gpu/gpu_busy" to GpuKind.PERCENT
        File("/sys/devices/platform").listFiles()?.forEach { entry ->
            val name = entry.name.lowercase(Locale.US)
            if (name.contains("sgpu")) {
                candidates += File(entry, "gpu_busy").absolutePath to GpuKind.PERCENT
            }
        }
        File("/sys/class/devfreq").listFiles()?.forEach { entry ->
            val name = entry.name.lowercase(Locale.US)
            if (name.contains("gpu") && !name.contains("mali")) {
                candidates += File(entry, "load").absolutePath to GpuKind.DEV_FREQ
            }
        }
        for ((path, kind) in candidates) {
            val sample = parseGpu(path, kind)
            if (sample >= 0f) {
                gpuNode = path
                gpuKind = kind
                gpuNodeName = path
                return
            }
        }
        gpuNode = null
        gpuKind = GpuKind.NONE
        gpuNodeName = "--"
    }

    private fun parseGpu(path: String, kind: GpuKind): Float {
        val count = readRaw(path)
        if (count <= 0) {
            return -1f
        }
        var percentSign = false
        for (index in 0 until count) {
            val code = buffer[index].toInt()
            if (code == 37) {
                percentSign = true
            }
            if (code == 10 || code == 13 || code == 32 || code == 9 || code == 64 || code == 44) {
                buffer[index] = 32
            }
        }
        buffer[count] = 0
        val limit = count
        val values = parsedValues
        var parsed = 0
        var cursor = 0
        while (cursor < limit && parsed < 4) {
            while (cursor < limit && buffer[cursor].toInt() == 32) {
                cursor += 1
            }
            if (cursor >= limit) {
                break
            }
            val nextSpace = indexOfByte(limit, 32, cursor)
            val whole = parseLong(cursor, nextSpace)
            if (whole == Long.MIN_VALUE) {
                break
            }
            var value = whole.toFloat()
            if (nextSpace < limit && buffer[nextSpace + 1].toInt() == 46) {
                var fraction = 0f
                var factor = 0.1f
                var index = nextSpace + 2
                while (index < limit) {
                    val code = buffer[index].toInt()
                    if (code < 48 || code > 57) {
                        break
                    }
                    fraction += (code - 48) * factor
                    factor *= 0.1f
                    index += 1
                }
                value += fraction
            }
            values[parsed] = value
            parsed += 1
            cursor = nextSpace + 1
        }
        if (parsed == 0) {
            return -1f
        }
        return when (kind) {
            GpuKind.PERCENT -> {
                val raw = values[0]
                when {
                    raw in 0f..100f -> raw
                    parsed >= 2 && values[1] > 0f && raw <= values[1] -> (raw / values[1] * 100f).coerceIn(0f, 100f)
                    else -> -1f
                }
            }
            GpuKind.RATIO -> {
                if (parsed >= 2 && values[1] > 0f && values[0] <= values[1]) {
                    (values[0] / values[1] * 100f).coerceIn(0f, 100f)
                } else if (percentSign && values[0] in 0f..100f) {
                    values[0]
                } else {
                    -1f
                }
            }
            GpuKind.DEV_FREQ -> when {
                parsed >= 2 && values[1] > 0f && values[0] <= values[1] && values[1] > 100f ->
                    (values[0] / values[1] * 100f).coerceIn(0f, 100f)
                values[0] in 0f..100f -> values[0]
                else -> -1f
            }
            GpuKind.NONE -> -1f
        }
    }

    private fun readGpu(): Float {
        if (!gpuResolved) {
            resolveGpu()
        }
        val path = gpuNode ?: return -1f
        val value = parseGpu(path, gpuKind)
        return if (value in 0f..100f) value else -1f
    }

    private fun normalizeCelsius(raw: Float): Float? {
        val celsius = when {
            kotlin.math.abs(raw) > 1000f -> raw / 1000f
            kotlin.math.abs(raw) > 150f -> raw / 10f
            else -> raw
        }
        return if (celsius >= 1f && celsius <= 150f) celsius else null
    }

    private fun resolveTemperature() {
        tempResolved = true
        val battery = "/sys/class/power_supply/battery/temp"
        val batterySample = readTemperatureNode(battery, isBattery = true)
        if (batterySample != null) {
            tempNode = battery
            tempScale = batterySample.second
            tempNodeName = "battery_temp"
            return
        }
        val root = File("/sys/class/thermal")
        val zones = root.listFiles { file -> file.name.startsWith("thermal_zone") }
            ?.sortedBy { it.name }.orEmpty()
        val keywords = listOf("gpuss", "tsens", "mtktsgpu", "sgpu", "g3d", "skin")
        data class Zone(val type: String, val path: String)
        val discovered = ArrayList<Zone>()
        for (zone in zones) {
            val type = runCatching { File(zone, "type").readText().trim().lowercase(Locale.US) }.getOrNull() ?: continue
            discovered += Zone(type, File(zone, "temp").absolutePath)
        }
        for (keyword in keywords) {
            val match = discovered.firstOrNull { it.type.contains(keyword) } ?: continue
            val sample = readTemperatureNode(match.path, isBattery = false)
            if (sample != null) {
                tempNode = match.path
                tempScale = sample.second
                tempNodeName = "thermal:${match.type}"
                return
            }
        }
        tempNode = null
        tempNodeName = "--"
    }

    private fun readTemperatureNode(path: String, isBattery: Boolean): Pair<String, Float>? {
        val count = readRaw(path)
        if (count <= 0) {
            return null
        }
        val value = parseLong(0, count)
        if (value == Long.MIN_VALUE) {
            return null
        }
        val raw = value.toFloat()
        val divisor = when {
            isBattery -> 10f
            kotlin.math.abs(raw) > 1000f -> 1000f
            kotlin.math.abs(raw) > 150f -> 10f
            else -> 1f
        }
        val celsius = raw / divisor
        if (celsius < 1f || celsius > 150f) {
            return null
        }
        return path to divisor
    }

    private fun readTemperature(): Float {
        if (!tempResolved) {
            resolveTemperature()
        }
        val path = tempNode ?: return -1f
        val count = readRaw(path)
        if (count <= 0) {
            return -1f
        }
        val value = parseLong(0, count)
        if (value == Long.MIN_VALUE) {
            return -1f
        }
        return normalizeCelsiusSafe(value.toFloat() / tempScale)
    }

    private fun normalizeCelsiusSafe(celsius: Float): Float =
        if (celsius >= 1f && celsius <= 150f) celsius else -1f

    private fun resolvePower() {
        powerResolved = true
        val base = "/sys/class/power_supply/battery"
        if (File("$base/current_now").canRead() && File("$base/voltage_now").canRead()) {
            currentNode = "$base/current_now"
            voltageNode = "$base/voltage_now"
            powerNodeName = "battery_current_voltage"
        } else {
            currentNode = null
            voltageNode = null
            powerNodeName = "--"
        }
    }

    private fun readPower(): Float {
        if (!powerResolved) {
            resolvePower()
        }
        val currentPath = currentNode ?: return -1f
        val voltagePath = voltageNode ?: return -1f
        val currentCount = readRaw(currentPath)
        if (currentCount <= 0) {
            return -1f
        }
        val currentRaw = parseLong(0, currentCount)
        val voltageCount = readRaw(voltagePath)
        if (voltageCount <= 0) {
            return -1f
        }
        val voltageRaw = parseLong(0, voltageCount)
        if (currentRaw == Long.MIN_VALUE || voltageRaw == Long.MIN_VALUE) {
            return -1f
        }
        val voltageVolts = if (kotlin.math.abs(voltageRaw) > 100_000L) {
            voltageRaw / 1_000_000.0
        } else {
            voltageRaw / 1000.0
        }
        val currentAmps = if (kotlin.math.abs(currentRaw) > 10_000L) {
            currentRaw / 1_000_000.0
        } else {
            currentRaw / 1000.0
        }
        val watts = kotlin.math.abs(currentAmps * voltageVolts).toFloat()
        if (watts < 0f || watts > 30f) {
            return -1f
        }
        powerWindow[powerIndex] = watts
        powerIndex = (powerIndex + 1) % powerWindow.size
        if (powerSamples < powerWindow.size) {
            powerSamples += 1
        }
        var sum = 0f
        for (index in 0 until powerSamples) {
            sum += powerWindow[index]
        }
        return sum / powerSamples
    }
}
