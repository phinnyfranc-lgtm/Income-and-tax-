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
import com.aurum.wealth.data.PlanInputs
import com.aurum.wealth.data.PlanSettings
import com.aurum.wealth.data.RatesFeed
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import java.util.Locale
import kotlinx.coroutines.launch

private fun fmt(d: Double) = String.format(Locale.US, "%.3f", d * 100)

@Composable
fun AssumptionsDialog(inputs: PlanInputs, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val a = inputs.assumptions
    val current = remember {
        linkedMapOf("inflation" to a.inflation, "margin" to a.margin).apply {
            a.instruments.forEach { put("yield_${it.id}", it.grossYield) }
        }
    }
    // Only figures you have overridden are filled in. Blank means automatic.
    val fields = remember {
        mutableStateMapOf<String, String>().apply {
            current.forEach { (key, v) -> put(key, if (key in inputs.overridden) fmt(v) else "") }
        }
    }
    val labels = mapOf("inflation" to "Inflation %", "margin" to "Margin above inflation, points") +
        a.instruments.associate { "yield_${it.id}" to it.name + if (it.netQuoted) " % (after tax)" else " % (before tax)" }
    val parsed = current.keys.associateWith { fields[it]?.trim()?.toDoubleOrNull()?.div(100) }
    val ok = current.keys.all { fields[it].isNullOrBlank() || parsed[it] != null }
    var status by remember { mutableStateOf<String?>(null) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxWidth().padding(16.dp).background(Ink.Raised).padding(24.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("ASSUMPTIONS", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Text(
                "Inflation and Treasury bill rates update by themselves. Leave a box empty to stay automatic. The fund, bond and share figures have no official feed, so they are planning defaults you may replace.",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
            )
            Text(
                "REFRESH RATES NOW", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                modifier = Modifier.clickable {
                    scope.launch {
                        status = "Checking"
                        if (RatesFeed.refresh(context, force = true)) onClose() else status = "Could not fetch. The last saved rates are in use."
                    }
                }.padding(vertical = 16.dp)
            )
            status?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary) }
            current.forEach { (key, v) ->
                Spacer(Modifier.height(14.dp))
                AurumField("${labels[key]} · now ${fmt(v)}", fields[key] ?: "", KeyboardType.Decimal) { fields[key] = it }
            }
            Spacer(Modifier.height(20.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                Text(
                    "CANCEL", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary,
                    modifier = Modifier.clickable(onClick = onClose).padding(16.dp)
                )
                Text(
                    "SAVE", style = MaterialTheme.typography.labelSmall, color = if (ok) Gold.Main else Ivory.Tertiary,
                    modifier = Modifier.clickable(enabled = ok) {
                        PlanSettings.save(context, parsed)
                        onClose()
                    }.padding(16.dp)
                )
            }
        }
    }
}
