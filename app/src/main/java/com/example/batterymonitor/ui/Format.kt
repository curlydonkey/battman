package com.example.batterymonitor.ui

import android.os.BatteryManager
import java.util.Locale
import kotlin.math.abs

const val NOT_REPORTED = "Not reported"

private fun f(pattern: String, vararg args: Any): String = String.format(Locale.getDefault(), pattern, *args)

/** Uses a real minus sign so negative values line up with positive ones. */
private fun signed(pattern: String, v: Double): String =
    (if (v < 0) "−" else if (v > 0) "+" else "") + f(pattern, abs(v))

fun formatPower(w: Double?): String = w?.let { signed("%.2f W", it) } ?: NOT_REPORTED

fun formatCurrent(ua: Long?): String = ua?.let { signed("%.0f mA", it / 1000.0) } ?: NOT_REPORTED

fun formatVoltage(mv: Int): String = if (mv > 0) f("%.3f V", mv / 1000.0) else NOT_REPORTED

fun formatTemp(c: Float): String = f("%.1f °C", c)

fun formatMah(mah: Double?): String = mah?.let { f("%,.0f mAh", it) } ?: NOT_REPORTED

fun formatDuration(ms: Long): String {
    val totalMin = ms / 60_000
    val h = totalMin / 60
    val m = totalMin % 60
    return when {
        h >= 48 -> "${h / 24}d ${h % 24}h"
        h > 0 -> "${h}h ${m}m"
        m > 0 -> "${m}m"
        else -> "${ms / 1000}s"
    }
}

fun statusText(status: Int): String = when (status) {
    BatteryManager.BATTERY_STATUS_CHARGING -> "Charging"
    BatteryManager.BATTERY_STATUS_DISCHARGING -> "Discharging"
    BatteryManager.BATTERY_STATUS_FULL -> "Full"
    BatteryManager.BATTERY_STATUS_NOT_CHARGING -> "Not charging"
    else -> "Unknown"
}

fun pluggedText(plugged: Int): String = when (plugged) {
    0 -> "Battery"
    BatteryManager.BATTERY_PLUGGED_AC -> "AC charger"
    BatteryManager.BATTERY_PLUGGED_USB -> "USB"
    BatteryManager.BATTERY_PLUGGED_WIRELESS -> "Wireless"
    8 -> "Dock" // BATTERY_PLUGGED_DOCK, API 33
    else -> "External ($plugged)"
}

fun healthText(health: Int): String = when (health) {
    BatteryManager.BATTERY_HEALTH_GOOD -> "Good"
    BatteryManager.BATTERY_HEALTH_OVERHEAT -> "Overheating"
    BatteryManager.BATTERY_HEALTH_DEAD -> "Dead"
    BatteryManager.BATTERY_HEALTH_OVER_VOLTAGE -> "Over voltage"
    BatteryManager.BATTERY_HEALTH_UNSPECIFIED_FAILURE -> "Failure"
    BatteryManager.BATTERY_HEALTH_COLD -> "Cold"
    else -> "Unknown"
}
