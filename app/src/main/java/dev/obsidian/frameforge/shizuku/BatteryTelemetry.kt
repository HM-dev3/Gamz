package dev.obsidian.frameforge.shizuku

import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import kotlin.math.abs

object BatteryTelemetry {

    data class Reading(
        val tempC: Float = -1f,
        val powerW: Float = -1f,
        val levelPct: Int = -1,
        val rawCurrent: Int = Int.MIN_VALUE,
        val rawVoltage: Int = -1,
        val charging: Boolean = false
    )

    @Volatile
    var lastReading: Reading = Reading()
        private set

    fun read(context: Context): Reading {
        val manager = context.getSystemService(BatteryManager::class.java)
        val sticky = runCatching {
            context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        }.getOrNull()
        val tempTenths = sticky?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, Int.MIN_VALUE) ?: Int.MIN_VALUE
        val tempC = if (tempTenths != Int.MIN_VALUE && tempTenths > -400 && tempTenths < 1500) {
            tempTenths / 10f
        } else {
            -1f
        }
        val voltageRaw = sticky?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, -1) ?: -1
        val status = sticky?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val plugged = sticky?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0
        val charging = plugged != 0 || status == BatteryManager.BATTERY_STATUS_CHARGING || status == BatteryManager.BATTERY_STATUS_FULL
        val currentRaw = runCatching {
            manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW) ?: Int.MIN_VALUE
        }.getOrDefault(Int.MIN_VALUE)
        val powerW = if (!charging && voltageRaw > 0 && currentRaw != Int.MIN_VALUE && currentRaw != 0) {
            val voltageVolts = if (abs(voltageRaw) > 100_000) voltageRaw / 1_000_000.0 else voltageRaw / 1000.0
            val wattsIfMicro = abs(currentRaw) * voltageVolts / 1_000_000.0
            val wattsIfMilli = abs(currentRaw) * voltageVolts / 1000.0
            when {
                wattsIfMicro in 0.15..20.0 -> wattsIfMicro
                wattsIfMilli in 0.15..20.0 -> wattsIfMilli
                else -> -1.0
            }
        } else {
            -1.0
        }
        val capacity = runCatching {
            manager?.getIntProperty(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: -1
        }.getOrDefault(-1).let { value ->
            if (value in 0..100) {
                value
            } else {
                val level = sticky?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
                val scale = sticky?.getIntExtra(BatteryManager.EXTRA_SCALE, -1) ?: -1
                if (level >= 0 && scale > 0) (level * 100 / scale) else -1
            }
        }
        val reading = Reading(
            tempC = tempC,
            powerW = if (powerW > 0.0) powerW.toFloat() else -1f,
            levelPct = capacity,
            rawCurrent = currentRaw,
            rawVoltage = voltageRaw,
            charging = charging
        )
        lastReading = reading
        return reading
    }

    fun merge(context: Context, metrics: SystemMetrics): SystemMetrics {
        val reading = read(context)
        val batteryWatts = reading.powerW
        return metrics.copy(
            tempC = if (metrics.tempC >= 0f) metrics.tempC else reading.tempC,
            tempNode = if (metrics.tempC >= 0f) metrics.tempNode else if (reading.tempC >= 0f) "battery_manager" else metrics.tempNode,
            powerW = when {
                metrics.powerW >= 0f -> metrics.powerW
                batteryWatts >= 0f -> batteryWatts
                else -> -1f
            },
            powerNode = when {
                metrics.powerW >= 0f -> metrics.powerNode
                batteryWatts >= 0f -> "battery_manager"
                else -> "--"
            }
        )
    }
}
