package com.aurum.wealth.data

import com.aurum.wealth.capture.matchKey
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
