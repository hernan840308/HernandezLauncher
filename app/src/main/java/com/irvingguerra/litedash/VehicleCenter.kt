package com.irvingguerra.litedash

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import org.json.JSONArray
import org.json.JSONObject
import java.text.DateFormat
import java.util.Date
import java.util.Locale

/** Datos del coche que no vienen del escáner: nombre, matrícula, motor y notas. */
internal data class VehicleProfile(
    val alias: String = "",
    val plate: String = "",
    val year: String = "",
    val engine: String = "",
    val notes: String = "",
)

/** Un llenado de tanque: kilómetros del tablero, litros y precio. */
internal data class FuelFill(val at: Long, val km: Int, val liters: Float, val price: Float?)

/** Un servicio o reparación del expediente. */
internal data class MaintenanceEntry(val at: Long, val km: Int, val kind: String, val cost: Float?, val note: String)

/** Rendimiento real entre dos llenados: km recorridos por litro; null si no hay dos o los litros no sirven. */
internal fun realKmPerLiter(previousKm: Int?, km: Int, liters: Float): Float? {
    if (previousKm == null || km <= previousKm || liters <= 0f) return null
    return (km - previousKm) / liters
}

/** El expediente se guarda en su propio almacén; los respaldos lo incluyen. */
internal class VehicleCenterStore(context: Context) {
    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    var profile by mutableStateOf(readProfile())
        private set
    var fills by mutableStateOf(readFills())
        private set
    var maintenance by mutableStateOf(readMaintenance())
        private set

    fun saveProfile(value: VehicleProfile) {
        profile = value
        prefs.edit().putString(KEY_PROFILE, encodeProfile(value).toString()).apply()
    }

    fun addFill(km: Int, liters: Float, price: Float?) {
        val list = (fills + FuelFill(System.currentTimeMillis(), km, liters, price)).takeLast(MAX_FILLS)
        fills = list
        prefs.edit().putString(KEY_FILLS, encodeFills(list).toString()).apply()
    }

    fun addMaintenance(km: Int, kind: String, cost: Float?, note: String) {
        val list = (maintenance + MaintenanceEntry(System.currentTimeMillis(), km, kind, cost, note)).takeLast(MAX_MAINTENANCE)
        maintenance = list
        prefs.edit().putString(KEY_MAINTENANCE, encodeMaintenance(list).toString()).apply()
    }

    fun removeMaintenance(entry: MaintenanceEntry) {
        val list = maintenance - entry
        maintenance = list
        prefs.edit().putString(KEY_MAINTENANCE, encodeMaintenance(list).toString()).apply()
    }

    private fun readProfile(): VehicleProfile = runCatching {
        val o = JSONObject(prefs.getString(KEY_PROFILE, null) ?: return VehicleProfile())
        VehicleProfile(o.optString("alias"), o.optString("plate"), o.optString("year"), o.optString("engine"), o.optString("notes"))
    }.getOrDefault(VehicleProfile())

    private fun readFills(): List<FuelFill> = runCatching {
        val a = JSONArray(prefs.getString(KEY_FILLS, "[]"))
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            FuelFill(o.optLong("at"), o.optInt("km"), o.optDouble("liters", 0.0).toFloat(), o.optDouble("price", Double.NaN).takeIf { it.isFinite() }?.toFloat())
        }
    }.getOrDefault(emptyList())

    private fun readMaintenance(): List<MaintenanceEntry> = runCatching {
        val a = JSONArray(prefs.getString(KEY_MAINTENANCE, "[]"))
        (0 until a.length()).mapNotNull { i ->
            val o = a.optJSONObject(i) ?: return@mapNotNull null
            MaintenanceEntry(o.optLong("at"), o.optInt("km"), o.optString("kind"), o.optDouble("cost", Double.NaN).takeIf { it.isFinite() }?.toFloat(), o.optString("note"))
        }
    }.getOrDefault(emptyList())

    companion object {
        const val PREFS = "vehicle_center"
        private const val KEY_PROFILE = "profile"
        private const val KEY_FILLS = "fills"
        private const val KEY_MAINTENANCE = "maintenance"
        private const val MAX_FILLS = 100
        private const val MAX_MAINTENANCE = 300
    }
}

private fun encodeProfile(p: VehicleProfile) = JSONObject()
    .put("alias", p.alias).put("plate", p.plate).put("year", p.year).put("engine", p.engine).put("notes", p.notes)

private fun encodeFills(list: List<FuelFill>) = JSONArray().apply {
    for (f in list) put(JSONObject().put("at", f.at).put("km", f.km).put("liters", f.liters.toDouble()).put("price", f.price?.toDouble() ?: JSONObject.NULL))
}

private fun encodeMaintenance(list: List<MaintenanceEntry>) = JSONArray().apply {
    for (m in list) put(JSONObject().put("at", m.at).put("km", m.km).put("kind", m.kind).put("cost", m.cost?.toDouble() ?: JSONObject.NULL).put("note", m.note))
}

/** Taller → Viajes: perfil, rendimiento real, expediente y última parada del compañero. */
@Composable
internal fun VehicleCenterCards(d: Dependencies) {
    val context = LocalContext.current
    val store = remember { VehicleCenterStore(context) }
    VehicleProfileCard(store)
    FuelRealCard(store)
    MaintenanceCard(store)
    LastSpotCard()
}

@Composable
private fun VehicleProfileCard(store: VehicleCenterStore) {
    val c = LocalColors.current
    var alias by remember { mutableStateOf(store.profile.alias) }
    var plate by remember { mutableStateOf(store.profile.plate) }
    var year by remember { mutableStateOf(store.profile.year) }
    var engine by remember { mutableStateOf(store.profile.engine) }
    var notes by remember { mutableStateOf(store.profile.notes) }
    SettingsCard(stringResource(R.string.vehicle_profile), stringResource(R.string.vehicle_profile_help)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput(alias, { alias = it.take(40) }, stringResource(R.string.vehicle_alias), Modifier.weight(1f))
            TextInput(plate, { plate = it.take(16) }, stringResource(R.string.vehicle_plate), Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput(year, { year = it.filter(Char::isDigit).take(4) }, stringResource(R.string.vehicle_year), Modifier.weight(1f), number = true)
            TextInput(engine, { engine = it.take(24) }, stringResource(R.string.vehicle_engine), Modifier.weight(1f))
        }
        TextInput(notes, { notes = it.take(200) }, stringResource(R.string.vehicle_notes), Modifier.fillMaxWidth())
        Button(stringResource(R.string.design_save), {
            store.saveProfile(VehicleProfile(alias.trim(), plate.trim(), year.trim(), engine.trim(), notes.trim()))
        }, primary = true)
        if (store.profile.alias.isNotBlank()) Label(store.profile.alias, Typography.small, c.textMuted)
    }
}

@Composable
private fun FuelRealCard(store: VehicleCenterStore) {
    val c = LocalColors.current
    val locale = Locale.getDefault()
    var km by remember { mutableStateOf("") }
    var liters by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    val last = store.fills.lastOrNull()
    val kmNow = km.toIntOrNull()
    val litersNow = liters.replace(',', '.').toFloatOrNull()
    val real = realKmPerLiter(last?.km, kmNow ?: 0, litersNow ?: 0f)
    SettingsCard(stringResource(R.string.vehicle_fuel_real), stringResource(R.string.vehicle_fuel_real_help)) {
        if (last != null) Label(stringResource(R.string.vehicle_last_fill, last.km, String.format(locale, "%.2f", last.liters)), Typography.small, c.textMuted)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput(km, { km = it.filter(Char::isDigit).take(7) }, stringResource(R.string.vehicle_km), Modifier.width(130.dp), number = true)
            TextInput(liters, { liters = it.take(7) }, stringResource(R.string.vehicle_liters), Modifier.width(110.dp), number = true)
            TextInput(price, { price = it.take(8) }, stringResource(R.string.fuel_price), Modifier.width(110.dp), number = true)
        }
        real?.let { Label(stringResource(R.string.vehicle_real_result, String.format(locale, "%.2f", it)), Typography.subtitle, c.accent) }
        Button(stringResource(R.string.vehicle_add_fill), {
            if (kmNow != null && litersNow != null && litersNow > 0f) {
                store.addFill(kmNow, litersNow, price.replace(',', '.').toFloatOrNull()?.takeIf { it > 0f })
                km = ""; liters = ""; price = ""
            }
        }, primary = true, enabled = kmNow != null && litersNow != null && litersNow > 0f)
        val recent = store.fills.takeLast(3).reversed()
        for (f in recent) {
            val economy = store.fills.getOrNull(store.fills.indexOf(f) - 1)?.let { realKmPerLiter(it.km, f.km, f.liters) }
            Label(
                stringResource(R.string.vehicle_fill_row, f.km, String.format(locale, "%.2f", f.liters)) +
                    (economy?.let { " · " + String.format(locale, "%.2f", it) + " km/L" } ?: ""),
                Typography.small, c.textMuted, maxLines = 1,
            )
        }
    }
}

@Composable
private fun MaintenanceCard(store: VehicleCenterStore) {
    val c = LocalColors.current
    val locale = Locale.getDefault()
    var km by remember { mutableStateOf("") }
    var kind by remember { mutableStateOf("") }
    var cost by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    SettingsCard(stringResource(R.string.vehicle_maintenance), stringResource(R.string.vehicle_maintenance_help)) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            TextInput(km, { km = it.filter(Char::isDigit).take(7) }, stringResource(R.string.vehicle_km), Modifier.width(120.dp), number = true)
            TextInput(kind, { kind = it.take(40) }, stringResource(R.string.vehicle_service_kind), Modifier.weight(1f))
            TextInput(cost, { cost = it.take(8) }, stringResource(R.string.vehicle_cost), Modifier.width(110.dp), number = true)
        }
        TextInput(note, { note = it.take(120) }, stringResource(R.string.vehicle_note), Modifier.fillMaxWidth())
        val fallback = stringResource(R.string.vehicle_service_default)
        Button(stringResource(R.string.vehicle_add_service), {
            store.addMaintenance(km.toIntOrNull() ?: 0, kind.trim().ifBlank { fallback }, cost.replace(',', '.').toFloatOrNull(), note.trim())
            km = ""; kind = ""; cost = ""; note = ""
        }, primary = true, enabled = kind.isNotBlank() || note.isNotBlank())
        val dates = remember(locale) { DateFormat.getDateInstance(DateFormat.MEDIUM, locale) }
        for (m in store.maintenance.takeLast(6).reversed()) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Label("${dates.format(Date(m.at))} · ${m.km} km · ${m.kind}", Typography.body, maxLines = 1)
                    if (m.note.isNotBlank()) Label(m.note, Typography.small, c.textMuted, maxLines = 1)
                }
                m.cost?.let { Label(String.format(locale, "%.2f", it), Typography.body, c.accent) }
                Button(stringResource(R.string.remove), { store.removeMaintenance(m) })
            }
        }
    }
}

@Composable
private fun LastSpotCard() {
    val context = LocalContext.current
    val c = LocalColors.current
    val spot = remember { lastSavedSpot(context) }
    SettingsCard(stringResource(R.string.vehicle_last_spot), stringResource(R.string.vehicle_last_spot_help)) {
        if (spot == null) {
            Label(stringResource(R.string.vehicle_no_spot), Typography.body, c.textMuted)
        } else {
            val minutes = ((System.currentTimeMillis() - spot.at) / 60_000).coerceAtLeast(0)
            Label(stringResource(R.string.vehicle_spot_age, minutes), Typography.body)
            Label(String.format(Locale.US, "%.6f, %.6f", spot.lat, spot.lon), Typography.small, c.textMuted)
            Button(stringResource(R.string.vehicle_open_map), {
                runCatching {
                    context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("geo:${spot.lat},${spot.lon}?q=${spot.lat},${spot.lon}")))
                }
            }, primary = true)
        }
    }
}
