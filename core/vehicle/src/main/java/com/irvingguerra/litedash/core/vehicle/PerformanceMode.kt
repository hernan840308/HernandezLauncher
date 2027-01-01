package com.irvingguerra.litedash.core.vehicle

/**
 * Modo rendimiento: la pantalla pide menos trabajo cuando el equipo va justo (1 GB de RAM o una pantalla lenta).
 * Lo prende Ajustes y lo leen el OBD, el inicio y la música; apagado no cambia nada.
 */
object PerformanceMode {
    @Volatile
    var enabled: Boolean = false
}
