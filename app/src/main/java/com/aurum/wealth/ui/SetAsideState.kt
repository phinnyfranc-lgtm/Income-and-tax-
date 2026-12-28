package com.aurum.wealth.ui

import android.content.Context
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aurum.wealth.Money
import com.aurum.wealth.engine.Market
import com.aurum.wealth.engine.Choices
import com.aurum.wealth.data.ChoiceStore
import com.aurum.wealth.data.figures
import com.aurum.wealth.engine.CycleTarget
import com.aurum.wealth.ui.theme.Signal
import com.aurum.wealth.engine.Pot
import com.aurum.wealth.data.taxReserveDue
import com.aurum.wealth.data.PotSync
import com.aurum.wealth.data.LedgerEntry
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.PlanInputs
import com.aurum.wealth.data.PlanSettings
import com.aurum.wealth.data.ResearchFeed
import com.aurum.wealth.data.Snapshot
import com.aurum.wealth.engine.Advisor
import com.aurum.wealth.engine.Allocation
import com.aurum.wealth.engine.Order
import com.aurum.wealth.engine.PersonalInflation
import com.aurum.wealth.engine.Profile
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import java.time.LocalDate

internal fun setAsidePrefs(context: Context) = context.getSharedPreferences("aurum_setaside", Context.MODE_PRIVATE)

data class SetAsideState(
    val fraction: Double?,
    val suggested: Int,
    val horizon: Int,
    val fall: Int,
    val profile: Profile,
    val activeFrom: Long,
    val openMinor: Long,
    val cycleStart: Long?,
    val target: CycleTarget?,
    val readyMinor: Long,
    val parkedMinor: Long,
    val floorMinor: Long,
    val balanceMinor: Long?,
    val taxOwed: Long,
    val orders: List<Order>,
    val mix: List<Allocation>,
    val emergencyHeld: Long,
    val emergencyTarget: Long,
    val emergencyMonths: Int,
    val monthlyIncome: Long,
    val inputs: PlanInputs,
    val personal: PersonalInflation?,
    val planningRate: Double,
    val research: Snapshot,
    val choices: Choices,
    val market: Market
)

/** The advisor's file on you, rebuilt from the ledger. Bump [version] after settings or research change. */
@Composable
fun rememberSetAside(version: Int): SetAsideState {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    val entries by remember { db.ledger().observeAll() }.collectAsState(initial = emptyList())
    val moves by remember { db.moves().observeAll() }.collectAsState(initial = emptyList())
    val tags by remember { db.tax().observeTags() }.collectAsState(initial = emptyList())
    val rules by remember { db.tax().observeRules() }.collectAsState(initial = emptyList())
    val reserves by remember { db.reserves().observeAll() }.collectAsState(initial = emptyList())
    LaunchedEffect(entries, version) { PotSync.sync(context) }
    val research by produceState(ResearchFeed.starting, version) { value = ResearchFeed.load(context) }
    val inputs = remember(version) { PlanSettings.load(context) }
    val choices = remember(version) { ChoiceStore.load(context) }
    // Everything suggested comes from your own list; the Research screen still shows the whole market.
    val market = choices.apply(research.market)
    val prefs = remember { setAsidePrefs(context) }
    val fraction = remember(version) { prefs.getString("fraction", null)?.toDoubleOrNull() }
    val horizon = remember(version) { prefs.getInt("horizon", -1) }
    val fall = remember(version) { prefs.getInt("fall", -1) }
    val profile = if (horizon < 0 || fall < 0) Profile.Conservative else Advisor.profile(horizon, fall)
    val activeFrom = remember(version) { PotSync.activeFrom(context) }

    val unallocated = reserves.filter { !it.allocated }
    val open = unallocated.filter { it.batch == 0L }
    val ready = unallocated.filter { it.batch > 0L }.sumOf { it.amountMinor }
    val f = figures(entries, moves, inputs, market, profile, ready)

    val year = LocalDate.now().year
    val pay = context.getSharedPreferences("aurum_tax", Context.MODE_PRIVATE)
        .getString("pay_$year", null)?.replace(",", "")?.toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
    val taxOwed = if (fraction == null) 0L else taxReserveDue(entries, tags, rules, moves, pay, activeFrom, year)

    val parked = moves.filter { it.waitingFor == "pot" }.sumOf { it.amountMinor }.coerceAtLeast(0)
    val floor = Pot.floor(unallocated.sumOf { it.amountMinor }, parked, taxOwed)
    // M-Pesa states the balance in each message; the newest one is used.
    val balance = entries.filter { it.balanceMinor != null }
        .maxWithOrNull(compareBy<LedgerEntry> { it.timestamp }.thenBy { it.id })?.balanceMinor

    return SetAsideState(
        fraction, Advisor.suggestedRate(f.recentIncome, f.spending), horizon, fall, profile,
        activeFrom, open.sumOf { it.amountMinor }, open.minOfOrNull { it.createdAt }, f.target,
        ready, parked, floor, balance, taxOwed,
        Advisor.orders(ready, f.emergencyHeld, f.emergencyTarget, profile, market, inputs.assumptions, f.planningRate, choices.broker, choices.brokerFee),
        f.mix, f.emergencyHeld, f.emergencyTarget, f.emergencyMonths, f.monthlyIncome, inputs, f.personal, f.planningRate, research, choices, market
    )
}

@Composable
fun SetAsideSummary(onOpen: () -> Unit) {
    val state = rememberSetAside(0)
    val short = Pot.shortfall(state.floorMinor, state.balanceMinor)
    HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
    Column(Modifier.fillMaxWidth().clickable(onClick = onOpen).padding(vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("Keep at least", style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
            Text(
                if (state.fraction == null) "Set up  ›" else Money(state.floorMinor).format() + "  ›",
                style = MaterialTheme.typography.headlineSmall, color = Gold.Main
            )
        }
        if (short > 0) Text("Balance is ${Money(short).format()} below it", style = MaterialTheme.typography.bodyMedium, color = Signal.Negative)
        if (state.readyMinor > 0) Text("${Money(state.readyMinor).format()} is ready to invest", style = MaterialTheme.typography.bodyMedium, color = Signal.Positive)
    }
}
