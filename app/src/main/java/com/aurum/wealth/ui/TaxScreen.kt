package com.aurum.wealth.ui

import android.content.Context
import android.content.Intent
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aurum.wealth.Money
import com.aurum.wealth.capture.matchKey
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.LedgerEntry
import com.aurum.wealth.data.TaxRule
import com.aurum.wealth.data.TaxTag
import com.aurum.wealth.engine.Tax
import com.aurum.wealth.engine.TaxEstimate
import com.aurum.wealth.engine.TaxHead
import com.aurum.wealth.engine.TaxItem
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.math.BigDecimal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

private data class Tagged(val entry: LedgerEntry, val head: TaxHead?, val invoice: String?)

private fun dateOf(millis: Long) = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

private fun deadline(year: Int) =
    "Employment pay only, or nil return: 30 April ${year + 1}. Other income is reported as 30 June ${year + 1}. Confirm your category with KRA."

private fun filingPack(year: Int, estimate: TaxEstimate, rows: List<Tagged>): String = buildString {
    appendLine("AURUM FILING PACK, year of income $year (estimate, check before filing)")
    appendLine()
    estimate.totals.forEach { (head, v) -> appendLine("${head.label}: ${Money(v).format()}") }
    appendLine("Business expenses with invoice: ${Money(estimate.deductibleExpensesMinor).format()}")
    appendLine("Business expenses WITHOUT invoice (not deducted): ${Money(estimate.unsupportedExpensesMinor).format()}")
    appendLine("Business profit: ${Money(estimate.businessProfitMinor).format()}")
    appendLine("Estimated business tax: ${Money(estimate.businessTaxMinor).format()}")
    appendLine("Estimated rental income tax: ${Money(estimate.rentalTaxMinor).format()}")
    estimate.rentalNote?.let { appendLine(it) }
    appendLine()
    appendLine("date,head,counterparty,amount,reference,invoice")
    rows.filter { it.head != null && it.head != TaxHead.NotTaxable }.sortedBy { it.entry.timestamp }.forEach {
        val e = it.entry
        appendLine("${dateOf(e.timestamp)},${it.head!!.label},${e.counterparty.replace(',', ' ')},${BigDecimal.valueOf(e.amountMinor, 2)},${e.reference.orEmpty()},${it.invoice.orEmpty()}")
    }
}

@Composable
fun TaxScreen(onClose: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val prefs = remember { context.getSharedPreferences("aurum_tax", Context.MODE_PRIVATE) }
    val entries by remember { db.ledger().observeAll() }.collectAsState(initial = emptyList())
    val tags by remember { db.tax().observeTags() }.collectAsState(initial = emptyList())
    val rules by remember { db.tax().observeRules() }.collectAsState(initial = emptyList())
    var year by remember { mutableIntStateOf(LocalDate.now().year) }
    var pay by remember(year) { mutableStateOf(prefs.getString("pay_$year", "") ?: "") }
    var editing by remember { mutableStateOf<Tagged?>(null) }
    var untaggedOnly by remember { mutableStateOf(false) }

    val tagById = tags.associateBy { it.entryId }
    val ruleByKey = rules.associateBy { it.matchKey }
    val rows = entries.filter { it.source != "sample" && dateOf(it.timestamp).year == year }.map { e ->
        val tag = tagById[e.id]
        val name = tag?.head ?: ruleByKey[matchKey(e.counterparty, e.amountMinor)]?.head
        Tagged(e, TaxHead.entries.firstOrNull { it.name == name }, tag?.invoiceNo)
    }
    val items = rows.mapNotNull { row ->
        row.head?.let { TaxItem(it, kotlin.math.abs(row.entry.amountMinor), !row.invoice.isNullOrBlank()) }
    }
    val payMinor = pay.replace(",", "").toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
    val estimate = Tax.estimate(items, payMinor)
    val shown = if (untaggedOnly) rows.filter { it.head == null } else rows

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LazyColumn(Modifier.fillMaxSize().background(Ink.Base).padding(horizontal = 24.dp)) {
            item {
                Spacer(Modifier.height(32.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("‹ ${year - 1}", style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary, modifier = Modifier.clickable { year-- })
                    Text("TAX YEAR $year", style = MaterialTheme.typography.labelSmall, color = Ivory.Primary)
                    Text("CLOSE", style = MaterialTheme.typography.labelSmall, color = Gold.Main, modifier = Modifier.clickable(onClick = onClose))
                }
                if (year < LocalDate.now().year) Text(
                    "NEXT YEAR ›", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                    modifier = Modifier.clickable { year++ }.padding(vertical = 8.dp)
                )
                Spacer(Modifier.height(20.dp))
                Text("ESTIMATED TAX STILL TO PAY", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
                Text(Money(estimate.totalMinor).format(), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
                Text(deadline(year), style = MaterialTheme.typography.bodyMedium, color = Signal.Watch)
                Spacer(Modifier.height(16.dp))
                TaxHead.entries.forEach { head ->
                    estimate.totals[head]?.let { Line(head.label, Money(it).format()) }
                }
                Line("Business profit", Money(estimate.businessProfitMinor).format())
                Line("Business tax", Money(estimate.businessTaxMinor).format())
                Line("Rental income tax", Money(estimate.rentalTaxMinor).format())
                if (estimate.unsupportedExpensesMinor > 0) Text(
                    "${Money(estimate.unsupportedExpensesMinor).format()} of expenses have no invoice number and are not deducted.",
                    style = MaterialTheme.typography.bodyMedium, color = Signal.Watch
                )
                estimate.rentalNote?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Signal.Watch) }
                Spacer(Modifier.height(16.dp))
                AurumField("Taxable employment pay for $year, from payslips (0 if none)", pay, KeyboardType.Decimal) {
                    pay = it
                    prefs.edit().putString("pay_$year", it).apply()
                }
                Text(
                    "Interest, dividends and trading are listed but not computed. Interest and dividends are usually taxed at source; agree trading treatment with an adviser. Rates are those in force for 2026; an amendment bill may change them.",
                    style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
                )
                Text(
                    "SHARE FILING PACK", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                    modifier = Modifier.clickable {
                        val send = Intent(Intent.ACTION_SEND).setType("text/plain")
                            .putExtra(Intent.EXTRA_TEXT, filingPack(year, estimate, rows))
                        context.startActivity(Intent.createChooser(send, "Filing pack"))
                    }.padding(vertical = 16.dp)
                )
                Text(
                    if (untaggedOnly) "SHOWING: UNTAGGED" else "SHOWING: ALL",
                    style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                    modifier = Modifier.clickable { untaggedOnly = !untaggedOnly }.padding(vertical = 8.dp)
                )
            }
            items(shown, key = { it.entry.id }) { row ->
                HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
                Column(Modifier.fillMaxWidth().clickable { editing = row }.padding(vertical = 12.dp)) {
                    Line(row.entry.counterparty, Money(row.entry.amountMinor).format())
                    Text(
                        "${dateOf(row.entry.timestamp)}  ·  ${row.head?.label ?: "Untagged"}",
                        style = MaterialTheme.typography.bodyMedium, color = if (row.head == null) Signal.Watch else Ivory.Tertiary
                    )
                }
            }
        }
        editing?.let { row -> TagDialog(row) { editing = null } }
    }
}

@Composable
private fun Line(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium, color = Ivory.Primary)
    }
}

@Composable
private fun TagDialog(row: Tagged, onDismiss: () -> Unit) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var head by remember { mutableStateOf(row.head) }
    var invoice by remember { mutableStateOf(row.invoice ?: "") }
    var similar by remember { mutableStateOf(true) }
    val incoming = row.entry.amountMinor > 0
    val choices = if (incoming) listOf(TaxHead.Employment, TaxHead.Business, TaxHead.Rental, TaxHead.Interest, TaxHead.Dividend, TaxHead.Trading, TaxHead.NotTaxable)
    else listOf(TaxHead.BusinessExpense, TaxHead.NotTaxable)

    Dialog(onDismissRequest = onDismiss) {
        Column(Modifier.fillMaxWidth().background(Ink.Raised).padding(24.dp).verticalScroll(rememberScrollState())) {
            Text(row.entry.counterparty, style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
            choices.forEach {
                Text(
                    it.label, style = MaterialTheme.typography.bodyLarge, color = if (head == it) Gold.Main else Ivory.Secondary,
                    modifier = Modifier.fillMaxWidth().clickable { head = it }.padding(vertical = 10.dp)
                )
            }
            if (head == TaxHead.BusinessExpense) AurumField("eTIMS invoice number", invoice, KeyboardType.Text) { invoice = it }
            Text(
                if (similar) "APPLY TO SIMILAR: YES" else "APPLY TO SIMILAR: NO",
                style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                modifier = Modifier.clickable { similar = !similar }.padding(vertical = 12.dp)
            )
            Text(
                "SAVE", style = MaterialTheme.typography.labelSmall, color = if (head != null) Gold.Main else Ivory.Tertiary,
                modifier = Modifier.clickable(enabled = head != null) {
                    scope.launch {
                        val chosen = head!!.name
                        db.tax().tag(TaxTag(row.entry.id, chosen, invoice.trim().ifBlank { null }))
                        if (similar) db.tax().rule(TaxRule(matchKey(row.entry.counterparty, row.entry.amountMinor), chosen))
                        onDismiss()
                    }
                }.padding(vertical = 12.dp)
            )
        }
    }
}
