package dev.obsidian.frameforge.overlay

import android.content.Context
import dev.obsidian.frameforge.shizuku.BatteryTelemetry
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import androidx.compose.runtime.Immutable
import kotlin.math.ceil
import kotlin.math.max

@Immutable
data class SessionRecord(
    val id: Long = 0L,
    val packageName: String = "",
    val gameLabel: String = "",
    val startedAt: Long = 0L,
    val durationMs: Long = 0L,
    val avgFps: Float = 0f,
    val low1Fps: Float = 0f,
    val peakTempC: Float = -1f,
    val avgPowerW: Float = -1f,
    val peakPowerW: Float = -1f,
    val batteryUsedPct: Int = 0,
    val multiplier: Float = 1f,
    val modeLabel: String = "OFF"
)

class SessionHistoryStore(context: Context) {

    private val file = File(context.applicationContext.filesDir, "sessions.json")
    private val mutable = MutableStateFlow<List<SessionRecord>>(emptyList())
    val sessions: StateFlow<List<SessionRecord>> = mutable.asStateFlow()
    private var loaded = false

    @Synchronized
    fun ensureLoaded() {
        if (loaded) {
            return
        }
        loaded = true
        mutable.value = load()
    }

    @Synchronized
    fun add(record: SessionRecord) {
        ensureLoaded()
        val next = (listOf(record) + mutable.value).take(MAX_SESSIONS)
        mutable.value = next
        save(next)
    }

    private fun load(): List<SessionRecord> {
        if (!file.exists()) {
            return emptyList()
        }
        return runCatching {
            val array = JSONArray(file.readText())
            val result = ArrayList<SessionRecord>()
            for (index in 0 until minOf(array.length(), MAX_SESSIONS)) {
                val item = array.optJSONObject(index) ?: continue
                result += SessionRecord(
                    id = item.optLong("id", 0L),
                    packageName = item.optString("packageName"),
                    gameLabel = item.optString("gameLabel"),
                    startedAt = item.optLong("startedAt", 0L),
                    durationMs = item.optLong("durationMs", 0L),
                    avgFps = item.optDouble("avgFps", 0.0).toFloat(),
                    low1Fps = item.optDouble("low1Fps", 0.0).toFloat(),
                    peakTempC = item.optDouble("peakTempC", -1.0).toFloat(),
                    avgPowerW = item.optDouble("avgPowerW", -1.0).toFloat(),
                    peakPowerW = item.optDouble("peakPowerW", -1.0).toFloat(),
                    batteryUsedPct = item.optInt("batteryUsedPct", 0),
                    multiplier = item.optDouble("multiplier", 1.0).toFloat(),
                    modeLabel = item.optString("modeLabel", "OFF")
                )
            }
            result
        }.getOrDefault(emptyList())
    }

    private fun save(records: List<SessionRecord>) {
        runCatching {
            val array = JSONArray()
            records.forEach { record ->
                array.put(
                    JSONObject()
                        .put("id", record.id)
                        .put("packageName", record.packageName)
                        .put("gameLabel", record.gameLabel)
                        .put("startedAt", record.startedAt)
                        .put("durationMs", record.durationMs)
                        .put("avgFps", record.avgFps.toDouble())
                        .put("low1Fps", record.low1Fps.toDouble())
                        .put("peakTempC", record.peakTempC.toDouble())
                        .put("avgPowerW", record.avgPowerW.toDouble())
                        .put("peakPowerW", record.peakPowerW.toDouble())
                        .put("batteryUsedPct", record.batteryUsedPct)
                        .put("multiplier", record.multiplier.toDouble())
                        .put("modeLabel", record.modeLabel)
                )
            }
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(array.toString())
            if (file.exists()) {
                file.delete()
            }
            tmp.renameTo(file)
        }
    }

    private companion object {
        const val MAX_SESSIONS = 20
    }
}

class SessionTracker(
    context: Context,
    private val store: SessionHistoryStore
) {
    private val appContext = context.applicationContext
    private var active = false
    private var startAtMs = 0L
    private var packageName = ""
    private var gameLabel = ""
    private var multiplier = 1f
    private var modeLabel = "OFF"
    private var fpsSum = 0f
    private var fpsCount = 0
    private var tempPeak = -1f
    private var powerSum = 0f
    private var powerCount = 0
    private var powerPeak = -1f
    private var batteryStart = -1
    private val histogram = IntArray(HIST_BUCKETS)
    private var histogramCount = 0
    private var previousIntervals: List<Float> = emptyList()

    val isActive: Boolean
        get() = active

    fun start(pkg: String, label: String, multiplier: Float, modeLabel: String) {
        if (active) {
            cancel()
        }
        active = true
        startAtMs = System.currentTimeMillis()
        packageName = pkg
        gameLabel = label
        this.multiplier = multiplier
        this.modeLabel = modeLabel
        fpsSum = 0f
        fpsCount = 0
        tempPeak = -1f
        powerSum = 0f
        powerCount = 0
        powerPeak = -1f
        batteryStart = BatteryTelemetry.read(appContext).levelPct
        histogram.fill(0)
        histogramCount = 0
        previousIntervals = emptyList()
    }

    fun updateConfig(multiplier: Float, modeLabel: String) {
        if (active) {
            this.multiplier = multiplier
            this.modeLabel = modeLabel
        }
    }

    fun accumulate(snapshot: EngineLiveSnapshot) {
        if (!active || snapshot.paused) {
            return
        }
        val fps = if (snapshot.currentFps > 0) snapshot.currentFps.toFloat() else snapshot.outFps.toFloat()
        if (fps > 0f) {
            fpsSum += fps
            fpsCount += 1
        }
        if (snapshot.tempC >= 0f) {
            tempPeak = if (tempPeak < 0f) snapshot.tempC else max(tempPeak, snapshot.tempC)
        }
        if (snapshot.powerW >= 0f) {
            powerSum += snapshot.powerW
            powerCount += 1
            powerPeak = if (powerPeak < 0f) snapshot.powerW else max(powerPeak, snapshot.powerW)
        }
        val intervals = snapshot.frameIntervalsMs
        if (intervals.isNotEmpty()) {
            val overlap = overlapCount(previousIntervals, intervals)
            val fresh = if (overlap > 0) {
                intervals.drop(overlap)
            } else {
                intervals.takeLast(minOf(intervals.size, 12))
            }
            fresh.forEach { addInterval(it) }
            previousIntervals = intervals
        }
    }

    fun finish(): SessionRecord? {
        if (!active) {
            return null
        }
        active = false
        val duration = System.currentTimeMillis() - startAtMs
        val pkg = packageName
        val label = gameLabel
        val result = if (duration >= MIN_DURATION_MS && pkg.isNotBlank() && pkg != "dev.obsidian.frameforge") {
            val batteryEnd = BatteryTelemetry.read(appContext).levelPct
            val batteryUsed = if (batteryStart >= 0 && batteryEnd >= 0) max(0, batteryStart - batteryEnd) else 0
            SessionRecord(
                id = System.currentTimeMillis(),
                packageName = pkg,
                gameLabel = label,
                startedAt = startAtMs,
                durationMs = duration,
                avgFps = if (fpsCount > 0) fpsSum / fpsCount else 0f,
                low1Fps = computeLow1(),
                peakTempC = tempPeak,
                avgPowerW = if (powerCount > 0) powerSum / powerCount else -1f,
                peakPowerW = powerPeak,
                batteryUsedPct = batteryUsed,
                multiplier = multiplier,
                modeLabel = modeLabel
            )
        } else {
            null
        }
        packageName = ""
        gameLabel = ""
        previousIntervals = emptyList()
        if (result != null) {
            store.add(result)
        }
        return result
    }

    fun cancel() {
        active = false
        packageName = ""
        gameLabel = ""
        previousIntervals = emptyList()
    }

    private fun addInterval(ms: Float) {
        if (!ms.isFinite() || ms <= 0f) {
            return
        }
        val index = (ms / HIST_STEP_MS).toInt().coerceIn(0, HIST_BUCKETS - 1)
        histogram[index] += 1
        histogramCount += 1
    }

    private fun computeLow1(): Float {
        if (histogramCount < 5) {
            return 0f
        }
        val target = ceil(histogramCount * 0.99).toInt().coerceAtLeast(1)
        var cumulative = 0
        for (index in 0 until HIST_BUCKETS) {
            cumulative += histogram[index]
            if (cumulative >= target) {
                val worstMs = (index + 1) * HIST_STEP_MS
                return if (worstMs > 0f) 1000f / worstMs else 0f
            }
        }
        return 0f
    }

    private fun overlapCount(previous: List<Float>, next: List<Float>): Int {
        val maxOverlap = minOf(previous.size, next.size)
        if (maxOverlap <= 0) {
            return 0
        }
        for (count in maxOverlap downTo 1) {
            var matches = true
            val prevOffset = previous.size - count
            for (index in 0 until count) {
                if (kotlin.math.abs(previous[prevOffset + index] - next[index]) > 0.01f) {
                    matches = false
                    break
                }
            }
            if (matches) {
                return count
            }
        }
        return 0
    }

    private companion object {
        const val MIN_DURATION_MS = 30_000L
        const val HIST_STEP_MS = 0.5f
        const val HIST_BUCKETS = 201
    }
}
