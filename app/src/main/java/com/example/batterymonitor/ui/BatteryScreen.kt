package com.example.batterymonitor.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.batterymonitor.BatteryViewModel
import com.example.batterymonitor.R
import com.example.batterymonitor.SessionStats
import com.example.batterymonitor.data.BatterySample
import com.example.batterymonitor.data.CurrentUnit
import com.example.batterymonitor.data.Settings
import com.example.batterymonitor.data.SignMode
import com.example.batterymonitor.data.ZebraBattery
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BatteryScreen(vm: BatteryViewModel = viewModel()) {
    val state by vm.state.collectAsStateWithLifecycle()
    val settings by vm.settings.collectAsStateWithLifecycle()
    var showSettings by rememberSaveable { mutableStateOf(false) }
    var menuOpen by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_name)) },
                actions = {
                    IconButton(onClick = { menuOpen = true }) {
                        Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("Reset session stats") },
                            onClick = { menuOpen = false; vm.resetSession() },
                        )
                        DropdownMenuItem(
                            text = { Text("Measurement settings") },
                            onClick = { menuOpen = false; showSettings = true },
                        )
                    }
                },
            )
        },
    ) { padding ->
        val s = state.latest
        if (s == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = padding.calculateTopPadding() + 8.dp,
                    bottom = padding.calculateBottomPadding() + 24.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                item { HeroCard(s) }
                item { ChartCard(state.history, state.stats.avgW) }
                item { InfoCard("Live readings", liveRows(s)) }
                item { InfoCard("Capacity", capacityRows(s)) }
                s.zebra?.let { z -> item { InfoCard("Zebra battery", zebraRows(z)) } }
                item { InfoCard("Status", statusRows(s)) }
                item { InfoCard("This session", sessionRows(state.stats)) }
                item { InfoCard("Measurement", measurementRows(s)) }
            }
        }
    }

    if (showSettings) {
        SettingsDialog(settings, onChange = vm::updateSettings, onDismiss = { showSettings = false })
    }
}

private fun liveRows(s: BatterySample) = listOf(
    "Power" to formatPower(s.powerW),
    "Current (now)" to formatCurrent(s.currentUa),
    "Current (average)" to formatCurrent(s.currentAvgUa),
    "Voltage" to formatVoltage(s.voltageMv),
    "Temperature" to formatTemp(s.temperatureC),
    (s.estimate?.label ?: "Time remaining") to (s.estimate?.let { formatDuration(it.millis) } ?: "—"),
)

private fun capacityRows(s: BatterySample) = listOf(
    "Level" to String.format(Locale.getDefault(), "%.0f%%", s.levelPct),
    "Remaining charge" to formatMah(s.chargeCounterUah?.let { it / 1000.0 }),
    "Full charge capacity (est.)" to formatMah(s.estimatedFullMah),
    "Design capacity" to formatMah(s.designCapacityMah),
    "Battery health (est.)" to (s.estimatedHealthPct?.let { String.format(Locale.getDefault(), "%.0f%%", it) } ?: NOT_REPORTED),
    "Charge cycles" to (s.cycleCount?.toString() ?: NOT_REPORTED),
    "Energy remaining" to (s.energyCounterNwh?.let { String.format(Locale.getDefault(), "%.2f Wh", it / 1e9) } ?: NOT_REPORTED),
)

private fun zebraRows(z: ZebraBattery): List<Pair<String, String>> {
    val loc = Locale.getDefault()
    val wear = z.wearPct?.let { pct ->
        String.format(loc, "%.0f%% (%d of %d cycles)", pct, z.usageCount, z.decommissionThreshold)
    } ?: z.usageCount?.let { "$it cycles" } ?: NOT_REPORTED
    val replace = when (z.decommissioned) {
        true -> "Replace now"
        false -> "Not yet"
        null -> NOT_REPORTED
    }
    val made = z.manufactureDate?.let { date ->
        z.ageYears?.let { String.format(loc, "%s (%.1f years)", date, it) } ?: date
    } ?: NOT_REPORTED
    return listOf(
        "Wear" to wear,
        "Decommission flag" to replace,
        "Rated capacity" to formatMah(z.ratedCapacityMah?.toDouble()),
        "Manufactured" to made,
        "Part number" to (z.partNumber ?: NOT_REPORTED),
        "Serial number" to (z.serialNumber ?: NOT_REPORTED),
        "Lifetime charge (raw)" to (z.baseCumulativeCharge?.let { String.format(loc, "%,d", it) } ?: NOT_REPORTED),
        "Battery error" to (z.errorStatus?.let { if (it == 0) "None" else "Code $it" } ?: NOT_REPORTED),
        "Charger" to when (z.invalidCharger) {
            true -> "Invalid / unsupported"
            false -> "OK"
            null -> NOT_REPORTED
        },
    )
}

private fun statusRows(s: BatterySample) = listOf(
    "Status" to statusText(s.status),
    "Power source" to pluggedText(s.plugged),
    "Health" to healthText(s.health),
    "Technology" to (s.technology ?: NOT_REPORTED),
    "Battery present" to (if (s.present) "Yes" else "No"),
)

private fun sessionRows(st: SessionStats): List<Pair<String, String>> {
    fun wh(v: Double) = String.format(Locale.getDefault(), "%.1f mWh", v * 1000)
    return listOf(
        "Duration" to formatDuration(st.durationMs),
        "Samples" to st.samples.toString(),
        "Average power" to formatPower(st.avgW),
        "Peak draw" to (st.minW?.takeIf { it < 0 }?.let { formatPower(-it).removePrefix("+") } ?: "—"),
        "Peak charge" to (st.maxW?.takeIf { it > 0 }?.let { formatPower(it).removePrefix("+") } ?: "—"),
        "Energy drawn" to wh(st.drainedWh),
        "Energy charged" to wh(st.chargedWh),
    )
}

private fun measurementRows(s: BatterySample) = listOf(
    "Current unit from kernel" to (if (s.unitInUse == CurrentUnit.MILLI_AMPS) "mA" else "µA"),
    "Sign correction" to (if (s.signInverted) "Inverted" else "None"),
    "Sign convention" to "+ charging, − draining",
)

@Composable
private fun SettingsDialog(settings: Settings, onChange: (Settings) -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Done") } },
        title = { Text("Measurement settings") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Text("Current unit", style = MaterialTheme.typography.titleSmall)
                Text(
                    "Android specifies microamps, but some phones report milliamps. Override if the numbers look 1000× off.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                CurrentUnit.entries.forEach { u ->
                    RadioRow(u.label, settings.unit == u) { onChange(settings.copy(unit = u)) }
                }
                Text("Current sign", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                Text(
                    "Auto-detect learns the sign the first time the phone runs on battery.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                SignMode.entries.forEach { m ->
                    RadioRow(m.label, settings.sign == m) { onChange(settings.copy(sign = m)) }
                }
                Text("Refresh rate", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp))
                listOf(500L, 1_000L, 2_000L, 5_000L).forEach { ms ->
                    val label = if (ms < 1000) "$ms ms" else "${ms / 1000} s"
                    RadioRow(label, settings.intervalMs == ms) { onChange(settings.copy(intervalMs = ms)) }
                }
            }
        },
    )
}
