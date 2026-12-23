package com.aurum.wealth.capture

import java.math.BigDecimal
import java.time.LocalDateTime
import java.time.ZoneId

/** One M-Pesa confirmation message turned into ledger-ready numbers. Amounts are signed minor units. */
data class ParsedMpesa(
    val reference: String,
    val amountMinor: Long,
    val counterparty: String,
    val timestamp: Long,
    val balanceMinor: Long?,
    val feeMinor: Long,
    val category: String
)

data class Hints(
    val reference: String?, val amountMinor: Long?, val timestamp: Long?,
    val balanceMinor: Long?, val feeMinor: Long
)

/** Groups similar transactions: same direction and same name once digits and masks are removed. */
fun matchKey(counterparty: String, amountMinor: Long): String {
    val name = counterparty.uppercase().replace(Regex("[0-9*]+"), " ").replace(Regex("\\s+"), " ").trim()
        .ifEmpty { counterparty.uppercase().trim() }
    return (if (amountMinor < 0) "OUT:" else "IN:") + name

}

object MpesaParser {
    private const val MONEY = """([\d,]+(?:\.\d{1,2})?)"""
    private val IC = RegexOption.IGNORE_CASE

    private val head = Regex("""^\s*([A-Z0-9*]{6,14})\s+Confirmed\.?\s*""")
    private val moment = Regex("""\bon (\d{1,2})/(\d{1,2})/(\d{2,4}) at (\d{1,2}):(\d{2})\s*([AP]M)""", IC)
    private val balance = Regex("""balance is Ksh$MONEY""", IC)
    private val fee = Regex("""Transaction cost,?\s*Ksh$MONEY""", IC)
    private val received = Regex("""You have received Ksh$MONEY from (.+?) on \d{1,2}/\d{1,2}/""", IC)
    private val outgoing = Regex("""Ksh$MONEY\s+(?:sent|paid) to (.+?)(?: for account (.+?))? on \d{1,2}/\d{1,2}/""", IC)
    private val withdrawal = Regex("""Withdraw(?:al)?\s+Ksh$MONEY\s+from\s+(.+?)(?=\s*New M-PESA balance)""", IC)
    private val agentNumber = Regex("""^[0-9*]+\s*-\s*""")
    private val anyAmount = Regex("""Ksh$MONEY""", IC)
    private val trailingPhone = Regex("""\s+\+?[0-9][0-9*]{5,}$""")

    private val rules = listOf(
        "KPLC" to "Utilities", "KENYA POWER" to "Utilities", "SAFARICOM" to "Utilities", "AIRTIME" to "Utilities",
        "NAIVAS" to "Food", "QUICKMART" to "Food", "CARREFOUR" to "Food",
        "UBER" to "Transport", "BOLT" to "Transport"
    )

    /** Returns null for anything that is not a recognised confirmation, so it is counted, never guessed. */
    fun parse(body: String, zone: ZoneId = ZoneId.systemDefault()): ParsedMpesa? {
        val text = body.replace('\n', ' ').trim()
        val ref = head.find(text)?.groupValues?.get(1) ?: return null
        val rest = text.substring(head.find(text)!!.range.last + 1)
        val whenAt = moment.find(rest) ?: return null

        val (signedAmount, who) = received.find(rest)?.let {
            minor(it.groupValues[1]) to clean(it.groupValues[2])
        } ?: outgoing.find(rest)?.let {
            -minor(it.groupValues[1]) to clean(it.groupValues[2])
        } ?: withdrawal.find(rest)?.let {
            -minor(it.groupValues[1]) to clean(it.groupValues[2]).replace(agentNumber, "")
        } ?: return null

        val stamp = stamp(whenAt, zone)
        val isWithdrawal = withdrawal.containsMatchIn(rest) && signedAmount < 0 && !outgoing.containsMatchIn(rest)

        return ParsedMpesa(
            reference = ref,
            amountMinor = signedAmount,
            counterparty = who,
            timestamp = stamp,
            balanceMinor = balance.find(rest)?.let { minor(it.groupValues[1]) },
            feeMinor = fee.find(rest)?.let { minor(it.groupValues[1]) } ?: 0L,
            category = if (isWithdrawal) "Cash" else if (signedAmount < 0) categorise(who) else "Uncategorised"
        )
    }

    private fun stamp(m: MatchResult, zone: ZoneId): Long {
        val (day, month, yearRaw, hour12, minute, ampm) = m.destructured
        val year = yearRaw.toInt().let { if (it < 100) 2000 + it else it }
        val hour = hour12.toInt() % 12 + if (ampm.equals("PM", true)) 12 else 0
        return LocalDateTime.of(year, month.toInt(), day.toInt(), hour, minute.toInt())
            .atZone(zone).toInstant().toEpochMilli()
    }

    /** Whatever can be safely lifted from a message the full parser does not understand. */
    fun hints(body: String, zone: ZoneId = ZoneId.systemDefault()): Hints {
        val text = body.replace('\n', ' ').trim()
        val headMatch = head.find(text)
        val rest = if (headMatch != null) text.substring(headMatch.range.last + 1) else text
        return Hints(
            reference = headMatch?.groupValues?.get(1),
            amountMinor = anyAmount.find(rest)?.let { minor(it.groupValues[1]) },
            timestamp = moment.find(rest)?.let { stamp(it, zone) },
            balanceMinor = balance.find(rest)?.let { minor(it.groupValues[1]) },
            feeMinor = fee.find(rest)?.let { minor(it.groupValues[1]) } ?: 0L
        )
    }

    private fun minor(text: String): Long =
        BigDecimal(text.replace(",", "")).movePointRight(2).longValueExact()

    private fun clean(name: String): String =
        name.trim().trimEnd('.').replace(trailingPhone, "").trim()

    private fun categorise(who: String): String {
        val upper = who.uppercase()
        return rules.firstOrNull { upper.contains(it.first) }?.second ?: "Uncategorised"
    }
}