package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.aurum.wealth.data.ResearchFeed
import com.aurum.wealth.engine.Fund
import com.aurum.wealth.engine.Research
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.util.Locale
import kotlinx.coroutines.launch

private fun f(pattern: String, v: Double) = String.format(Locale.US, pattern, v)

private data class Row2(val title: String, val value: String, val detail: String, val good: Boolean)

@Composable
fun ResearchScreen(state: SetAsideState, onRefreshed: () -> Unit, onClose: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var tab by remember { mutableIntStateOf(0) }
    var busy by remember { mutableStateOf(false) }
    val market = state.research.market
    val inflation = state.planningRate
    val tabs = listOf("Money", "Dollar", "Bond funds", "SACCO", "Shares", "Govt")

    fun funds(list: List<Fund>, local: Boolean = true) = list.sortedByDescending { it.net }.map {
        val real = (1 + it.net) / (1 + inflation) - 1
        Row2(
            it.name, f("%.2f%%", it.net * 100),
            "${f("%.2f%%", it.gross * 100)} before tax" +
                (it.minimumKes?.let { m -> "  ·  minimum ${String.format(Locale.US, "%,d", m)}" } ?: "") +
                (if (local) "  ·  ${f("%+.1f%%", real * 100)} over inflation" else "  ·  in US dollars") +
                (if (it.detail.isNotBlank()) "\n${it.detail}" else ""),
            !local || real > 0
        )
    }

    val rows = when (tab) {
        0 -> funds(market.mmf)
        1 -> funds(market.usd, local = false)
        2 -> funds(market.fixed)
        3 -> funds(market.saccos)
        4 -> market.shares.map { Research.screen(it) }.sortedWith(compareByDescending<com.aurum.wealth.engine.Screened> { it.passes }.thenByDescending { it.score }).map {
            val s = it.share
            Row2(
                "${s.code}  ${s.name}", "KES ${f("%.2f", s.price)}",
                "P/E ${s.pe?.let { p -> f("%.1f", p) } ?: "none"}  ·  dividend ${f("%.1f%%", s.dividendYield * 100)}  ·  ${s.sector}\n" +
                    if (it.passes) "Passes every rule" else "Fails: ${it.fails.joinToString(", ")}",
                it.passes
            )
        }
        else -> state.inputs.assumptions.instruments.filter { it.grossYield > 0 && it.id != "mmf" && it.id != "equity" }.map {
            val real = (1 + it.netNominal) / (1 + inflation) - 1
            Row2(it.name, f("%.2f%%", it.netNominal * 100), "${f("%+.1f%%", real * 100)} over inflation\n${it.note}", real > 0)
        }
    }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        LazyColumn(Modifier.fillMaxSize().background(Ink.Base).padding(horizontal = 24.dp)) {
            item {
                Spacer(Modifier.height(32.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Label("RESEARCH")
                    Text("CLOSE", style = MaterialTheme.typography.labelSmall, color = Gold.Main, modifier = Modifier.clickable(onClick = onClose))
                }
                Spacer(Modifier.height(12.dp))
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    tabs.take(3).forEachIndexed { i, t -> Link(t.uppercase(), tab == i) { tab = i } }
                }
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    tabs.drop(3).forEachIndexed { i, t -> Link(t.uppercase(), tab == i + 3) { tab = i + 3 } }
                }
                Body(state.research.status + ". Returns are after withholding tax.")
                Link(if (busy) "RESEARCHING" else "RESEARCH AGAIN NOW") {
                    if (!busy) scope.launch {
                        busy = true
                        ResearchFeed.refresh(context, force = true)
                        onRefreshed()
                        busy = false
                    }
                }
                if (rows.isEmpty()) Body("Nothing read yet. Tap Research again now while online.")
            }
            items(rows) { row ->
                Rule()
                Column(Modifier.padding(vertical = 12.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(row.title, style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary, modifier = Modifier.weight(1f))
                        Text(row.value, style = MaterialTheme.typography.bodyLarge, color = if (row.good) Signal.Positive else Ivory.Secondary)
                    }
                    Body(row.detail)
                }
            }
        }
    }
}
