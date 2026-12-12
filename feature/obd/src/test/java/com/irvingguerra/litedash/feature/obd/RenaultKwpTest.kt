package com.irvingguerra.litedash.feature.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** El marco 21A2 del Sim321: régimen, agua, aire y batería con las escalas del XML DDT2000. */
class RenaultKwpTest {
    private fun frame(): IntArray = IntArray(20).apply {
        this[7] = 0x03; this[8] = 0x20 // 800 rpm
        this[13] = 112                 // 112 * 0.625 - 40 = 30 °C
        this[14] = 120                 // 35 °C de aire
        this[15] = 175                 // 175 * 0.032 + 8 = 13.6 V
    }

    @Test
    fun readsTheDdtOffsets() {
        val live = parse21A2(frame())
        assertNotNull(live)
        assertEquals(800f, live!!.rpm)
        assertEquals(30f, live.coolant!!, 0.01f)
        assertEquals(35f, live.intake!!, 0.01f)
        assertEquals(13.6f, live.battery!!, 0.01f)
    }

    @Test
    fun readsTheRealSymbolFrame() {
        // Respuesta real del EMS3132 (sin los bytes 61 A2): 753 rpm, 60 °C, 45 °C y 13,66 V.
        val hex = "A000C28898000002F146170929A088B11F37"
        val body = IntArray(hex.length / 2) { hex.substring(it * 2, it * 2 + 2).toInt(16) }
        val live = parse21A2(body)
        assertNotNull(live)
        assertEquals(753f, live!!.rpm)
        assertEquals(60f, live.coolant!!, 0.01f)
        assertEquals(45f, live.intake!!, 0.01f)
        assertEquals(13.664f, live.battery!!, 0.01f)
    }

    @Test
    fun rejectsATooShortReply() {
        assertNull(parse21A2(IntArray(4)))
    }
}
