package com.aurum.wealth.ui

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aurum.wealth.Money
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Move
import com.aurum.wealth.data.RatesFeed
import com.aurum.wealth.engine.GoalInput
import com.aurum.wealth.engine.Instrument
import com.aurum.wealth.engine.MonteCarlo
import com.aurum.wealth.engine.Planner
import com.aurum.wealth.engine.SetAside
import com.aurum.wealth.engine.SimResult
import com.aurum.wealth.engine.Style
import com.aurum.wealth.engine.Verdict
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun pct(v: Double, signed: Boolean = false) = String.format(Locale.US, if (signed) "%+.2f%%" else "%.2f%%", v * 100)

@Composable
internal fun Label(text: String) = Text(text, style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)

@Composable
internal fun Body(text: String) = Text(text, style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)

@Composable
internal fun Link(text: String, active: Boolean = true, onClick: () -> Unit) = Text(
    text, style = MaterialTheme.typography.labelSmall, color = if (active) Gold.Main else Ivory.Tertiary,
    modifier = Modifier.clickable(onClick = onClick).padding(vertical = 12.dp)
)

@Composable
internal fun Rule() = HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)

@Composable
fun PlanScreen() {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var showAssumptions by remember { mutableStateOf(false) }
    var showTax by remember { mutableStateOf(false) }
    val state = rememberSetAside(version)
    val prefs = remember { setAsidePrefs(context) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(Unit) { if (RatesFeed.refresh(context)) version++ }

    fun choose(fraction: Double) {
        val edit = prefs.edit().putString("fraction", fraction.toString())
        if (!prefs.contains("startAt")) {
            edit.putLong("startAt", LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        }
        edit.apply()
        version++
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(40.dp))
        Label("SET ASIDE")
        if (state.fraction == null) {
            Text("Choose a share of every payment you receive.", style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
        } else {
            Text(Money(state.investOwed + state.taxOwed).format(), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
            val since = Instant.ofEpochMilli(state.since).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM"))
            Body("${(state.fraction * 100).roundToLong()}% of ${Money(state.incomeMinor).format()} received since $since, less what you have moved, plus tax reserve.")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(5, 10, 15, 20, 25, 30).forEach { p ->
                val selected = state.fraction != null && (state.fraction * 100).roundToLong() == p.toLong()
                Link("$p%", selected) { choose(p / 100.0) }
            }
        }
        if (state.fraction != null) {
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                Style.entries.forEach { s ->
                    Link(s.label.uppercase(), s == state.style) {
                        prefs.edit().putString("style", s.name).apply()
                        version++
                    }
                }
            }
            Spacer(Modifier.height(20.dp))
            Label("MOVE IT HERE")
            state.slices.forEach { slice ->
                Rule()
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(slice.name, style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary, modifier = Modifier.weight(1f))
                        Text(Money(slice.amountMinor).format(), style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
                    }
                    Body(slice.why)
                }
            }
            if (state.slices.isNotEmpty()) Link("I HAVE MOVED THIS") {
                val slices = state.slices
                scope.launch {
                    val now = System.currentTimeMillis()
                    slices.forEach { db.moves().insert(Move(instrumentId = it.instrumentId, amountMinor = it.amountMinor, date = now, kind = "setaside", waitingFor = it.waitingFor)) }
                }
            }
            if (state.taxOwed > 0) {
                Rule()
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tax reserve", style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
                        Text(Money(state.taxOwed).format(), style = MaterialTheme.typography.headlineSmall, color = Signal.Watch)
                    }
                    Body("Keep it apart, for example in a money-market fund. Residential rent tax is filed monthly.")
                    Link("I HAVE RESERVED THIS") {
                        val amount = state.taxOwed
                        scope.launch { db.moves().insert(Move(instrumentId = "tax", amountMinor = amount, date = System.currentTimeMillis(), kind = "tax")) }
                    }
                }
            }
            if (state.slices.isEmpty() && state.taxOwed == 0L) Body("You are up to date.")
            Projection(state)
        }

        Spacer(Modifier.height(28.dp))
        Label("AVENUES, BEST FIRST")
        val a = state.inputs.assumptions
        a.instruments.filter { it.grossYield > 0 }.sortedByDescending { it.netNominal }.forEach { i ->
            val real = Planner.realReturn(i.netNominal, a.inflation)
            val color = when (Planner.verdict(real, a.margin)) {
                Verdict.Pass -> Signal.Positive
                Verdict.Thin -> Signal.Watch
                Verdict.Fail -> Signal.Negative
            }
            Rule()
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(i.name + if (i.isAssumption) " (assumption)" else "", style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary, modifier = Modifier.weight(1f))
                Text(pct(real, signed = true), style = MaterialTheme.typography.bodyMedium, color = color)
            }
        }
        Spacer(Modifier.height(16.dp))
        Body("National inflation ${pct(a.inflation)} (${state.inputs.inflationSource}).")
        state.personal?.let { Body("Yours ${pct(it.rate)}, from ${(it.coverage * 100).toInt()}% of recent spending. Planning uses ${pct(state.planningRate)}.") }
        Body(RatesFeed.status(context))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Link("TAX YEAR") { showTax = true }
            Link("ASSUMPTIONS") { showAssumptions = true }
        }
        Body("Suggestions from stated assumptions, not licensed investment or tax advice.")
        Spacer(Modifier.height(24.dp))
    }
    if (showTax) TaxScreen { showTax = false; version++ }
    if (showAssumptions) AssumptionsDialog(state.inputs) { showAssumptions = false; version++ }
}

private data class Horizon(val years: Int, val sim: SimResult)

/** What the habit could grow to, from your average income. No goal to type in. */
@Composable
private fun Projection(state: SetAsideState) {
    val fraction = state.fraction ?: return
    val monthly = (state.monthlyIncome * fraction).roundToLong()
    if (monthly <= 0) return
    val a = state.inputs.assumptions
    val horizons by produceState<List<Horizon>>(emptyList(), monthly, state.style, a, state.planningRate) {
        value = withContext(Dispatchers.Default) {
            val parts = SetAside.weights(state.style, SetAside.picks(a, state.planningRate))
            if (parts.isEmpty()) emptyList() else {
                val blend = Instrument("blend", "Your mix", 0, parts.sumOf { it.first.netNominal * it.second }, 0.0, netQuoted = true)
                val risk = parts.sumOf { MonteCarlo.risk(it.first.id).first * it.second } to
                    parts.sumOf { MonteCarlo.risk(it.first.id).second * it.second }
                listOf(1, 5, 10).map { years ->
                    Horizon(years, MonteCarlo.run(GoalInput(years * 12, 0, null, 0, monthly), blend, state.planningRate, paths = 1500, riskOverride = risk))
                }
            }
        }
    }
    if (horizons.isEmpty()) return
    Spacer(Modifier.height(28.dp))
    Label("IF YOU KEEP THIS UP, ${Money(monthly).format()} A MONTH")
    horizons.forEach { h ->
        Rule()
        Column(Modifier.padding(vertical = 12.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(if (h.years == 1) "1 year" else "${h.years} years", style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
                Text("about ${Money(h.sim.medianMinor).format()}", style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
            }
            Body("Poor case ${Money(h.sim.poorMinor).format()}. ${(h.sim.beatsInflation * 100).toInt()}% chance of beating inflation.")
        }
    }
}
