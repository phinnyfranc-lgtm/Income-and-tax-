package com.aurum.wealth.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PotTest {
    @Test fun sharesEachReceipt() {
        assertEquals(2_000L, Pot.share(10_000L, 0.2))
        assertEquals(1L, Pot.share(100L, 0.005))
    }

    @Test fun cycleClosesOnTargetOrAfterThirtyDays() {
        assertTrue(Pot.isReady(1_000L, 0, 1, 1_000L))
        assertTrue(Pot.isReady(10L, 0, Pot.CYCLE_MILLIS, 1_000L))
        assertTrue(!Pot.isReady(999L, 0, Pot.CYCLE_MILLIS - 1, 1_000L))
        assertTrue(!Pot.isReady(0L, 0, Pot.CYCLE_MILLIS * 2, 1_000L))
        assertTrue(!Pot.isReady(1_000_000L, 0, 1, null))
        assertTrue(Pot.isReady(1L, 0, Pot.CYCLE_MILLIS, null))
    }

    @Test fun floorFallsWhenMoneyIsParkedAndKeepsTax() {
        assertEquals(800L, Pot.floor(1_000L, 500L, 300L))
        assertEquals(300L, Pot.floor(1_000L, 5_000L, 300L))
        assertEquals(200L, Pot.shortfall(800L, 600L))
        assertEquals(0L, Pot.shortfall(800L, null))
    }
}
