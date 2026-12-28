package com.aurum.wealth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aurum.wealth.Money
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Seed
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(onOpenPlan: () -> Unit = {}) {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { Seed.ifEmpty(db, context) }
    val entries by remember { db.ledger().observeAll() }.collectAsState(initial = emptyList())

    val monthStart = remember {
        LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }
    val month = entries.filter { it.timestamp >= monthStart && it.category !in com.aurum.wealth.engine.Pot.notIncome }
    val income = month.filter { it.amountMinor > 0 }.sumOf { it.amountMinor }
    val spending = -month.filter { it.amountMinor < 0 }.sumOf { it.amountMinor }
    val surplus = income - spending
    val savingsRate = if (income > 0) "${surplus * 100 / income}%" else "\u2014"
    val balance = entries.sumOf { it.amountMinor }
    val trend = remember(entries) {
        entries.sortedBy { it.timestamp }.runningFold(0L) { acc, e -> acc + e.amountMinor }
    }
    val review = entries.count { it.category == "Uncategorised" }
    val latest = entries.firstOrNull()
    val hasSamples = entries.any { it.source == "sample" }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(24.dp))
        BrandHeader()
        Spacer(Modifier.height(28.dp))
        Text("TRACKED BALANCE", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
        Spacer(Modifier.height(8.dp))
        Text(Money(balance).format(), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
        Spacer(Modifier.height(24.dp))
        Sparkline(trend, Modifier.fillMaxWidth().height(72.dp))
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("THIS MONTH'S SURPLUS", Money(surplus).format(), if (surplus < 0) Signal.Negative else Ivory.Primary)
            Stat("SAVINGS RATE", savingsRate, if (surplus > 0) Signal.Positive else Ivory.Secondary)
        }
        Spacer(Modifier.height(32.dp))
        SetAsideSummary(onOpenPlan)
        LedgerRow("Awaiting review", if (review == 0) "None" else "$review entries", Ivory.Primary)
        LedgerRow(
            "Latest entry",
            latest?.let { "${it.counterparty}  ${Money(it.amountMinor).format()}" } ?: "None yet",
            Ivory.Primary
        )
        CaptureSection()
        HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
        Spacer(Modifier.height(24.dp))
        if (hasSamples) {
            Text("Includes sample entries.", style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
            Text(
                "REMOVE SAMPLE ENTRIES",
                style = MaterialTheme.typography.labelSmall,
                color = Ivory.Secondary,
                modifier = Modifier.clickable { scope.launch { db.ledger().deleteSamples() } }.padding(vertical = 16.dp)

            )
        }
        Spacer(Modifier.height(24.dp))
    }
}

@Composable
private fun Stat(label: String, value: String, valueColor: Color) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = Ivory.Tertiary)
        Spacer(Modifier.height(6.dp))
        Text(value, style = MaterialTheme.typography.headlineSmall, color = valueColor)
    }
}

@Composable
private fun LedgerRow(label: String, value: String, valueColor: Color) {
    HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}

@Composable
private fun Sparkline(values: List<Long>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        drawLine(Ink.Hairline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 0.5.dp.toPx())
        if (values.size < 2) return@Canvas
        val min = values.min()
        val range = (values.max() - min).coerceAtLeast(1L).toFloat()
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height * (1f - (v - min).toFloat() / range)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, Gold.Main, style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round))
    }
}