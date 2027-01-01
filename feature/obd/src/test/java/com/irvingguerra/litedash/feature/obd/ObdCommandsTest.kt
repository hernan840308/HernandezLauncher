package com.irvingguerra.litedash.feature.obd

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class ObdCommandsTest {
    @Test
    fun acceptsReadOnlyCommands() {
        assertEquals("0100", readOnlyObdCommand(" 0100 "))
        assertEquals("0902", readOnlyObdCommand("09 02"))
        assertEquals("03", readOnlyObdCommand("03"))
        assertEquals("ATRV", readOnlyObdCommand("atrv"))
        assertEquals("ATDPN", readOnlyObdCommand("ATDPN"))
    }

    @Test
    fun rejectsWritesAndResets() {
        assertNull(readOnlyObdCommand("04"))
        assertNull(readOnlyObdCommand("ATZ"))
        assertNull(readOnlyObdCommand("ATE0"))
        assertNull(readOnlyObdCommand("2F"))
        assertNull(readOnlyObdCommand(""))
    }
}
