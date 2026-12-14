package com.example.batterymonitor

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.batterymonitor.data.BatteryReader
import com.example.batterymonitor.data.BatterySample
import com.example.batterymonitor.data.CurrentUnit
import com.example.batterymonitor.data.Settings
import com.example.batterymonitor.data.SignMode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlin.math.max
import kotlin.math.min

const val MAX_HISTORY = 300

data class SessionStats(
    val startMs: Long = 0L,
    val durationMs: Long = 0L,
    val samples: Int = 0,
    val minW: Double? = null,
    val maxW: Double? = null,
    val sumW: Double = 0.0,
    val powerSamples: Int = 0,
    val drainedWh: Double = 0.0,
    val chargedWh: Double = 0.0,
) {
    val avgW: Double? get() = if (powerSamples > 0) sumW / powerSamples else null
}

data class UiState(
    val latest: BatterySample? = null,
    val history: List<BatterySample> = emptyList(),
    val stats: SessionStats = SessionStats(),
) {
    fun append(s: BatterySample): UiState {
        val prev = latest
        var st = if (stats.samples == 0) stats.copy(startMs = s.timeMs) else stats
        val p = s.powerW
        if (p != null) {
            st = st.copy(
                minW = min(st.minW ?: p, p),
                maxW = max(st.maxW ?: p, p),
                sumW = st.sumW + p,
                powerSamples = st.powerSamples + 1,
            )
            val prevP = prev?.powerW
            val dtHours = if (prev != null) (s.timeMs - prev.timeMs) / 3_600_000.0 else 0.0
            // Integrate energy, skipping gaps (the app was in the background and stopped sampling).
            if (prevP != null && dtHours > 0 && dtHours < 10.0 / 3600) {
                val wh = (p + prevP) / 2 * dtHours
                st = if (wh < 0) st.copy(drainedWh = st.drainedWh - wh) else st.copy(chargedWh = st.chargedWh + wh)
            }
        }
        st = st.copy(samples = st.samples + 1, durationMs = s.timeMs - st.startMs)
        return UiState(latest = s, history = (history + s).takeLast(MAX_HISTORY), stats = st)
    }
}

class BatteryViewModel(app: Application) : AndroidViewModel(app) {

    private val prefs = app.getSharedPreferences("settings", Context.MODE_PRIVATE)
    private val reader = BatteryReader(app)

    private val _settings = MutableStateFlow(loadSettings())
    val settings: StateFlow<Settings> = _settings.asStateFlow()

    @Volatile private var current = UiState()
    @Volatile private var resetPending = false

    /** Samples only while the UI is collecting (screen visible), so the app costs nothing in the background. */
    val state: StateFlow<UiState> = flow {
        emit(current)
        while (true) {
            val sample = reader.read(_settings.value)
            if (resetPending) {
                resetPending = false
                current = UiState()
            }
            current = current.append(sample)
            emit(current)
            delay(_settings.value.intervalMs)
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), UiState())

    fun resetSession() {
        resetPending = true
    }

    fun updateSettings(s: Settings) {
        val old = _settings.value
        _settings.value = s
        prefs.edit()
            .putString("unit", s.unit.name)
            .putString("sign", s.sign.name)
            .putLong("interval", s.intervalMs)
            .apply()
        // Readings taken under a different unit or sign would mix in the graph and stats.
        if (old.unit != s.unit || old.sign != s.sign) resetSession()
    }

    private fun loadSettings() = Settings(
        unit = enumOrDefault(prefs.getString("unit", null), CurrentUnit.AUTO),
        sign = enumOrDefault(prefs.getString("sign", null), SignMode.AUTO),
        intervalMs = prefs.getLong("interval", 1_000L),
    )

    private inline fun <reified T : Enum<T>> enumOrDefault(name: String?, default: T): T =
        enumValues<T>().firstOrNull { it.name == name } ?: default
}
