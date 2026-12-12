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
) {
    fun pids(): List<TallerPid> = listOfNotNull(
        rpm?.let { TallerPid("RPM", Signal.RPM, it, "rpm") },
        coolant?.let { TallerPid("COOL", Signal.COOLANT, it, "°C") },
        intake?.let { TallerPid("AIRT", Signal.INTAKE, it, "°C") },
        battery?.let { TallerPid("BATT", Signal.VOLTAGE, it, "V") },
    )
}

/**
 * El XML DDT cuenta bytes desde el principio de la respuesta; según el ELM quite o no los dos bytes
 * 61 A2, el índice cambia. Se prueban tres desfases y se queda el que da valores creíbles.
 */
internal fun parse21A2(body: IntArray): RenaultLive? {
    for ((rpmAt, coolAt, battAt) in listOf(Triple(8, 14, 16), Triple(9, 15, 17), Triple(10, 16, 18))) {
        val rpm = u16(body, rpmAt) ?: continue
        val coolant = body.getOrNull(coolAt)?.let { it * 0.625f - 40f } ?: continue
        val intake = body.getOrNull(coolAt + 1)?.let { it * 0.625f - 40f }
        val battery = body.getOrNull(battAt)?.let { it * 0.032f + 8f } ?: continue
        if (rpm !in 0f..8_000f || coolant !in -40f..150f || battery !in 8f..16f) continue
        return RenaultLive(rpm, coolant, intake, battery)
    }
    return null
}

private fun u16(b: IntArray, at: Int): Float? {
    val hi = b.getOrNull(at) ?: return null
    val lo = b.getOrNull(at + 1) ?: return null
    return ((hi shl 8) or lo).toFloat()
}

internal object RenaultKwp {
    /** Señales que este modo puede publicar (para `canRead` y los widgets). */
    val signals = setOf(Signal.RPM, Signal.COOLANT, Signal.INTAKE, Signal.VOLTAGE)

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

    private fun restore(e: Elm327) {
        runCatching { e.command("ATSP0") }
        runCatching { e.command("ATD") }
    }

}
