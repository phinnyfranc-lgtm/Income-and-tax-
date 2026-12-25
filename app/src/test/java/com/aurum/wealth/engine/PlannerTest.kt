package com.aurum.wealth.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlannerTest {
    private val fund = Defaults.instruments.first { it.id == "mmf" }

    @Test fun ninetyOneDayBillLosesToInflationAfterTax() {
        val bill = Defaults.instruments.first { it.id == "tbill91" }
        assertTrue(Planner.realReturn(bill.netNominal, 0.076) < 0)
    }

    @Test fun requiredContributionReachesTheTarget() {
        val required = Planner.requiredMonthly(1_000_000_000L, 20_000_000L, 0.11, 60)
        assertEquals(1_000_000_000.0, Planner.projected(20_000_000L, required, 0.11, 60).toDouble(), 100.0)
    }

    @Test fun savingMoreNeverLowersTheChance() {
        val goal = GoalInput(36, 100_000_000L, null, 0, 1_500_000L)
        val low = MonteCarlo.run(goal, fund, 0.076).chance
        val high = MonteCarlo.run(goal.copy(monthlyMinor = 4_000_000L), fund, 0.076).chance
        assertTrue(high >= low)
    }

    @Test fun confidenceAmountDeliversThatConfidence() {
        val goal = GoalInput(36, 100_000_000L, null, 0, 0)
        val need = MonteCarlo.monthlyForConfidence(goal, fund, 0.076)
        assertTrue(MonteCarlo.run(goal.copy(monthlyMinor = need), fund, 0.076, paths = 800).chance >= 0.8)
    }

    @Test fun personalInflationIsWeightedBySpending() {
        val rates = mapOf("Food" to 0.10, "Transport" to 0.20)
        val result = PersonalInflationCalc.compute(mapOf("Food" to 300L, "Transport" to 100L, "Cash" to 400L), rates)!!
        assertEquals(0.125, result.rate, 1e-9)
        assertEquals(0.5, result.coverage, 1e-9)
        assertNull(PersonalInflationCalc.compute(mapOf("Cash" to 5L), rates))
    }

    @Test fun taxBandsAndRental() {
        // 1,000,000: 28,800 + 25,000 + 183,600 - 28,800 relief = 208,600
        assertEquals(20_860_000L, Tax.onIncome(100_000_000L))
        val estimate = Tax.estimate(
            listOf(
                TaxItem(TaxHead.Rental, 60_000_000L, false),
                TaxItem(TaxHead.BusinessExpense, 5_000_000L, false)
            ), 0
        )
        assertEquals(4_500_000L, estimate.rentalTaxMinor)
        assertEquals(5_000_000L, estimate.unsupportedExpensesMinor)
    }
}

class SetAsideTest {
    private val a = Assumptions(Defaults.INFLATION, Defaults.MARGIN, Defaults.instruments)

    @Test fun slicesAddUpToTheAmount() {
        for (style in Style.entries) {
            val slices = SetAside.allocate(1_234_567L, 0, 500_000L, style, a, 0.076)
            assertEquals(1_234_567L, slices.sumOf { it.amountMinor })
        }
    }

    @Test fun smallBondSharesWaitInTheFund() {
        val slices = SetAside.allocate(2_000_000L, 0, 0, Style.Balanced, a, 0.076)
        assertTrue(slices.any { it.waitingFor == "tbond" && it.instrumentId == "mmf" })
    }

    @Test fun nothingOwedOnceMoved() {
        assertEquals(0L, SetAside.owed(1_000_000L, 0.2, 200_000L))
        assertEquals(200_000L, SetAside.owed(1_000_000L, 0.2, 0L))
    }

    @Test fun readsTheKeyRatesBoxAndRejectsOtherPages() {
        val page = "<table><tr><td>91-Day T-Bill</td><td>8.7493 %</td><td>21 Dec 2026</td></tr>" +
            "<tr><td>Inflation Rate</td><td>7.63&nbsp;%</td><td>Nov 2026</td></tr></table>"
        assertTrue(CbkPage.parse(page)!!.tbill91 > 0.087)
        assertNull(CbkPage.parse("<p>Just a moment</p>"))
    }

    @Test fun backupOpensOnlyWithItsPassphrase() {
        val sealed = BackupCrypto.encrypt("ledger".toByteArray(), "correct horse".toCharArray())
        assertTrue(String(BackupCrypto.decrypt(sealed, "correct horse".toCharArray())) == "ledger")
        assertTrue(runCatching { BackupCrypto.decrypt(sealed, "wrong horse!".toCharArray()) }.isFailure)
    }
}
