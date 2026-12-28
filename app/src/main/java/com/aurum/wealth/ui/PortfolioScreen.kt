package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import com.aurum.wealth.Money
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Move
import com.aurum.wealth.data.PlanSettings
import com.aurum.wealth.engine.SetAside
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.pow
import kotlin.math.roundToLong
import kotlinx.coroutines.launch

private val extraHoldings = listOf(
    "fif" to "Fixed income funds", "shares" to "NSE shares", "sacco" to "SACCO savings", "property" to "Property stake", "trading" to "Trading or broker account", "other" to "Other"
)
private val billDays = mapOf("tbill91" to 91L, "tbill182" to 182L, "tbill364" to 364L)
private val day = DateTimeFormatter.ofPattern("d MMM yyyy")

private fun dateOf(millis: Long): LocalDate = Instant.ofEpochMilli(millis).atZone(ZoneId.systemDefault()).toLocalDate()

@Composable
fun PortfolioScreen() {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    val moves by remember { db.moves().observeAll() }.collectAsState(initial = emptyList())
    val a = remember { PlanSettings.load(context).assumptions }
    var adding by remember { mutableStateOf(false) }

    val instruments = a.instruments.associateBy { it.id }
    val names = a.instruments.associate { it.id to it.name } + extraHoldings.toMap() + ("tax" to "Tax reserve")
    val now = System.currentTimeMillis()

    // Interest-bearing holdings are accrued at today's net yield. Shares, property and the rest stay at what you put in.
    fun value(m: Move): Double {
        val i = instruments[m.instrumentId]
        val years = (now - m.date).coerceAtLeast(0) / (365.0 * 24 * 60 * 60 * 1000)
        return if (i == null || i.id == "equity") m.amountMinor.toDouble() else m.amountMinor * (1 + i.netNominal).pow(years)
    }
    val invested = moves.filter { it.instrumentId != "tax" }
    val total = invested.sumOf { value(it) }
    val realTotal = invested.sumOf { value(it) / (1 + a.inflation).pow((now - it.date).coerceAtLeast(0) / (365.0 * 24 * 60 * 60 * 1000)) }
    val holdings = invested.groupBy { it.instrumentId }.mapValues { (_, list) -> list.sumOf { value(it) } }
        .filterValues { it >= 1 }.toList().sortedByDescending { it.second }
    val waiting = invested.filter { it.waitingFor != null && it.waitingFor != "pot" }.groupBy { it.waitingFor!! }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(40.dp))
        Label("PORTFOLIO, ESTIMATED")
        Text(Money(total.roundToLong()).format(), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
        Body("Put in ${Money(invested.sumOf { it.amountMinor }).format()}. In the money of the day you put it in: ${Money(realTotal.roundToLong()).format()}.")
        val tax = moves.filter { it.instrumentId == "tax" }.sumOf { it.amountMinor }
        if (tax != 0L) Body("Tax reserve held apart: ${Money(tax).format()}.")
        Spacer(Modifier.height(20.dp))

        waiting.forEach { (target, list) ->
            val held = list.sumOf { it.amountMinor }
            // Shares can be bought from about KES 5,000. Bonds come in steps of KES 50,000.
            val ready = if (target == "shares") (if (held >= 500_000L) held else 0L) else held / SetAside.BOND_MINIMUM * SetAside.BOND_MINIMUM
            if (ready > 0) {
                Text("${Money(ready).format()} is ready for a ${names[target] ?: target}.", style = MaterialTheme.typography.bodyLarge, color = Signal.Positive)
                Link("I HAVE BOUGHT IT") {
                    val source = list.first().instrumentId
                    scope.launch {
                        val t = System.currentTimeMillis()
                        db.moves().insert(Move(instrumentId = source, amountMinor = -ready, date = t, kind = "convert", waitingFor = target))
                        db.moves().insert(Move(instrumentId = target, amountMinor = ready, date = t, kind = "convert"))
                    }
                }
            }
        }

        if (holdings.isEmpty()) Body("Nothing recorded yet. Amounts you confirm under Plan appear here, and you can add what you already hold.")
        AllocationBar(holdings.map { it.second.toFloat() })
        holdings.forEachIndexed { index, (id, v) ->
            Rule()
            Column(Modifier.padding(vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dot(index)
                    Text(names[id] ?: id, style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary, modifier = Modifier.weight(1f))
                    Text(Money(v.roundToLong()).format(), style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
                }
                Body("${(v / total.coerceAtLeast(1.0) * 100).toInt()}% of portfolio")
                val products = invested.filter { it.instrumentId == id }.mapNotNull { it.product }.distinct()
                if (products.isNotEmpty()) Body(products.joinToString(", "))
            }
        }

        val bills = invested.filter { it.instrumentId in billDays && it.amountMinor > 0 }
        if (bills.isNotEmpty()) {
            Spacer(Modifier.height(20.dp))
            Label("MATURITIES")
            bills.sortedBy { dateOf(it.date).plusDays(billDays.getValue(it.instrumentId)) }.forEach { m ->
                val due = dateOf(m.date).plusDays(billDays.getValue(m.instrumentId))
                Body("${due.format(day)}: ${Money(m.amountMinor).format()}" + if (due.isBefore(LocalDate.now())) " has matured. Reinvest or record a withdrawal." else "")
            }
        }

        Link("+ ADD OR WITHDRAW") { adding = true }
        if (moves.isNotEmpty()) Label("RECENT MOVES")
        moves.take(15).forEach { m ->
            Rule()
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
                    Text("${m.product ?: names[m.instrumentId] ?: m.instrumentId}  ${Money(m.amountMinor).format()}", style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
                    Body("${dateOf(m.date).format(day)}, ${m.kind}")
                }
                Link("REMOVE", active = false) { scope.launch { db.moves().delete(m) } }
            }
        }
        Spacer(Modifier.height(24.dp))
    }

    if (adding) {
        var choice by remember { mutableStateOf("mmf") }
        var amount by remember { mutableStateOf("") }
        var out by remember { mutableStateOf(false) }
        val minor = amount.replace(",", "").toBigDecimalOrNull()?.movePointRight(2)?.toLong()?.takeIf { it > 0 }
        Dialog(onDismissRequest = { adding = false }) {
            Column(Modifier.fillMaxWidth().background(Ink.Raised).padding(24.dp).verticalScroll(rememberScrollState())) {
                Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Link("ALREADY HOLD / ADD", !out) { out = false }
                    Link("WITHDRAW", out) { out = true }
                }
                (a.instruments.map { it.id to it.name } + extraHoldings).forEach { (id, name) ->
                    Link(name, choice == id) { choice = id }
                }
                AurumField("Amount (KES)", amount, KeyboardType.Decimal) { amount = it }
                Link("SAVE", minor != null) {
                    val value = minor ?: return@Link
                    scope.launch {
                        db.moves().insert(Move(instrumentId = choice, amountMinor = if (out) -value else value, date = System.currentTimeMillis(), kind = if (out) "withdrawal" else "opening"))
                        adding = false
                    }
                }
            }
        }
    }
}
