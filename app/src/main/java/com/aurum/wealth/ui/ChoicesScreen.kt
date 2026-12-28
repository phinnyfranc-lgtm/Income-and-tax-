package com.aurum.wealth.ui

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
import com.aurum.wealth.data.ChoiceStore
import com.aurum.wealth.data.ResearchFeed
import com.aurum.wealth.engine.Choices
import com.aurum.wealth.engine.Fund
import com.aurum.wealth.engine.Market
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ivory
import java.util.Locale

/** Tap the providers you use. Nothing ticked in a section means the whole market. */
@Composable
fun ChoicesScreen(market: Market, onClose: () -> Unit) {
    val context = LocalContext.current
    var choices by remember { mutableStateOf(ChoiceStore.load(context)) }
    var fee by remember { mutableStateOf(String.format(Locale.US, "%.2f", choices.brokerFee * 100)) }

    fun update(c: Choices) {
        choices = c
        ChoiceStore.save(context, c)
    }
    fun Set<String>.toggle(value: String): Set<String> {
        val same = firstOrNull { Choices.key(it) == Choices.key(value) }
        return if (same != null) this - same else this + value
    }
    fun names(funds: List<Fund>, chosen: Set<String>): List<String> =
        (funds.sortedByDescending { it.net }.map { it.name } + chosen).distinctBy { Choices.key(it) }

    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Column(
            Modifier.fillMaxSize().aurumBackdrop().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)
        ) {
            Spacer(Modifier.height(32.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Label("MY PROVIDERS")
                Text("DONE", style = MaterialTheme.typography.labelSmall, color = Gold.Main, modifier = Modifier.clickable(onClick = onClose))
            }
            Body("Tick what you use and suggestions stay within it. A section with nothing ticked considers everything.")

            Section("MONEY-MARKET FUNDS", choices.mmf, { update(choices.copy(mmf = emptySet())) }) {
                names(market.mmf, choices.mmf).forEach { n ->
                    Tick(n, choices.mmf.any { Choices.key(it) == Choices.key(n) }) { update(choices.copy(mmf = choices.mmf.toggle(n))) }
                }
            }
            Section("FIXED INCOME FUNDS", choices.fixed, { update(choices.copy(fixed = emptySet())) }) {
                names(market.fixed, choices.fixed).forEach { n ->
                    Tick(n, choices.fixed.any { Choices.key(it) == Choices.key(n) }) { update(choices.copy(fixed = choices.fixed.toggle(n))) }
                }
            }
            Section("SACCOS", choices.saccos, { update(choices.copy(saccos = emptySet())) }) {
                Tick("Leave SACCOs out", choices.noSacco) { update(choices.copy(noSacco = !choices.noSacco)) }
                if (!choices.noSacco) names(market.saccos, choices.saccos).forEach { n ->
                    Tick(n, choices.saccos.any { Choices.key(it) == Choices.key(n) }) { update(choices.copy(saccos = choices.saccos.toggle(n))) }
                }
            }
            Section("COMPANIES", choices.shares, { update(choices.copy(shares = emptySet())) }) {
                val read = market.shares.associateBy { it.code }
                ResearchFeed.shareCodes.forEach { code ->
                    Tick(read[code]?.let { "$code  ${it.name}" } ?: code, code in choices.shares) {
                        update(choices.copy(shares = if (code in choices.shares) choices.shares - code else choices.shares + code))
                    }
                }
            }

            Spacer(Modifier.height(24.dp))
            Label("BROKER")
            Spacer(Modifier.height(10.dp))
            AurumField("Broker's name", choices.broker, KeyboardType.Text) { update(choices.copy(broker = it)) }
            Spacer(Modifier.height(14.dp))
            AurumField("Total fee per purchase, %", fee, KeyboardType.Decimal) {
                fee = it
                val v = it.toDoubleOrNull()
                if (v != null && v >= 0.0 && v <= 10.0) update(choices.copy(brokerFee = v / 100))
            }
            Spacer(Modifier.height(32.dp))
        }
    }
}

@Composable
private fun Section(title: String, chosen: Set<String>, onClear: () -> Unit, content: @Composable () -> Unit) {
    Spacer(Modifier.height(24.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Label(title)
        Text(
            if (chosen.isEmpty()) "ALL" else "CLEAR ${chosen.size}",
            style = MaterialTheme.typography.labelSmall, color = Ivory.Tertiary,
            modifier = Modifier.clickable(onClick = onClear)
        )
    }
    Spacer(Modifier.height(6.dp))
    content()
}

@Composable
private fun Tick(name: String, on: Boolean, onToggle: () -> Unit) {
    Rule()
    Row(Modifier.fillMaxWidth().clickable(onClick = onToggle).padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(name, style = MaterialTheme.typography.bodyMedium, color = if (on) Gold.Main else Ivory.Secondary, modifier = Modifier.weight(1f))
        if (on) Text("✓", style = MaterialTheme.typography.bodyLarge, color = Gold.Main)
    }
}
