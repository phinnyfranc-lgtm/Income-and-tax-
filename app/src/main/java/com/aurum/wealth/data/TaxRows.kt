package com.aurum.wealth.data

import com.aurum.wealth.capture.matchKey
import com.aurum.wealth.engine.Tax
import com.aurum.wealth.engine.TaxHead
import com.aurum.wealth.engine.TaxItem
import java.time.Instant
import java.time.ZoneId

fun taxItems(entries: List<LedgerEntry>, tags: List<TaxTag>, rules: List<TaxRule>, year: Int): List<TaxItem> {
    val byId = tags.associateBy { it.entryId }
    val byKey = rules.associateBy { it.matchKey }
    return entries.filter {
        it.source != "sample" && Instant.ofEpochMilli(it.timestamp).atZone(ZoneId.systemDefault()).year == year
    }.mapNotNull { e ->
        val tag = byId[e.id]
        val name = tag?.head ?: byKey[matchKey(e.counterparty, e.amountMinor)]?.head
        TaxHead.entries.firstOrNull { it.name == name }?.let {
            TaxItem(it, kotlin.math.abs(e.amountMinor), !tag?.invoiceNo.isNullOrBlank())
        }
    }
}

/** Tax arising from money received since [activeFrom] this year, less what you have already reserved. */
fun taxReserveDue(
    entries: List<LedgerEntry>, tags: List<TaxTag>, rules: List<TaxRule>, moves: List<Move>,
    payMinor: Long, activeFrom: Long, year: Int
): Long {
    val all = Tax.estimate(taxItems(entries, tags, rules, year), payMinor).totalMinor
    val earlier = Tax.estimate(taxItems(entries.filter { it.timestamp < activeFrom }, tags, rules, year), payMinor).totalMinor
    val saved = moves.filter {
        it.kind == "tax" && it.date >= activeFrom &&
            Instant.ofEpochMilli(it.date).atZone(ZoneId.systemDefault()).year == year
    }.sumOf { it.amountMinor }
    return (all - earlier - saved).coerceAtLeast(0)
}
