package com.aurum.wealth.capture

import java.time.ZoneId
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MpesaParserTest {
    private val zone = ZoneId.of("Africa/Nairobi")
    private fun parse(s: String) = MpesaParser.parse(s, zone)!!

    @Test fun received() {
        val p = parse("ULIGR63*** Confirmed.You have received Ksh500.00 from Jane Doe 0701***824 on 18/12/26 at 7:59 PM New M-PESA balance is Ksh4,564.21.")
        assertEquals(50_000L, p.amountMinor)
        assertEquals("Jane Doe", p.counterparty)
        assertEquals(456_421L, p.balanceMinor)
    }

    @Test fun paybillWithoutSpaceBeforeAmPm() {
        val p = parse("UL2O24**** Confirmed. Ksh100.00 sent to KPLC PREPAID for account 575657***** on 2/12/26 at 11:47AM New M-PESA balance is Ksh364.87.Transaction cost,Ksh0.00.")
        assertEquals(-10_000L, p.amountMinor)
        assertEquals("KPLC PREPAID", p.counterparty)
        assertEquals("Utilities", p.category)
    }

    @Test fun amountWithoutDecimalsAndFee() {
        val p = parse("UL5O24L*** Confirmed.Ksh3,500 sent to Equity Paybill Account for account 07******** on 5/11/26 at 9:30 PM New M-PESA balance is Ksh548.00. Transaction cost, Ksh25.00.")
        assertEquals(-350_000L, p.amountMinor)
        assertEquals(2_500L, p.feeMinor)
    }

    @Test fun withdrawalWithFee() {
        val p = parse("UI1O24**** Confirmed.on 1/9/26 at 10:58 AMWithdrawal Ksh1750.00 from 10283** - Man*** Shop VIPI*** New M-PESA balance is Ksh2,657.65.Transaction cost,Ksh29.00.")
        assertEquals(-175_000L, p.amountMinor)
        assertEquals(2_900L, p.feeMinor)
        assertEquals("Cash", p.category)
    }

    @Test fun similarPayeesShareAKey() {
        assertEquals(matchKey("Equity Bulk Account 399800", 1), matchKey("Equity Bulk Account 411222", 1))
        assertTrue(matchKey("Jane Doe", 100) != matchKey("Jane Doe", -100))
    }

    @Test fun nonConfirmationIsNull() {
        assertNull(MpesaParser.parse("Your M-PESA PIN was changed successfully.", zone))
    }
}