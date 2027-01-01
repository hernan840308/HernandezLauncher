package com.irvingguerra.litedash

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class VehicleCenterTest {
    @Test
    fun realEconomyNeedsTwoFillsAndLiters() {
        assertEquals(12.5f, realKmPerLiter(1000, 1500, 40f)!!, 0.001f)
        assertNull(realKmPerLiter(null, 1500, 40f))
        assertNull(realKmPerLiter(1500, 1500, 40f))
        assertNull(realKmPerLiter(1000, 1500, 0f))
    }

    @Test
    fun batteryVerdictUsesMinAndMax() {
        assertEquals(BatteryVerdict.NO_DATA, batteryVerdict(null, null))
        assertEquals(BatteryVerdict.LOW, batteryVerdict(11.2f, 12.4f))
        assertEquals(BatteryVerdict.LOW, batteryVerdict(12.4f, 13.1f))
        assertEquals(BatteryVerdict.CHARGING, batteryVerdict(13.8f, 14.4f))
        assertEquals(BatteryVerdict.HIGH, batteryVerdict(14.8f, 15.8f))
    }
}
