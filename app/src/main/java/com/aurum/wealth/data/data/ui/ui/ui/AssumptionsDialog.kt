package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.ui.window.DialogProperties
import com.aurum.wealth.data.PlanSettings
import com.aurum.wealth.engine.Assumptions
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import java.util.Locale

private fun fmt(d: Double) = String.format(Locale.US, "%.3f", d * 100)

@Composable
fun AssumptionsDialog(current: Assumptions, onDone: (saved: Boolean) -> Unit) {
    val context = LocalContext.current
    var inflation by remember { mutableStateOf(fmt(current.inflation)) }
    var margin by remember { mutableStateOf(fmt(current.margin)) }
    val yields = remember { mutableStateMapOf<String, String>().apply { current.instruments.forEach { put(it.id, fmt(it.grossYield)) } } }

    val inflationV = inflation.toDoubleOrNull()?.div(100)
    val marginV = margin.toDoubleOrNull()?.div(100)
    val yieldVs = current.instruments.associate { it.id to yields[it.id]?.toDoubleOrNull()?.div(100) }
    val ok = inflationV != null && marginV != null && yieldVs.values.all { it != null }

    Dialog(onDismissRequest = { onDone(false) }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).background(Ink.Raised).padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("ASSUMPTIONS", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(8.dp))
            Text(
                "Percentages. Defaults come from KNBS inflation for November 2026, CBK auction results for 17 December 2026, and published fund yields. Change any of them as conditions move.",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
            )
            Spacer(Modifier.height(20.dp))
            AurumField("Inflation, yearly %", inflation, KeyboardType.Decimal) { inflation = it }
            Spacer(Modifier.height(16.dp))
            AurumField("Margin above inflation, points", margin, KeyboardType.Decimal) { margin = it }
            Spacer(Modifier.height(24.dp))
            Text("YIELDS", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            current.instruments.forEach { inst ->
                Spacer(Modifier.height(16.dp))
                AurumField(
                    inst.name + if (inst.netQuoted) " (after tax)" else " (before tax)",
                    yields[inst.id] ?: "", KeyboardType.Decimal
                ) { yields[inst.id] = it }
            }
            Spacer(Modifier.height(24.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "RESET", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                    modifier = Modifier.clickable { PlanSettings.reset(context); onDone(true) }.padding(16.dp)
                )
                Row {
                    Text(
                        "CANCEL", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                        modifier = Modifier.clickable { onDone(false) }.padding(16.dp)
                    )
                    Text(
                        "SAVE", style = MaterialTheme.typography.labelSmall,
                        color = if (ok) Gold.Main else Ivory.Tertiary,
                        modifier = Modifier.clickable(enabled = ok) {
                            PlanSettings.save(context, inflationV!!, marginV!!, yieldVs.mapValues { it.value!! })
                            onDone(true)
                        }.padding(16.dp)
                    )
                }
            }
        }
    }
}