package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aurum.wealth.Money
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.LedgerEntry
import com.aurum.wealth.data.Seed
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun FlowScreen() {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    LaunchedEffect(Unit) { Seed.ifEmpty(db, context) }
    val entries by remember { db.ledger().observeAll() }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<LedgerEntry?>(null) }
    var onlyReview by remember { mutableStateOf(false) }
    var showTax by remember { mutableStateOf(false) }

    val monthStart = remember {
        LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val month = entries.filter { it.timestamp >= monthStart && it.category !in com.aurum.wealth.engine.Pot.notIncome }
    val income = month.filter { it.amountMinor > 0 }.sumOf { it.amountMinor }
    val spending = -month.filter { it.amountMinor < 0 }.sumOf { it.amountMinor }
    val categories = month.filter { it.amountMinor < 0 }
        .groupBy { it.category }
        .map { (name, list) -> name to -list.sumOf { it.amountMinor } }
        .sortedByDescending { it.second }
    val top = categories.firstOrNull()?.second ?: 1L
    val shown = if (onlyReview) entries.filter { it.category == "Uncategorised" } else entries

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            Spacer(Modifier.height(40.dp))
            Text("THIS MONTH", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(16.dp))
            FlowBar("In", income, maxOf(income, spending), Ivory.Primary)
            Spacer(Modifier.height(16.dp))
            FlowBar("Out", spending, maxOf(income, spending), Signal.Negative)
            Spacer(Modifier.height(12.dp))
            Text("Net ${Money(income - spending).format()}", style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
            Text(
                "TAX YEAR  ›", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                modifier = Modifier.clickable { showTax = true }.padding(vertical = 16.dp)
            )
            Spacer(Modifier.height(36.dp))
            Text("WHERE IT WENT", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(8.dp))
        }
        items(categories) { (name, amount) ->
            CategoryRow(name, amount, top, highlight = amount == top)
        }
        item {
            Spacer(Modifier.height(36.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("LEDGER", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
                Text(
                    if (onlyReview) "SHOWING: TO REVIEW" else "SHOWING: ALL",
                    style = MaterialTheme.typography.labelSmall,
                    color = Gold.Main,
                    modifier = Modifier.clickable { onlyReview = !onlyReview }
                )
            }
            Spacer(Modifier.height(8.dp))
        }
        items(shown, key = { it.id }) { LedgerLine(it) { editing = it } }
        item {
            Spacer(Modifier.height(24.dp))
            Text("Tap any line to set its category.", style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
            Spacer(Modifier.height(24.dp))
        }
    }
    editing?.let { EditCategoryDialog(it) { editing = null } }
    if (showTax) TaxScreen { showTax = false }
}

@Composable
private fun FlowBar(label: String, value: Long, max: Long, color: Color) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
            Text(Money(value).format(), style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline)) {
            Box(Modifier.fillMaxWidth((value.toFloat() / max.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)).height(1.dp).background(color))
        }
    }
}

@Composable
private fun CategoryRow(name: String, amount: Long, top: Long, highlight: Boolean) {
    Column(Modifier.padding(vertical = 12.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(name, style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
            Text(Money(amount).format(), style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
        }
        Spacer(Modifier.height(8.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline)) {
            Box(
                Modifier.fillMaxWidth((amount.toFloat() / top.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f))
                    .height(1.dp).background(if (highlight) Gold.Main else Ivory.Tertiary)
            )
        }
    }
}

private val dateFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("d MMM", Locale.getDefault())

@Composable
private fun LedgerLine(entry: LedgerEntry, onClick: () -> Unit) {
    HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 14.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(entry.counterparty, style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
            Text(
                Money(entry.amountMinor).format(),
                style = MaterialTheme.typography.bodyLarge,
                color = if (entry.amountMinor < 0) Signal.Negative else Ivory.Primary
            )
        }
        Spacer(Modifier.height(4.dp))
        val date = Instant.ofEpochMilli(entry.timestamp).atZone(ZoneId.systemDefault()).format(dateFormat)
        Text(
            "$date  ·  ${entry.category}",
            style = MaterialTheme.typography.bodyMedium,
            color = if (entry.category == "Uncategorised") Signal.Watch else Ivory.Tertiary
        )
    }
}