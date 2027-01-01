package com.irvingguerra.litedash.feature.music

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RadioDialTest {
    @Test
    fun readsFmAndAmFromTitleOrArtist() {
        assertEquals(RadioStation(false, 91.1f), parseRadioStation("FM 91.1"))
        assertEquals(RadioStation(false, 104.5f), parseRadioStation("Radio Nacional · FM 104,5"))
        assertEquals(RadioStation(true, 1220f), parseRadioStation("AM 1220"))
    }

    @Test
    fun ignoresTextThatIsNotAStation() {
        assertNull(parseRadioStation("Spotify"))
        assertNull(parseRadioStation("FM 200.0"))
        assertNull(parseRadioStation("AM 10"))
    }
}
