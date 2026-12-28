package com.aurum.wealth.engine

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AdvisorTest {
    private val a = Assumptions(0.076, 0.02, Defaults.instruments)

    private val funds = """<table><tr><th>#</th><th>Fund</th><th>Manager</th><th>Gross yield</th><th>Net (after 15% WHT)</th><th>KES 100k earns</th><th>Fee</th><th>Minimum</th><th>Withdrawal</th></tr>
        <tr><td>1</td><td><a>Cytonn MMF</a></td><td>Cytonn</td><td>11.1%</td><td>9.37%</td><td>KES 9,366</td><td>2%</td><td>KES 1,000</td><td>–</td></tr>
        <tr><td>2</td><td>Big MMF</td><td>X</td><td>10.8%</td><td>9.1%</td><td>KES 9,000</td><td>2%</td><td>KES 500,000</td><td>3 days</td></tr></table>"""

    private val company = """<p>Equity Group Holdings Ltd (NSE:EQTY)</p><table><tr><td>Earnings Per Share</td><td>20.0053</td></tr>
        <tr><td>Price/Earning Ratio</td><td>4.87</td></tr><tr><td>Dividend Per Share</td><td>5.75</td></tr>
        <tr><td>Market Capitalization</td><td>368B</td></tr></table>
        <p><b>The current share price of Equity Group Holdings Ltd (EQTY) is KES 97.50.</b></p>
        <p>averaging a volume of 1.37 million shares (valued at KES 133 million) per session.</p>
        <p>Sector Financials Industry Banking</p>"""

    private val market by lazy {
        Market(mmf = Research.moneyMarket(funds).first, shares = listOfNotNull(Research.share("EQTY", company)))
    }

    @Test fun readsTheFundTable() {
        val list = Research.moneyMarket(funds).first
        assertEquals(2L, list.size.toLong())
        assertEquals(1000L, list[0].minimumKes!!)
    }

    @Test fun readsACompanyPageAndScreensIt() {
        val share = market.shares.single()
        assertEquals(97.5, share.price, 0.001)
        assertEquals(133.0, share.dailyValueMillion, 0.001)
        assertTrue(Research.screen(share).passes)
        assertNull(Research.share("EQTY", "<p>Just a moment</p>"))
    }

    @Test fun skipsAFundYouCannotJoin() {
        assertTrue(Advisor.best(market.mmf, 1_000_000L)!!.name == "Cytonn MMF")
    }

    @Test fun ordersNeverExceedTheAmount() {
        for (profile in Profile.entries) for (amount in listOf(300_000L, 2_000_000L, 40_000_000L)) {
            val orders = Advisor.orders(amount, 0, 100_000L, profile, market, a, 0.076)
            assertEquals(amount, orders.sumOf { it.amountMinor })
        }
    }

    @Test fun targetIsWhatTheNextPurchaseNeeds() {
        val net = Advisor.nextTarget(100_000L, 900_000L, emptyMap(), emptyList(), market)!!
        assertEquals(800_000L, net.amountMinor)
        val mix = listOf(Allocation("shares", "NSE shares", 0.5, 0.13, 0.18), Allocation("tbond", "Treasury bond", 0.25, 0.11, 0.03))
        assertEquals(1_000_000L, Advisor.nextTarget(0, 0, emptyMap(), mix, market)!!.amountMinor)
        assertEquals(400_000L, Advisor.nextTarget(0, 0, mapOf("tbond" to 4_900_000L), mix, market)!!.amountMinor)
        assertNull(Advisor.nextTarget(0, 0, emptyMap(), emptyList(), market))
    }

    @Test fun readsDollarFundsWithOrWithoutHeadings() {
        val head = "<table><thead><tr><th>#</th><th>Fund</th><th>Manager</th><th><button>Gross yield</button></th><th>Net</th><th>USD 10,000 earns</th><th>Minimum</th></tr></thead>" +
            "<tbody><tr><td>1</td><td>Etica USD MMF</td><td>Etica Capital</td><td>6.45%</td><td>5.46%</td><td>546</td><td>100</td></tr></tbody></table>"
        assertEquals(1L, Research.moneyMarket(funds + head).second.size.toLong())
        val bare = "<table><tr><td>x</td><td>y</td></tr><tr><td>Cytonn USD MMF</td><td>6.30%</td></tr></table>"
        assertEquals(1L, Research.moneyMarket(bare).second.size.toLong())
        val noTable = "<ul><li><b>Nabo USD MMF</b> Nabo Capital <span>6.04%</span></li></ul>"
        assertEquals(1L, Research.moneyMarket(noTable).second.size.toLong())
        assertEquals(2L, Research.moneyMarket(funds + head).first.size.toLong())
    }

    @Test fun suggestionsStayWithinYourProviders() {
        val wide = market.copy(saccos = listOf(Fund("Tower SACCO", 0.13, null), Fund("Stima DT", 0.11, null)))
        val mine = Choices(mmf = setOf("big mmf"), saccos = setOf("Stima DT SACCO"))
        val allowed = mine.apply(wide)
        assertTrue(allowed.mmf.single().name == "Big MMF")
        assertTrue(allowed.saccos.single().name == "Stima DT")
        assertTrue(Choices(noSacco = true).apply(wide).saccos.isEmpty())
        // Its minimum is above the amount, yet your choice is kept and the minimum is stated.
        val orders = Advisor.orders(300_000L, 0, 100_000L, Profile.Balanced, allowed, a, 0.076)
        assertEquals(300_000L, orders.sumOf { it.amountMinor })
        assertTrue(orders.filter { it.instrumentId == "mmf" }.all { it.product == "Big MMF" })
        assertTrue(orders.first().why.contains("minimum to open"))
        assertTrue(Choices(mmf = setOf("No Such Fund")).warnings(wide).isNotEmpty())
    }

    @Test fun brokerAndFeeAppearOnShareOrders() {
        val orders = Advisor.orders(40_000_000L, 0, 0, Profile.Growth, market, a, 0.076, "My Broker", 0.015)
        val share = orders.first { it.instrumentId == "shares" }
        assertTrue(share.why.contains("1.5% fees") && share.why.contains("My Broker"))
    }

    @Test fun profileAndRate() {
        assertTrue(Advisor.profile(0, 2) == Profile.Conservative)
        assertTrue(Advisor.profile(2, 1) == Profile.Growth)
        assertEquals(20L, Advisor.suggestedRate(1000, 730).toLong())
    }
}
