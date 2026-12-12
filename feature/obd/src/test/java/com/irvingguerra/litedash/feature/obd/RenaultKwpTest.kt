package com.irvingguerra.litedash.feature.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** El marco 21A2 del Sim321: régimen, agua, aire y batería con las escalas del XML DDT2000. */
class RenaultKwpTest {
    private fun frame(): IntArray = IntArray(20).apply {
        this[8] = 0x03; this[9] = 0x20 // 800 rpm
        this[14] = 112                 // 112 * 0.625 - 40 = 30 °C
        this[15] = 120                 // 35 °C de aire
        this[16] = 175                 // 175 * 0.032 + 8 = 13.6 V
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
    fun rejectsATooShortReply() {
        assertNull(parse21A2(IntArray(4)))
    }
}
