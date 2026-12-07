package com.irvingguerra.litedash.feature.music

import org.junit.Assert.assertEquals
import org.junit.Test

/** La lista de una app se abre en su cola cuando la comparte; si no, en su biblioteca. */
class AppLibraryTabTest {
    @Test
    fun queueFirstWhenTheAppSharesIt() {
        assertEquals(LibraryTab.QUEUE, defaultLibraryTab(hasQueue = true))
    }

    @Test
    fun libraryWhenThereIsNoQueue() {
        assertEquals(LibraryTab.LIBRARY, defaultLibraryTab(hasQueue = false))
    }
}
