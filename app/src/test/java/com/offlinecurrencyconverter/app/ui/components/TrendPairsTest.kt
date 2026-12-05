package com.offlinecurrencyconverter.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class TrendPairsTest {
    @Test
    fun threeRowsGiveThreePairsInRowOrder() {
        assertEquals(listOf(0 to 1, 0 to 2, 1 to 2), trendPairs(3))
    }

    @Test
    fun fourRowsGiveSixPairs() {
        assertEquals(6, trendPairs(4).size)
    }

    @Test
    fun fewerThanTwoRowsGiveNoPairs() {
        assertEquals(emptyList<Pair<Int, Int>>(), trendPairs(1))
    }
}
