package com.example.batterymonitor.data

import android.content.Intent
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Battery data Zebra devices add to the ACTION_BATTERY_CHANGED broadcast. No permission or SDK
 * is needed. Zebra's own Battery Manager shows "wear" as usage count ÷ decommission threshold.
 */
data class ZebraBattery(
    val usageCount: Int?,
    val decommissionThreshold: Int?,
    val decommissioned: Boolean?,
    val ratedCapacityMah: Int?,
    val manufactureDate: String?,
    val partNumber: String?,
    val serialNumber: String?,
    val baseCumulativeCharge: Long?,
    val errorStatus: Int?,
    val invalidCharger: Boolean?,
) {
    val wearPct: Double?
        get() {
            val used = usageCount ?: return null
            val limit = decommissionThreshold?.takeIf { it > 0 } ?: return null
            return used * 100.0 / limit
        }

    /** Age in years from the manufacture date (yyyy-MM-dd), or null if it does not parse. */
    val ageYears: Double?
        get() = try {
            manufactureDate?.let { ChronoUnit.DAYS.between(LocalDate.parse(it.trim()), LocalDate.now()) / 365.25 }
        } catch (e: Exception) {
            null
        }

    companion object {
        private val MARKER_KEYS = listOf("battery_usage_numb", "ratedcapacity", "partnumber", "battery_decommission")

        fun from(intent: Intent?): ZebraBattery? {
            val extras = intent?.extras ?: return null
            if (MARKER_KEYS.none { extras.containsKey(it) }) return null

            // The extras' types are not documented (int, long or string), so read any of them as text.
            @Suppress("DEPRECATION")
            fun text(key: String): String? = extras.get(key)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            fun int(key: String) = text(key)?.toIntOrNull()
            fun bool(key: String) = text(key)?.let { it == "1" || it.equals("true", ignoreCase = true) }

            return ZebraBattery(
                usageCount = int("battery_usage_numb"),
                decommissionThreshold = int("battery_usage_decommission_threshold"),
                decommissioned = bool("battery_decommission"),
                ratedCapacityMah = int("ratedcapacity")?.takeIf { it > 0 },
                manufactureDate = text("mfd"),
                partNumber = text("partnumber"),
                serialNumber = text("serialnumber"),
                baseCumulativeCharge = text("base_cumulative_charge")?.toLongOrNull(),
                errorStatus = int("battery_error_status"),
                invalidCharger = bool("invalid_charger"),
            )
        }
    }
}
