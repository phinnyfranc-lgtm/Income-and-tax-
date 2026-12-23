package com.aurum.wealth.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerTest {
    @Test fun ninetyOneDayBillLosesToInflationAfterTax() {
        val bill = Defaults.instruments.first { it.id == "tbill91" }
        assertTrue(Planner.realReturn(bill.netNominal, 0.076) < 0)
    }

    @Test fun requiredContributionReachesTheTarget() {
        val required = Planner.requiredMonthly(1_000_000_000L, 20_000_000L, 0.11, 60)
        val reached = Planner.projected(20_000_000L, required, 0.11, 60)
        assertEquals(1_000_000_000L, reached, 100L)
    }

    @Test fun zeroReturnIsPlainSaving() {
        assertEquals(14_400_000L, Planner.projected(0, 1_200_000L, 0.0, 12))
    }
}