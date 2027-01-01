package com.irvingguerra.litedash.feature.obd

/**
 * Lo que acepta la consola del Taller: solo lectura del auto o preguntas inocuas al ELM327.
 * Nada de borrar códigos, cambiar protocolos ni mandar comandos de escritura.
 */
private val READ_ONLY = Regex("""^(0[12379A][0-9A-F]{0,6}|AT(DP|DPN|RV|I|@1))$""")

/** El comando limpio que se puede mandar, o null si no es una lectura permitida. */
internal fun readOnlyObdCommand(raw: String): String? {
    val command = raw.trim().uppercase().replace(" ", "")
    return command.takeIf { READ_ONLY.matches(it) }
}
