package com.irvingguerra.litedash.feature.obd

import com.irvingguerra.litedash.core.vehicle.Signal
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unidades y límites de AI Taller: lo que ve el servidor y cada cuánto se captura. */
class TallerCloudTest {
    @Test
    fun unitsMatchTheDashboard() {
        assertEquals("km/h", unitOf(Signal.SPEED))
        assertEquals("rpm", unitOf(Signal.RPM))
        assertEquals("°C", unitOf(Signal.COOLANT))
        assertEquals("V", unitOf(Signal.VOLTAGE))
        assertEquals("kPa", unitOf(Signal.MAP))
        assertEquals("%", unitOf(Signal.FUEL_TRIM_LONG))
        assertEquals("g/s", unitOf(Signal.MAF))
        assertEquals("", unitOf("desconocida"))
    }

    @Test
    fun intervalIsKeptBetweenFiveSecondsAndFiveMinutes() {
        assertEquals(5, clampInterval(1))
        assertEquals(5, clampInterval(0))
        assertEquals(15, clampInterval(15))
        assertEquals(300, clampInterval(9999))
    }
}
