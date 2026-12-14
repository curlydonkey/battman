package com.example.batterymonitor.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.example.batterymonitor.data.BatterySample
import java.util.Locale
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

@Composable
fun HeroCard(s: BatterySample) {
    val power = s.powerW
    val charging = (s.currentUa ?: 0L) > 0
    val accent = if (charging) ChargeColor else DrainColor
    ElevatedCard(Modifier.fillMaxWidth()) {
        Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    text = when {
                        power == null -> "Power"
                        charging -> "Charging at"
                        else -> "Drawing"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = power?.let { String.format(Locale.getDefault(), "%.2f W", abs(it)) } ?: "n/a",
                    style = MaterialTheme.typography.displayMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (power == null) MaterialTheme.colorScheme.onSurface else accent,
                )
                Text(
                    text = "${formatCurrent(s.currentUa)} · ${formatVoltage(s.voltageMv)}",
                    style = MaterialTheme.typography.bodyMedium,
                )
                Text(
                    text = "${statusText(s.status)} · ${pluggedText(s.plugged)} · ${formatTemp(s.temperatureC)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                s.estimate?.let {
                    Text(
                        text = "${it.label}: ${formatDuration(it.millis)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            LevelRing(s.levelPct, accent, Modifier.size(104.dp))
        }
    }
}

@Composable
fun LevelRing(pct: Float, color: Color, modifier: Modifier = Modifier) {
    val track = MaterialTheme.colorScheme.surfaceVariant
    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val stroke = 10.dp.toPx()
            val topLeft = Offset(stroke / 2, stroke / 2)
            val arcSize = Size(size.width - stroke, size.height - stroke)
            drawArc(track, -90f, 360f, useCenter = false, topLeft = topLeft, size = arcSize,
                style = Stroke(stroke, cap = StrokeCap.Round))
            drawArc(color, -90f, 360f * pct.coerceIn(0f, 100f) / 100f, useCenter = false,
                topLeft = topLeft, size = arcSize, style = Stroke(stroke, cap = StrokeCap.Round))
        }
        Text("${pct.roundToInt()}%", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
    }
}

enum class Metric(
    val label: String,
    val unit: String,
    val includeZero: Boolean,
    val value: (BatterySample) -> Double?,
) {
    POWER("Power", "W", true, { it.powerW }),
    CURRENT("Current", "mA", true, { s -> s.currentUa?.let { it / 1000.0 } }),
    VOLTAGE("Voltage", "V", false, { it.voltageMv / 1000.0 }),
    TEMPERATURE("Temperature", "°C", false, { it.temperatureC.toDouble() }),
}

@Composable
fun ChartCard(history: List<BatterySample>, avgPowerW: Double?) {
    var metric by rememberSaveable { mutableStateOf(Metric.POWER) }
    val values = history.mapNotNull { metric.value(it) }
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp)) {
            Text("Live graph", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.primary)
            Row(
                Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Metric.entries.forEach { m ->
                    FilterChip(selected = m == metric, onClick = { metric = m }, label = { Text(m.label) })
                }
            }
            LineChart(values, metric, Modifier.fillMaxWidth().height(180.dp))
            val now = values.lastOrNull()
            val caption = buildString {
                if (now != null) append("Now ${axisLabel(now, metric)}")
                if (metric == Metric.POWER && avgPowerW != null) append(" · session avg ${axisLabel(avgPowerW, metric)}")
                append(" · last ${history.size} samples")
            }.removePrefix(" · ")
            Text(
                caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 8.dp),
            )
        }
    }
}

private fun axisLabel(v: Double, metric: Metric): String {
    val pattern = when (metric) {
        Metric.POWER -> "%.2f %s"
        Metric.CURRENT -> "%.0f %s"
        Metric.VOLTAGE -> "%.3f %s"
        Metric.TEMPERATURE -> "%.1f %s"
    }
    return String.format(Locale.getDefault(), pattern, v, metric.unit)
}

@Composable
fun LineChart(values: List<Double>, metric: Metric, modifier: Modifier = Modifier) {
    if (values.size < 2) {
        Box(modifier, contentAlignment = Alignment.Center) {
            Text("Collecting data…", color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        return
    }
    val lineColor = when (metric) {
        Metric.POWER, Metric.CURRENT -> if (values.last() > 0) ChargeColor else DrainColor
        else -> MaterialTheme.colorScheme.primary
    }
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val zeroColor = MaterialTheme.colorScheme.outline

    var lo = values.min()
    var hi = values.max()
    if (metric.includeZero) {
        lo = min(lo, 0.0)
        hi = max(hi, 0.0)
    }
    if (hi - lo < 1e-6) {
        hi += 0.5
        lo -= 0.5
    }
    val pad = (hi - lo) * 0.08
    if (!(metric.includeZero && lo == 0.0)) lo -= pad
    if (!(metric.includeZero && hi == 0.0)) hi += pad

    Row(modifier) {
        Column(
            Modifier.fillMaxHeight().padding(end = 6.dp),
            verticalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(axisLabel(hi, metric), style = MaterialTheme.typography.labelSmall)
            Text(axisLabel(lo, metric), style = MaterialTheme.typography.labelSmall)
        }
        Canvas(Modifier.weight(1f).fillMaxHeight()) {
            fun y(v: Double) = ((hi - v) / (hi - lo) * size.height).toFloat()
            val step = size.width / (values.size - 1)

            for (k in 0..4) {
                val gy = size.height * k / 4f
                drawLine(gridColor, Offset(0f, gy), Offset(size.width, gy), strokeWidth = 1f)
            }
            if (lo < 0 && hi > 0) {
                drawLine(
                    zeroColor, Offset(0f, y(0.0)), Offset(size.width, y(0.0)),
                    strokeWidth = 1.5f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 8f)),
                )
            }

            val line = Path()
            values.forEachIndexed { i, v ->
                if (i == 0) line.moveTo(0f, y(v)) else line.lineTo(i * step, y(v))
            }
            val baseline = if (metric.includeZero) y(0.0) else size.height
            val fill = Path().apply {
                addPath(line)
                lineTo(size.width, baseline)
                lineTo(0f, baseline)
                close()
            }
            drawPath(fill, Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))))
            drawPath(line, lineColor, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

@Composable
fun InfoCard(title: String, rows: List<Pair<String, String>>) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier.padding(bottom = 4.dp),
            )
            rows.forEachIndexed { i, (label, value) ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f))
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        value,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.End,
                        color = if (value == NOT_REPORTED) MaterialTheme.colorScheme.outline
                        else MaterialTheme.colorScheme.onSurface,
                    )
                }
            }
        }
    }
}

@Composable
fun RadioRow(label: String, selected: Boolean, onClick: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .selectable(selected = selected, onClick = onClick, role = Role.RadioButton)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null)
        Spacer(Modifier.width(8.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium)
    }
}
