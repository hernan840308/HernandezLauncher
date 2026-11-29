package com.irvingguerra.litedash.feature.obd

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** VLinker MC+/FD y otros ELM327 deben quedar primero en la lista de adaptadores. */
class VLinkerTest {
    @Test
    fun recognizesVLinkerNames() {
        assertTrue(looksLikeObd("VLinker MC+"))
        assertTrue(looksLikeObd("vLinker FD"))
        assertTrue(looksLikeObd("V-LINK"))
        assertTrue(looksLikeObd("Vgate iCar Pro"))
        assertTrue(looksLikeObd("OBDII"))
        assertFalse(looksLikeObd("Galaxy S23"))
        assertFalse(looksLikeObd("AUDI MMI"))
    }
}
