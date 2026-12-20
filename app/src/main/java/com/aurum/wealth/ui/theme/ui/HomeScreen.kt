package com.aurum.wealth.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import com.aurum.wealth.Money
import com.aurum.wealth.SampleData
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal

@Composable
fun HomeScreen() {
    val trend = SampleData.netWorthTrend
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
    ) {
        Spacer(Modifier.height(40.dp))
        Text("NET WORTH", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
        Spacer(Modifier.height(8.dp))
        Text(Money(trend.last()).format(), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
        Spacer(Modifier.height(24.dp))
        Sparkline(trend, Modifier.fillMaxWidth().height(72.dp))
        Spacer(Modifier.height(32.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Stat("THIS MONTH'S SURPLUS", SampleData.monthlySurplus.format(), Ivory.Primary)
            Stat("REAL CHANGE SINCE JAN", SampleData.realChangeSinceJanuary, Signal.Positive)
        }
        Spacer(Modifier.height(32.dp))
        LedgerRow("Next due", "${SampleData.nextDue}  ${SampleData.nextDueAmount.format()}", Ivory.Primary)
        LedgerRow("Awaiting review", SampleData.awaitingReview, Ivory.Primary)
        LedgerRow("Goal at risk", "${SampleData.goalAtRisk}  ${SampleData.goalStatus}", Signal.Watch)
        HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
        Spacer(Modifier.height(24.dp))
        Text("Sample data. Nothing shown here is real yet.", style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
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
    Row(
        Modifier.fillMaxWidth().padding(vertical = 16.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
        Text(value, style = MaterialTheme.typography.bodyMedium, color = valueColor)
    }
}

@Composable
private fun Sparkline(values: List<Long>, modifier: Modifier = Modifier) {
    Canvas(modifier) {
        if (values.size < 2) return@Canvas
        val min = values.min()
        val range = (values.max() - min).coerceAtLeast(1L).toFloat()
        val path = Path()
        values.forEachIndexed { i, v ->
            val x = size.width * i / (values.size - 1)
            val y = size.height * (1f - (v - min).toFloat() / range)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawLine(Ink.Hairline, Offset(0f, size.height), Offset(size.width, size.height), strokeWidth = 0.5.dp.toPx())
        drawPath(path, Gold.Main, style = Stroke(width = 1.25.dp.toPx(), cap = StrokeCap.Round))
    }
}