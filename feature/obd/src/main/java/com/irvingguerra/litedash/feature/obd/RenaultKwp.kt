package com.irvingguerra.litedash.feature.obd

import com.irvingguerra.litedash.core.vehicle.Signal

/**
 * Lectura Renault específica para los ECU Sim321/EMS3132 (Symbol/Clio/Kangoo X35). No usan los PIDs
 * OBD genéricos: hablan KWP2000 en la línea K a 10.4 kbaud, con el motor en la dirección 0x7A y
 * peticiones del servicio 21. Los marcos salen del XML DDT2000 del Sim321:
 * - `21A2`: régimen, temperaturas, tensión de batería, sondas.
 * - `21A8`: papillo y pedal (se puede añadir después).
 *
 * Se configura el ELM327 como lo hace Renolink/Torque: KWP rápido, `ATIB10`, cabecera `82 7A F1`.
 */
internal data class RenaultLive(
    val rpm: Float?,
    val coolant: Float?,
    val intake: Float?,
    val battery: Float?,
    val o2Pre: Float? = null,
    val o2Post: Float? = null,
    val mapKpa: Float? = null,
    val tps: Float? = null,
) {
    fun withExtras(extras: RenaultExtras?): RenaultLive = if (extras == null) this else copy(mapKpa = extras.mapKpa, tps = extras.tps)

    fun pids(): List<TallerPid> = listOfNotNull(
        rpm?.let { TallerPid("RPM", Signal.RPM, it, "rpm") },
        coolant?.let { TallerPid("COOL", Signal.COOLANT, it, "°C") },
        intake?.let { TallerPid("AIRT", Signal.INTAKE, it, "°C") },
        battery?.let { TallerPid("BATT", Signal.VOLTAGE, it, "V") },
        o2Pre?.let { TallerPid("O2PRE", Signal.O2_PRE, it, "V") },
        o2Post?.let { TallerPid("O2POST", Signal.O2_POST, it, "V") },
        mapKpa?.let { TallerPid("MAP", Signal.MAP, it, "kPa") },
        tps?.let { TallerPid("TPS", Signal.THROTTLE, it, "%") },
    )
}

/** Lo que viene de otros marcos Renault: presión de admisión (21A1) y posición del acelerador (21A8). */
internal data class RenaultExtras(val mapKpa: Float?, val tps: Float?)

/** `21A8`: posición del acelerador, FirstByte 16 del DDT menos 3 = 13; 0–100 %. */
internal fun parse21A8(body: IntArray): Float? =
    body.getOrNull(13)?.let { it * 400f / 1023f }?.takeIf { it in 0f..100f }

/** `21A1`: presión absoluta del múltiple, FirstByte 15 menos 3 = 12; mb → kPa. */
internal fun parse21A1(body: IntArray): Float? =
    u16(body, 12)?.let { (it * 0.0578125f + 103f) / 10f }?.takeIf { it in 10f..250f }

/**
 * El XML DDT cuenta los `FirstByte` sobre la trama completa, que incluye la cabecera KWP de 3 bytes
 * (formato, destino, origen). El ELM la quita, así que los índices del DDT bajan 3: régimen en 7,
 * agua en 13, aire en 14 y batería en 15. Comprobado con el marco real del Symbol:
 * `61A2A000C28898000002F146170929A088B11F37` → 753 rpm, 60 °C, 45 °C y 13,66 V.
 */
internal fun parse21A2(body: IntArray): RenaultLive? {
    val rpm = u16(body, 7) ?: return null
    val coolant = body.getOrNull(13)?.let { it * 0.625f - 40f } ?: return null
    val intake = body.getOrNull(14)?.let { it * 0.625f - 40f }
    val battery = body.getOrNull(15)?.let { it * 0.032f + 8f } ?: return null
    if (rpm !in 0f..8_000f || coolant !in -40f..150f || battery !in 8f..16f) return null
    // DDT FirstByte 14/15 son las sondas; el ELM quita 3 bytes de cabecera → 11 y 12.
    val o2Pre = body.getOrNull(11)?.let { it * 0.00976f }?.takeIf { it in 0f..1.5f }
    val o2Post = body.getOrNull(12)?.let { it * 0.00976f }?.takeIf { it in 0f..1.5f }
    return RenaultLive(rpm, coolant, intake, battery, o2Pre, o2Post)
}

private fun u16(b: IntArray, at: Int): Float? {
    val hi = b.getOrNull(at) ?: return null
    val lo = b.getOrNull(at + 1) ?: return null
    return ((hi shl 8) or lo).toFloat()
}

internal object RenaultKwp {
    /** Señales que este modo puede publicar (para `canRead` y los widgets). */
    val signals = setOf(
        Signal.RPM, Signal.COOLANT, Signal.INTAKE, Signal.VOLTAGE,
        Signal.O2_PRE, Signal.O2_POST, Signal.MAP, Signal.THROTTLE,
    )

    /**
     * Recetas de inicialización Renault KWP. Renolink/Torque usan KWP rápido con `ATIIA7A` y la
     * cabecera 82 7A F1; algunos clones piden 5 baudios o `ATFI`. Se prueban en orden y se registra
     * cuál contesta.
     */
    private val recipes = listOf(
        "KWP rápido Torque" to listOf("ATSP5", "ATAL", "ATIIA7A", "ATSH827AF1", "81"),
        "KWP rápido IB10" to listOf("ATSP5", "ATIB10", "ATAL", "ATIIA7A", "ATSH827AF1", "81"),
        "KWP rápido ATFI" to listOf("ATSP5", "ATAL", "ATIIA7A", "ATSH817AF1", "ATFI", "81"),
        "KWP 5 baudios" to listOf("ATSP4", "ATIB10", "ATAL", "ATIIA7A", "ATSH827AF1", "ATSI", "81"),
        "KWP 5 baudios 81" to listOf("ATSP4", "ATIB10", "ATAL", "ATIIA7A", "ATSH817AF1", "ATSI", "81"),
    )

    /** Prepara el ELM y comprueba que el motor contesta el marco 21A2. */
    fun start(e: Elm327): Boolean {
        for ((name, commands) in recipes) {
            try {
                for (cmd in commands) e.command(cmd, if (cmd == "81" || cmd == "ATSI" || cmd == "ATFI") 2_500 else 3_000)
                val live = read(e)
                if (live != null) {
                    e.note("Renault: conectado con $name")
                    return true
                }
            } catch (x: Exception) {
                e.note("Renault $name: ${detailOf(x)}")
            }
        }
        e.note("Renault: el motor no contestó 21A2 con ninguna receta")
        restore(e)
        return false
    }

    /** Una lectura del marco 21A2; null si el motor no contesta o la respuesta no es creíble. */
    fun read(e: Elm327): RenaultLive? {
        val lines = try {
            e.command("21A2", 4_000)
        } catch (x: Exception) {
            e.note("Renault 21A2: ${detailOf(x)}")
            return null
        }
        val body = (afterHead("61A2", lines) ?: afterHead("61", lines))?.let(::hexBytes) ?: run {
            e.note("Renault 21A2 sin datos: ${lines.joinToString("|")}")
            return null
        }
        if (body.size < 12) {
            e.note("Renault 21A2 corto (${body.size}): ${lines.joinToString("|")}")
            return null
        }
        e.note("Renault 21A2 crudo: ${lines.joinToString("|")}")
        val live = parse21A2(body)
        if (live == null) e.note("Renault 21A2 no creíble (${body.size}): ${lines.joinToString("|")}")
        else e.note("Renault 21A2: rpm=${live.rpm?.toInt()} agua=${live.coolant?.let { "%.1f".format(it) }} aire=${live.intake?.let { "%.1f".format(it) } ?: "-"} bat=${live.battery?.let { "%.2f".format(it) }}")
        return live
    }

    /**
     * Marcos extra: `21A8` trae la posición del acelerador (FirstByte 16 → 13) y `21A1` la presión
     * absoluta del múltiple (FirstByte 15 → 12, mb). Se piden aparte y más espaciados para no saturar
     * el KWP de 10,4 kbaud.
     */
    fun readExtras(e: Elm327): RenaultExtras? {
        val tps = try {
            val lines = e.command("21A8", 4_000)
            val body = (afterHead("61A8", lines) ?: afterHead("61", lines))?.let(::hexBytes)
            body?.let(::parse21A8)
        } catch (x: Exception) {
            e.note("Renault 21A8: ${detailOf(x)}")
            null
        }
        val map = try {
            val lines = e.command("21A1", 4_000)
            val body = (afterHead("61A1", lines) ?: afterHead("61", lines))?.let(::hexBytes)
            body?.let(::parse21A1)
        } catch (x: Exception) {
            e.note("Renault 21A1: ${detailOf(x)}")
            null
        }
        if (tps == null && map == null) return null
        return RenaultExtras(map, tps)
    }

    private fun restore(e: Elm327) {
        runCatching { e.command("ATSP0") }
        runCatching { e.command("ATD") }
    }

}
