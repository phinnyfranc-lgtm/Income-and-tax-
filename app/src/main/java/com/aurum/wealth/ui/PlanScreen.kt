package com.aurum.wealth.ui

import android.Manifest
import android.content.Intent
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
import com.aurum.wealth.data.ResearchFeed
import com.aurum.wealth.engine.GoalInput
import com.aurum.wealth.engine.Instrument
import com.aurum.wealth.engine.MonteCarlo
import com.aurum.wealth.engine.SimResult
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import kotlin.math.roundToLong
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private fun pct(v: Double, signed: Boolean = false) = String.format(Locale.US, if (signed) "%+.1f%%" else "%.1f%%", v * 100)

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
private fun Question(text: String, answers: List<String>, chosen: Int, onPick: (Int) -> Unit) {
    Text(text, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
    Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
        answers.forEachIndexed { i, a -> Link(a.uppercase(), i == chosen) { onPick(i) } }
    }
}

/** The advisor's notes, written from your figures. */
private fun notes(s: SetAsideState): List<String> {
    val out = mutableListOf<String>()
    out += if (s.emergencyTarget <= 0) "Record your spending so the safety net can be sized."
    else if (s.emergencyHeld >= s.emergencyTarget) "Safety net is full: ${s.emergencyMonths} months of spending."
    else "Build the safety net first: ${Money(s.emergencyHeld).format()} of ${Money(s.emergencyTarget).format()}, ${s.emergencyMonths} months of spending."
    if (s.mix.isNotEmpty()) {
        val net = s.mix.sumOf { it.net * it.weight }
        val real = (1 + net) / (1 + s.planningRate) - 1
        val margin = s.inputs.assumptions.margin
        out += "Your ${s.profile.label.lowercase()} mix earns about ${pct(net)} after tax, ${pct(real, true)} against ${pct(s.planningRate)} inflation. " +
            if (real >= margin) "That meets your margin." else "That is short of your ${pct(margin)} margin, so save more or give it longer."
        out += "Debt costing more than ${pct(net)} a year should be cleared before investing."
    }
    out += "A registered pension can reduce taxable employment pay. Ask your scheme for the current monthly limit."
    if (s.mix.any { it.id == "sacco" }) out += "SACCO deposits are locked until you leave the SACCO. Only use money you will not need."
    return out
}

@Composable
fun PlanScreen() {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val scope = rememberCoroutineScope()
    var version by remember { mutableIntStateOf(0) }
    var researching by remember { mutableStateOf(false) }
    var showAssumptions by remember { mutableStateOf(false) }
    var showTax by remember { mutableStateOf(false) }
    var showResearch by remember { mutableStateOf(false) }
    val state = rememberSetAside(version)
    val prefs = remember { setAsidePrefs(context) }
    val askNotify = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}

    LaunchedEffect(Unit) {
        if (RatesFeed.refresh(context)) version++
        researching = true
        if (ResearchFeed.refresh(context)) version++
        researching = false
    }

    fun choose(percent: Int) {
        val edit = prefs.edit().putString("fraction", (percent / 100.0).toString())
        if (!prefs.contains("startAt")) {
            edit.putLong("startAt", LocalDate.now().withDayOfMonth(1).atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        }
        edit.apply()
        version++
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val percent = state.fraction?.let { (it * 100).roundToLong().toInt() }
    val answered = state.horizon >= 0 && state.fall >= 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(40.dp))
        Label("YOUR ADVISER")
        if (percent == null) {
            Text("Set aside ${state.suggested}% of what you receive.", style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
            Body("Worked out from your last 90 days of income and spending.")
            Link("ACCEPT ${state.suggested}%") { choose(state.suggested) }
        } else {
            Text(Money(state.investOwed + state.taxOwed).format(), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
            Body("To set aside now, $percent% of income plus tax reserve. Your figures suggest ${state.suggested}%.")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(5, 10, 15, 20, 25, 30).forEach { p -> Link("$p%", p == percent) { choose(p) } }
        }
        Spacer(Modifier.height(12.dp))
        Question("When might you need this money?", listOf("Under 2 yrs", "2 to 5", "Longer"), state.horizon) {
            prefs.edit().putInt("horizon", it).apply(); version++
        }
        Question("If your shares fell by a fifth, you would", listOf("Sell", "Wait", "Buy more"), state.fall) {
            prefs.edit().putInt("fall", it).apply(); version++
        }
        Body(if (answered) "Profile: ${state.profile.label}" else "Treated as Conservative until you answer both.")

        Spacer(Modifier.height(24.dp))
        Label("ADVICE")
        notes(state).forEach {
            Spacer(Modifier.height(8.dp))
            Text(it, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
        }

        if (percent != null) {
            Spacer(Modifier.height(28.dp))
            Label("DO THIS NOW")
            state.orders.forEach { order ->
                Rule()
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(order.product, style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary, modifier = Modifier.weight(1f))
                        Text(Money(order.amountMinor).format(), style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
                    }
                    Body(order.why)
                }
            }
            if (state.orders.isNotEmpty()) Link("I HAVE DONE THIS") {
                val orders = state.orders
                scope.launch {
                    val now = System.currentTimeMillis()
                    orders.forEach {
                        db.moves().insert(Move(instrumentId = it.instrumentId, amountMinor = it.amountMinor, date = now, kind = "setaside", waitingFor = it.waitingFor, product = it.product))
                    }
                }
            }
            if (state.taxOwed > 0) {
                Rule()
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tax reserve", style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
                        Text(Money(state.taxOwed).format(), style = MaterialTheme.typography.headlineSmall, color = Signal.Watch)
                    }
                    Body("Keep it apart, for example in a money-market fund.")
                    Link("I HAVE RESERVED THIS") {
                        val amount = state.taxOwed
                        scope.launch { db.moves().insert(Move(instrumentId = "tax", amountMinor = amount, date = System.currentTimeMillis(), kind = "tax")) }
                    }
                }
            }
            if (state.orders.isEmpty() && state.taxOwed == 0L) Body("Nothing to move. You are up to date.")
        }

        if (state.mix.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Label("TARGET MIX")
            state.mix.forEach {
                Rule()
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(it.name, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary, modifier = Modifier.weight(1f))
                    Text("${(it.weight * 100).roundToLong()}%  ·  ${pct(it.net)}", style = MaterialTheme.typography.bodyMedium, color = Ivory.Primary)
                }
            }
        }
        if (percent != null) Projection(state, percent / 100.0)

        Spacer(Modifier.height(24.dp))
        Body(if (researching) "Researching the market now" else state.research.status)
        Body(RatesFeed.status(context))
        Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
            Link("RESEARCH") { showResearch = true }
            Link("TAX YEAR") { showTax = true }
            Link("ASSUMPTIONS") { showAssumptions = true }
        }
        Link("SHARE THIS ADVICE") {
            val text = buildString {
                appendLine("Aurum advice, ${LocalDate.now()}")
                notes(state).forEach { appendLine("- $it") }
                if (state.orders.isNotEmpty()) appendLine("\nTo do now:")
                state.orders.forEach { appendLine("${it.product}: ${Money(it.amountMinor).format()}. ${it.why}") }
                appendLine("\nEstimates from public data and stated assumptions, not licensed advice.")
            }
            context.startActivity(Intent.createChooser(Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share advice"))
        }
        Body("Screened from public data by fixed rules. Not licensed investment advice. Confirm a yield or price with the provider before you pay.")
        Spacer(Modifier.height(24.dp))
    }
    if (showTax) TaxScreen { showTax = false; version++ }
    if (showAssumptions) AssumptionsDialog(state.inputs) { showAssumptions = false; version++ }
    if (showResearch) ResearchScreen(state, onRefreshed = { version++ }) { showResearch = false }
}

private data class Horizon(val years: Int, val sim: SimResult)

@Composable
private fun Projection(state: SetAsideState, fraction: Double) {
    val monthly = (state.monthlyIncome * fraction).roundToLong()
    if (monthly <= 0 || state.mix.isEmpty()) return
    val mix = state.mix
    val rate = state.planningRate
    val horizons by produceState<List<Horizon>>(emptyList(), monthly, mix, rate) {
        value = withContext(Dispatchers.Default) {
            val blend = Instrument("blend", "Your mix", 0, mix.sumOf { it.net * it.weight }, 0.0, netQuoted = true)
            val risk = mix.sumOf { it.volatility * it.weight } to 0.3
            listOf(1, 5, 10).map { years ->
                Horizon(years, MonteCarlo.run(GoalInput(years * 12, 0, null, 0, monthly), blend, rate, paths = 1500, riskOverride = risk))
            }
        }
    }
    if (horizons.isEmpty()) return
    Spacer(Modifier.height(28.dp))
    Label("IF YOU KEEP SETTING ASIDE ${Money(monthly).format()} A MONTH")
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
