package com.aurum.wealth.ui

import android.Manifest
import java.time.format.DateTimeFormatter
import java.time.Instant
import com.aurum.wealth.engine.Pot
import com.aurum.wealth.engine.Advisor
import com.aurum.wealth.data.PotSync
import androidx.room.withTransaction
import androidx.compose.foundation.background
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
    out += s.choices.warnings(s.research.market)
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
    var showChoices by remember { mutableStateOf(false) }
    var confirmCancel by remember { mutableStateOf(false) }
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
        prefs.edit().putString("fraction", (percent / 100.0).toString()).apply()
        PotSync.activeFrom(context) // remembers the moment of switching on
        version++
        if (Build.VERSION.SDK_INT >= 33) askNotify.launch(Manifest.permission.POST_NOTIFICATIONS)
    }

    val percent = state.fraction?.let { (it * 100).roundToLong().toInt() }
    val answered = state.horizon >= 0 && state.fall >= 0

    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp)) {
        Spacer(Modifier.height(24.dp))
        BrandHeader()
        Spacer(Modifier.height(28.dp))
        if (percent == null) {
            Label("YOUR ADVISER")
            Text("Set aside ${state.suggested}% of what you receive from now on.", style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
            Body("Suggested from your last 90 days. Money already received is not touched.")
            Link("ACCEPT ${state.suggested}%") { choose(state.suggested) }
        } else {
            Label("KEEP YOUR BALANCE AT OR ABOVE")
            Text(Money(state.floorMinor).format(), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
            val balance = state.balanceMinor
            val short = Pot.shortfall(state.floorMinor, balance)
            if (balance == null) Body("No M-Pesa balance read yet.")
            else if (short > 0) Text(
                "M-Pesa holds ${Money(balance).format()}, ${Money(short).format()} below. Your next receipt should make this good first.",
                style = MaterialTheme.typography.bodyMedium, color = Signal.Negative
            )
            else Body("M-Pesa holds ${Money(balance).format()}. Free to spend: ${Money(balance - state.floorMinor).format()}.")
            val since = Instant.ofEpochMilli(state.activeFrom).atZone(ZoneId.systemDefault()).format(DateTimeFormatter.ofPattern("d MMM, HH:mm"))
            Body("$percent% of each receipt since $since. Your figures suggest ${state.suggested}%.")
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            listOf(5, 10, 15, 20, 25, 30, 50).forEach { p -> Link("$p%", p == percent) { choose(p) } }
        }

        if (percent != null) {
            Spacer(Modifier.height(20.dp))
            Label("THIS CYCLE")
            val daysLeft = state.cycleStart?.let { ((it + Pot.CYCLE_MILLIS - System.currentTimeMillis()) / 86_400_000L).coerceAtLeast(0) }
            val target = state.target
            // The dial shows progress to the target, or time passed when there is none.
            val progress = if (target != null) state.openMinor.toFloat() / target.amountMinor.coerceAtLeast(1L)
            else daysLeft?.let { 1f - it / 30f } ?: 0f
            Dial(
                progress, Money(state.openMinor).format(),
                if (target == null) "reserved" else "of ${Money(target.amountMinor).format()}"
            )
            Body(
                when {
                    target != null && daysLeft != null -> "What it takes to ${target.purpose}. Closes when reached, or in $daysLeft days."
                    target != null -> "What it takes to ${target.purpose}. Starts with your next receipt."
                    daysLeft != null -> "No purchase needs a set amount now, so this cycle closes in $daysLeft days."
                    else -> "Starts with your next receipt and runs for 30 days."
                }
            )

            // Idle money in M-Pesa earns nothing, so offer to hold the pot where it does.
            val cash = Advisor.best(state.market.mmf, state.floorMinor)
            val unparked = state.floorMinor - state.taxOwed
            if (cash != null && unparked >= 100_000L) {
                Body("M-Pesa pays no interest. You can hold the reserved money in ${cash.name} until the cycle closes.")
                Link("I MOVED ${Money(unparked).format()} THERE") {
                    scope.launch {
                        db.moves().insert(Move(instrumentId = "mmf", amountMinor = unparked, date = System.currentTimeMillis(), kind = "park", waitingFor = "pot", product = cash.name))
                    }
                }
            }
            if (state.parkedMinor > 0) Body("Already held for this purpose: ${Money(state.parkedMinor).format()}.")

            if (state.readyMinor > 0) {
                Spacer(Modifier.height(20.dp))
                Label("READY TO INVEST, ${Money(state.readyMinor).format()}")
                if (state.orders.isEmpty()) Body("Nothing on your list can take this money. Change it under My funds, SACCOs and broker below.")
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
                if (state.orders.isNotEmpty()) Link("I HAVE INVESTED THIS") {
                    val orders = state.orders
                    val release = minOf(state.parkedMinor, state.readyMinor)
                    scope.launch {
                        db.withTransaction {
                            val now = System.currentTimeMillis()
                            if (release > 0) db.moves().insert(Move(instrumentId = "mmf", amountMinor = -release, date = now, kind = "release", waitingFor = "pot"))
                            orders.forEach {
                                db.moves().insert(Move(instrumentId = it.instrumentId, amountMinor = it.amountMinor, date = now, kind = "setaside", waitingFor = it.waitingFor, product = it.product))
                            }
                            db.reserves().allocateClosed()
                        }
                    }
                }
            }
            if (state.taxOwed > 0) {
                Rule()
                Column(Modifier.padding(vertical = 14.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("Tax reserve, included above", style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
                        Text(Money(state.taxOwed).format(), style = MaterialTheme.typography.headlineSmall, color = Signal.Watch)
                    }
                    Link("I HAVE MOVED THE TAX ASIDE") {
                        val amount = state.taxOwed
                        scope.launch { db.moves().insert(Move(instrumentId = "tax", amountMinor = amount, date = System.currentTimeMillis(), kind = "tax")) }
                    }
                }
            }
            if (state.openMinor + state.readyMinor > 0) {
                Link(if (confirmCancel) "TAP AGAIN TO RELEASE IT ALL" else "I HAD TO SPEND IT", active = false) {
                    if (!confirmCancel) confirmCancel = true else {
                        confirmCancel = false
                        val parked = state.parkedMinor
                        scope.launch {
                            db.withTransaction {
                                // Anything already parked stays yours and joins your ordinary savings.
                                if (parked > 0) {
                                    val now = System.currentTimeMillis()
                                    db.moves().insert(Move(instrumentId = "mmf", amountMinor = -parked, date = now, kind = "release", waitingFor = "pot"))
                                    db.moves().insert(Move(instrumentId = "mmf", amountMinor = parked, date = now, kind = "release"))
                                }
                                db.reserves().cancelAll()
                            }
                        }
                    }
                }
            }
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

        if (state.mix.isNotEmpty()) {
            Spacer(Modifier.height(28.dp))
            Label("TARGET MIX")
            AllocationBar(state.mix.map { it.weight.toFloat() })
            state.mix.forEachIndexed { index, it ->
                Rule()
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                    Dot(index)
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
        Link("MY FUNDS, SACCOS AND BROKER") { showChoices = true }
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
    if (showChoices) ChoicesScreen(state.research.market) { showChoices = false; version++ }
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
