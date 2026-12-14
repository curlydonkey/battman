package com.example.batterymonitor.data

import android.os.BatteryManager

/** How the kernel reports BATTERY_PROPERTY_CURRENT_NOW. The API says microamps, but some OEMs use milliamps. */
enum class CurrentUnit(val label: String) {
    AUTO("Auto-detect"),
    MICRO_AMPS("Microamps (µA)"),
    MILLI_AMPS("Milliamps (mA)"),
}

/** The API says positive current flows into the battery, but some devices report the opposite sign. */
enum class SignMode(val label: String) {
    AUTO("Auto-detect"),
    AS_REPORTED("As reported (+ = charging)"),
    INVERTED("Inverted (+ = discharging)"),
}

data class Settings(
    val unit: CurrentUnit = CurrentUnit.AUTO,
    val sign: SignMode = SignMode.AUTO,
    val intervalMs: Long = 1_000L,
)

data class Estimate(val label: String, val millis: Long)

/**
 * One snapshot of the battery. Current is normalised to microamps where
 * positive means charge flowing into the battery and negative means draining.
 */
data class BatterySample(
    val timeMs: Long,
    val levelPct: Float,
    val status: Int,
    val plugged: Int,
    val health: Int,
    val present: Boolean,
    val technology: String?,
    val voltageMv: Int,
    val temperatureC: Float,
    val currentUa: Long?,
    val currentAvgUa: Long?,
    val chargeCounterUah: Long?,
    val energyCounterNwh: Long?,
    val cycleCount: Int?,
    val chargeTimeRemainingMs: Long?,
    val designCapacityMah: Double?,
    val unitInUse: CurrentUnit,
    val signInverted: Boolean,
    /** Extra fields Zebra devices add to ACTION_BATTERY_CHANGED; null on other devices. */
    val zebra: ZebraBattery? = null,
) {
    /** Instantaneous power in watts: + charging, − discharging. */
    val powerW: Double?
        get() = currentUa?.let { voltageMv / 1000.0 * it / 1_000_000.0 }

    val isPlugged: Boolean get() = plugged != 0

    val isCharging: Boolean get() = status == BatteryManager.BATTERY_STATUS_CHARGING

    /** Full-charge capacity inferred from the charge counter and the level. Inaccurate at low levels, so skipped there. */
    val estimatedFullMah: Double?
        get() = chargeCounterUah
            ?.takeIf { levelPct >= 15f }
            ?.let { it / 1000.0 / (levelPct / 100.0) }

    val estimatedHealthPct: Double?
        get() {
            val full = estimatedFullMah ?: return null
            val design = designCapacityMah ?: return null
            return full / design * 100.0
        }

    val estimate: Estimate?
        get() {
            val ua = currentUa ?: return null
            val charge = chargeCounterUah
            // Net drain counts even when plugged in: a weak USB port can supply less than the phone uses.
            if (ua < 0 && charge != null) {
                val label = if (isPlugged) "Time to empty (on charger)" else "Time to empty"
                return Estimate(label, (charge.toDouble() / -ua * 3_600_000).toLong())
            }
            if (isCharging) {
                chargeTimeRemainingMs?.let { return Estimate("Time to full", it) }
                val full = estimatedFullMah
                if (ua > 0 && charge != null && full != null) {
                    val missingUah = (full * 1000 - charge).coerceAtLeast(0.0)
                    return Estimate("Time to full (est.)", (missingUah / ua * 3_600_000).toLong())
                }
            }
            return null
        }
}
