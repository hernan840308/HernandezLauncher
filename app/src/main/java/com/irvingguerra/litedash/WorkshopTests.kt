package com.irvingguerra.litedash

import android.content.ActivityNotFoundException
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.irvingguerra.litedash.core.ui.Button
import com.irvingguerra.litedash.core.ui.Label
import com.irvingguerra.litedash.core.ui.LocalColors
import com.irvingguerra.litedash.core.ui.TextInput
import com.irvingguerra.litedash.core.ui.Typography
import com.irvingguerra.litedash.core.vehicle.Signal
import com.irvingguerra.litedash.feature.obd.ObdState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Lo que se puede decir de la batería/alternador con el voltaje leído. */
internal enum class BatteryVerdict { NO_DATA, LOW, CHARGING, HIGH }

internal fun batteryVerdict(min: Float?, max: Float?): BatteryVerdict = when {
    min == null || max == null -> BatteryVerdict.NO_DATA
    max > 15.2f -> BatteryVerdict.HIGH
    min < 11.8f -> BatteryVerdict.LOW
    min >= 13.4f -> BatteryVerdict.CHARGING
    else -> BatteryVerdict.LOW
}

/** Una vuelta del registro: cuándo y qué valía cada señal que estaba a la vista. */
private data class SensorSample(val seconds: Int, val values: Map<String, Float?>)

/**
 * Taller → Pruebas: batería/alternador, registro de sensores a CSV y consola de lecturas.
 * Todo es de solo lectura; no borra códigos ni cambia nada del auto.
 */
@Composable
internal fun WorkshopTests(d: Dependencies) {
    val obd = d.obd
    val c = LocalColors.current
    SettingsCard(stringResource(R.string.tests_title), stringResource(R.string.tests_help)) {
        if (obd.state != ObdState.ON) Label(stringResource(R.string.tests_connect), Typography.body, c.textMuted)
    }
    BatteryTestCard(d)
    SensorLogCard(d)
    PidConsoleCard(d)
}

/** Voltaje durante 15 s: mínimo, máximo y promedio; dice si la batería va baja o si el alternador carga. */
@Composable
private fun BatteryTestCard(d: Dependencies) {
    val c = LocalColors.current
    val connected = d.obd.state == ObdState.ON
    var running by remember { mutableStateOf(false) }
    var volts by remember { mutableStateOf<List<Float>>(emptyList()) }
    LaunchedEffect(running) {
        if (!running) return@LaunchedEffect
        d.bus.want(Signal.VOLTAGE)
        val samples = mutableListOf<Float>()
        try {
            repeat(BATTERY_SAMPLES) {
                d.bus.value(Signal.VOLTAGE)?.let { samples += it }
                volts = samples.toList()
                delay((BATTERY_MS / BATTERY_SAMPLES).coerceAtLeast(100))
            }
        } finally {
            d.bus.unwant(Signal.VOLTAGE)
            running = false
        }
    }
    val min = volts.minOrNull()
    val max = volts.maxOrNull()
    val avg = volts.takeIf { it.isNotEmpty() }?.average()?.toFloat()
    val verdict = batteryVerdict(min, max)
    SettingsCard(stringResource(R.string.tests_battery), stringResource(R.string.tests_battery_help)) {
        if (volts.isNotEmpty()) {
            Label(
                stringResource(
                    R.string.tests_battery_values,
                    String.format(Locale.getDefault(), "%.2f", avg ?: 0f),
                    String.format(Locale.getDefault(), "%.2f", min ?: 0f),
                    String.format(Locale.getDefault(), "%.2f", max ?: 0f),
                ),
                Typography.body,
            )
        }
        val message = when (verdict) {
            BatteryVerdict.NO_DATA -> R.string.tests_battery_nodata
            BatteryVerdict.LOW -> R.string.tests_battery_low
            BatteryVerdict.CHARGING -> R.string.tests_battery_ok
            BatteryVerdict.HIGH -> R.string.tests_battery_high
        }
        Label(
            stringResource(message),
            Typography.small,
            if (verdict == BatteryVerdict.LOW || verdict == BatteryVerdict.HIGH) c.danger else c.textMuted,
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                stringResource(if (running) R.string.tests_running else R.string.tests_start),
                { if (!running) { volts = emptyList(); running = true } },
                primary = !running,
                enabled = connected && !running,
            )
            if (volts.isNotEmpty() && !running) Button(stringResource(R.string.tests_clear), { volts = emptyList() })
        }
    }
}

/** Graba las señales que el Taller tiene a la vista y las deja en un CSV. */
@Composable
private fun SensorLogCard(d: Dependencies) {
    val context = LocalContext.current
    val c = LocalColors.current
    val connected = d.obd.state == ObdState.ON
    val scope = rememberCoroutineScope()
    var recording by remember { mutableStateOf(false) }
    var samples by remember { mutableStateOf<List<SensorSample>>(emptyList()) }
    var saved by remember { mutableStateOf<String?>(null) }
    var failed by remember { mutableStateOf(false) }
    val export = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("text/csv")) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val text = csvText(samples)
        scope.launch {
            failed = !withContext(Dispatchers.IO) { writeText(context, uri, text) }
            if (!failed) saved = uri.toString()
        }
    }
    LaunchedEffect(recording) {
        if (!recording) return@LaunchedEffect
        val asked = listOf(
            Signal.SPEED, Signal.RPM, Signal.COOLANT, Signal.MAP, Signal.THROTTLE,
            Signal.VOLTAGE, Signal.O2_PRE, Signal.O2_POST, Signal.FUEL, Signal.MAF,
        ).filter(d.obd::canRead)
        for (signal in asked) d.bus.want(signal)
        val out = mutableListOf<SensorSample>()
        try {
            repeat(LOG_SECONDS) { second ->
                val signals = d.bus.wanted.sorted()
                out += SensorSample(second, signals.associateWith { d.bus.value(it) })
                samples = out.toList()
                delay(1_000)
            }
        } finally {
            for (signal in asked) d.bus.unwant(signal)
            recording = false
        }
    }
    SettingsCard(stringResource(R.string.tests_log), stringResource(R.string.tests_log_help)) {
        if (samples.isNotEmpty()) {
            Label(stringResource(R.string.tests_log_count, samples.size), Typography.body)
            d.bus.wanted.sorted().joinToString(", ").takeIf { it.isNotBlank() }?.let {
                Label(it, Typography.small, c.textMuted, maxLines = 2)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Button(
                stringResource(if (recording) R.string.tests_recording else R.string.tests_record),
                { if (!recording) { samples = emptyList(); saved = null; failed = false; recording = true } },
                primary = !recording,
                enabled = connected && !recording,
            )
            if (samples.isNotEmpty() && !recording) Button(stringResource(R.string.tests_save_csv), {
                try {
                    export.launch("sht-sensores.csv")
                } catch (_: ActivityNotFoundException) {
                    failed = true
                }
            }, primary = true)
            if (samples.isNotEmpty() && !recording) Button(stringResource(R.string.tests_clear), { samples = emptyList(); saved = null })
        }
        if (recording) Label(stringResource(R.string.tests_log_keep), Typography.small, c.textMuted)
        saved?.let { Label(stringResource(R.string.tests_saved), Typography.small, c.accent) }
        if (failed) Label(stringResource(R.string.tests_save_failed), Typography.small, c.danger)
    }
}

/** Consola para preguntar un PID o un comando de lectura al adaptador. */
@Composable
private fun PidConsoleCard(d: Dependencies) {
    val c = LocalColors.current
    val scope = rememberCoroutineScope()
    val connected = d.obd.state == ObdState.ON
    var command by remember { mutableStateOf("0100") }
    var answer by remember { mutableStateOf<String?>(null) }
    var sending by remember { mutableStateOf(false) }
    SettingsCard(stringResource(R.string.tests_console), stringResource(R.string.tests_console_help)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput(command, { command = it.take(12).uppercase() }, "010C", Modifier.width(180.dp))
            Button(stringResource(if (sending) R.string.tests_sending else R.string.tests_send), {
                if (sending) return@Button
                sending = true
                answer = null
                scope.launch {
                    answer = d.obd.rawCommand(command)
                    sending = false
                }
            }, primary = true, enabled = connected && !sending)
        }
        answer?.let { Label(it, Typography.small, c.textMuted, maxLines = 8) }
        Label(stringResource(R.string.tests_read_only), Typography.small, c.textMuted)
    }
}

private fun csvText(samples: List<SensorSample>): String {
    val signals = samples.flatMap { it.values.keys }.distinct().sorted()
    return buildString {
        append("second")
        for (s in signals) append(',').append(s)
        append('\n')
        for (row in samples) {
            append(row.seconds)
            for (s in signals) {
                append(',')
                row.values[s]?.let { append(String.format(Locale.US, "%.4f", it)) }
            }
            append('\n')
        }
    }
}

private fun writeText(context: android.content.Context, uri: Uri, text: String): Boolean = try {
    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray()) } != null
} catch (_: Exception) {
    false
}

private const val BATTERY_SAMPLES = 30
private const val BATTERY_MS = 15_000L
private const val LOG_SECONDS = 60
