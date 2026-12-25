package com.jarvis.assistant.platform.telemetry

import android.app.ActivityManager
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import com.jarvis.assistant.core.model.DeviceTelemetrySnapshot
import com.jarvis.assistant.core.model.ThermalStateLabel
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Reads real Android OS hardware telemetry (zero fabricated values):
 * - Free / total RAM via ActivityManager.MemoryInfo
 * - Battery level & charging state via sticky ACTION_BATTERY_CHANGED intent
 * - Thermal status via PowerManager.currentThermalStatus (API 29+)
 */
@Singleton
class DeviceTelemetryMonitor @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    fun capture(): DeviceTelemetrySnapshot {
        val activityManager = context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        activityManager.getMemoryInfo(memInfo)

        val batteryIntent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
        val level = batteryIntent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = batteryIntent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100) ?: 100
        val batteryPct = if (level >= 0 && scale > 0) ((level * 100) / scale).coerceIn(0, 100) else -1
        val status = batteryIntent?.getIntExtra(BatteryManager.EXTRA_STATUS, -1) ?: -1
        val isCharging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        val thermal = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val powerManager = context.getSystemService(Context.POWER_SERVICE) as PowerManager
            when (powerManager.currentThermalStatus) {
                PowerManager.THERMAL_STATUS_NONE -> ThermalStateLabel.NOMINAL
                PowerManager.THERMAL_STATUS_LIGHT -> ThermalStateLabel.LIGHT
                PowerManager.THERMAL_STATUS_MODERATE -> ThermalStateLabel.MODERATE
                PowerManager.THERMAL_STATUS_SEVERE -> ThermalStateLabel.SEVERE
                PowerManager.THERMAL_STATUS_CRITICAL,
                PowerManager.THERMAL_STATUS_EMERGENCY,
                PowerManager.THERMAL_STATUS_SHUTDOWN,
                -> ThermalStateLabel.CRITICAL
                else -> ThermalStateLabel.UNKNOWN
            }
        } else {
            ThermalStateLabel.UNKNOWN
        }

        return DeviceTelemetrySnapshot(
            freeRamMb = memInfo.availMem / (1024L * 1024L),
            totalRamMb = memInfo.totalMem / (1024L * 1024L),
            batteryPercent = batteryPct,
            isCharging = isCharging,
            thermalState = thermal,
            capturedAtEpochMs = System.currentTimeMillis(),
        )
    }
}
