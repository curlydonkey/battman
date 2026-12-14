package com.example.batterymonitor.data

import android.annotation.SuppressLint
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import kotlin.math.abs
import kotlin.math.max

/**
 * Reads the battery from two sources: the sticky ACTION_BATTERY_CHANGED broadcast
 * (level, voltage, temperature, health...) and BatteryManager properties (current, counters).
 * Neither needs a permission.
 */
class BatteryReader(private val context: Context) {

    private val batteryManager = context.getSystemService(Context.BATTERY_SERVICE) as BatteryManager
    private val designCapacityMah: Double? = readDesignCapacity()

    private var maxAbsRawCurrent = 0L
    private var learnedInvert: Boolean? = null

    fun read(settings: Settings): BatterySample {
        // A null receiver just returns the last sticky broadcast; nothing stays registered.
        val intent: Intent? = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))

        val level = intent?.getIntExtra(BatteryManager.EXTRA_LEVEL, -1) ?: -1
        val scale = intent?.getIntExtra(BatteryManager.EXTRA_SCALE, 100)?.takeIf { it > 0 } ?: 100
        val levelPct = if (level >= 0) level * 100f / scale
        else (property(BatteryManager.BATTERY_PROPERTY_CAPACITY) ?: 0L).toFloat()
        val plugged = intent?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0

        // Current: detect unit, then normalise sign so + means charging.
        val rawNow = property(BatteryManager.BATTERY_PROPERTY_CURRENT_NOW)
        val rawAvg = property(BatteryManager.BATTERY_PROPERTY_CURRENT_AVERAGE)
        if (rawNow != null) maxAbsRawCurrent = max(maxAbsRawCurrent, abs(rawNow))
        val unit = when (settings.unit) {
            // Phones draw well over 20 mA while the screen is on; values that never pass 20000 are milliamps.
            CurrentUnit.AUTO -> if (maxAbsRawCurrent in 1 until 20_000) CurrentUnit.MILLI_AMPS else CurrentUnit.MICRO_AMPS
            else -> settings.unit
        }
        fun toMicroAmps(v: Long) = if (unit == CurrentUnit.MILLI_AMPS) v * 1000 else v

        val nowUa = rawNow?.let(::toMicroAmps)
        // Unplugged, the battery can only be discharging, so a positive reading means the sign is flipped.
        if (nowUa != null && nowUa != 0L && plugged == 0) learnedInvert = nowUa > 0
        val invert = when (settings.sign) {
            SignMode.AUTO -> learnedInvert ?: false
            SignMode.AS_REPORTED -> false
            SignMode.INVERTED -> true
        }
        fun signed(v: Long?) = v?.let { if (invert) -it else it }
        val zebra = ZebraBattery.from(intent)

        return BatterySample(
            timeMs = System.currentTimeMillis(),
            levelPct = levelPct,
            status = intent?.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN)
                ?: BatteryManager.BATTERY_STATUS_UNKNOWN,
            plugged = plugged,
            health = intent?.getIntExtra(BatteryManager.EXTRA_HEALTH, BatteryManager.BATTERY_HEALTH_UNKNOWN)
                ?: BatteryManager.BATTERY_HEALTH_UNKNOWN,
            present = intent?.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true) ?: true,
            technology = intent?.getStringExtra(BatteryManager.EXTRA_TECHNOLOGY)?.takeIf { it.isNotBlank() },
            voltageMv = normaliseVoltage(intent?.getIntExtra(BatteryManager.EXTRA_VOLTAGE, 0) ?: 0),
            temperatureC = (intent?.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) ?: 0) / 10f,
            currentUa = signed(nowUa),
            currentAvgUa = signed(rawAvg?.let(::toMicroAmps)),
            chargeCounterUah = readChargeCounter(levelPct),
            energyCounterNwh = property(BatteryManager.BATTERY_PROPERTY_ENERGY_COUNTER)?.takeIf { it > 0 },
            cycleCount = if (Build.VERSION.SDK_INT >= 34) {
                intent?.getIntExtra(BatteryManager.EXTRA_CYCLE_COUNT, -1)?.takeIf { it >= 0 }
            } else null,
            chargeTimeRemainingMs = if (Build.VERSION.SDK_INT >= 28) {
                batteryManager.computeChargeTimeRemaining().takeIf { it > 0 }
            } else null,
            // The manufacturer's rated capacity beats the PowerProfile value read by reflection.
            designCapacityMah = zebra?.ratedCapacityMah?.toDouble() ?: designCapacityMah,
            unitInUse = unit,
            signInverted = invert,
            zebra = zebra,
        )
    }

    /** Returns null when the property is not supported (Long.MIN_VALUE, or Int.MIN_VALUE on some builds). */
    private fun property(id: Int): Long? {
        val v = batteryManager.getLongProperty(id)
        return if (v == Long.MIN_VALUE || v == Int.MIN_VALUE.toLong()) null else v
    }

    /** Charge counter should be µAh; some devices report mAh. A "full" capacity under 100 mAh gives that away. */
    private fun readChargeCounter(levelPct: Float): Long? {
        val raw = property(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)?.takeIf { it > 0 } ?: return null
        if (levelPct <= 0f) return raw
        val impliedFull = raw / (levelPct / 100.0)
        return if (impliedFull < 100_000) raw * 1000 else raw
    }

    /** Voltage should be mV; some devices report volts or microvolts. */
    private fun normaliseVoltage(v: Int): Int = when {
        v <= 0 -> 0
        v < 100 -> v * 1000
        v > 100_000 -> v / 1000
        else -> v
    }

    /**
     * There is no public API for design capacity. The framework's PowerProfile holds it and
     * many devices expose it through reflection; when that fails the app just shows "Not reported".
     */
    @SuppressLint("PrivateApi")
    private fun readDesignCapacity(): Double? = try {
        val cls = Class.forName("com.android.internal.os.PowerProfile")
        val profile = cls.getConstructor(Context::class.java).newInstance(context)
        (cls.getMethod("getBatteryCapacity").invoke(profile) as? Double)?.takeIf { it > 1000.0 }
    } catch (e: Throwable) {
        null
    }
}
