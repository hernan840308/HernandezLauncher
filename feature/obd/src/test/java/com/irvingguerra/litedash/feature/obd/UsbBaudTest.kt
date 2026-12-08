package com.irvingguerra.litedash.feature.obd

import org.junit.Assert.assertEquals
import org.junit.Test

/** El divisor del FT230X del VLinker FS: 115200 de fábrica y el caso especial de 2 Mbaud. */
class UsbBaudTest {
    @Test
    fun factorySpeedUsesDivisor26() {
        assertEquals(26, UsbLink.ftdiBaud(115_200).first)
    }

    @Test
    fun twoMegaBaudIsTheSpecialDivisorOne() {
        // El FT230X no admite divisores entre 1 y 2: 2 Mbaud se pide con divisor 1, no con 1.5.
        assertEquals(1, UsbLink.ftdiBaud(2_000_000).first)
    }

    @Test
    fun oneMegaBaudUsesDivisorThree() {
        assertEquals(3, UsbLink.ftdiBaud(1_000_000).first)
    }
}
