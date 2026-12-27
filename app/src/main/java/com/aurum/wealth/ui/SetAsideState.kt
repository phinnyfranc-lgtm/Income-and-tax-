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
import com.aurum.wealth.engine.PersonalInflationCalc
import com.aurum.wealth.engine.Profile
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import java.time.LocalDate

internal fun setAsidePrefs(context: Context) = context.getSharedPreferences("aurum_setaside", Context.MODE_PRIVATE)

private const val DAY = 24L * 60 * 60 * 1000

data class SetAsideState(
    val fraction: Double?,
    val suggested: Int,
    val horizon: Int,
    val fall: Int,
    val profile: Profile,
    val activeFrom: Long,
    val openMinor: Long,
    val cycleStart: Long?,
    val targetMinor: Long,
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
    val research: Snapshot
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
    val prefs = remember { setAsidePrefs(context) }
    val fraction = remember(version) { prefs.getString("fraction", null)?.toDoubleOrNull() }
    val horizon = remember(version) { prefs.getInt("horizon", -1) }
    val fall = remember(version) { prefs.getInt("fall", -1) }
    val profile = if (horizon < 0 || fall < 0) Profile.Conservative else Advisor.profile(horizon, fall)
    val activeFrom = remember(version) { PotSync.activeFrom(context) }

    val now = System.currentTimeMillis()
    val real = entries.filter { it.source != "sample" && it.category !in Pot.notIncome }
    val recent = real.filter { it.timestamp >= now - 90 * DAY }
    val months = recent.minOfOrNull { it.timestamp }?.let { ((now - it) / (30 * DAY) + 1).coerceIn(1L, 3L) } ?: 1L
    val spend = recent.filter { it.amountMinor < 0 }.groupBy { it.category }
        .mapValues { (_, list) -> -list.sumOf { it.amountMinor } }
    val spending = spend.values.sum()
    val incomes = recent.filter { it.amountMinor > 0 }
    val byMonth = incomes.groupBy { (now - it.timestamp) / (30 * DAY) }.values.map { list -> list.sumOf { it.amountMinor } }
    val personal = PersonalInflationCalc.compute(spend, inputs.categoryRates)
    val national = inputs.assumptions.inflation
    val planning = if (personal != null && personal.coverage >= 0.5) maxOf(national, personal.rate) else national

    val cashIds = setOf("mmf", "tbill91", "tbill182", "tbill364")
    val emergencyHeld = moves.filter { it.instrumentId in cashIds && it.waitingFor == null }.sumOf { it.amountMinor }
    val emergencyMonths = Advisor.emergencyMonths(byMonth)
    val emergencyTarget = emergencyMonths * (spending / months)

    val year = LocalDate.now().year
    val pay = context.getSharedPreferences("aurum_tax", Context.MODE_PRIVATE)
        .getString("pay_$year", null)?.replace(",", "")?.toBigDecimalOrNull()?.movePointRight(2)?.toLong() ?: 0L
    val taxOwed = if (fraction == null) 0L else taxReserveDue(entries, tags, rules, moves, pay, activeFrom, year)

    val unallocated = reserves.filter { !it.allocated }
    val open = unallocated.filter { it.batch == 0L }
    val ready = unallocated.filter { it.batch > 0L }.sumOf { it.amountMinor }
    val parked = moves.filter { it.waitingFor == "pot" }.sumOf { it.amountMinor }.coerceAtLeast(0)
    val floor = Pot.floor(unallocated.sumOf { it.amountMinor }, parked, taxOwed)
    // M-Pesa states the balance in each message; the newest one is used.
    val balance = entries.filter { it.balanceMinor != null }
        .maxWithOrNull(compareBy<LedgerEntry> { it.timestamp }.thenBy { it.id })?.balanceMinor

    val typical = incomes.sumOf { it.amountMinor } / months
    return SetAsideState(
        fraction, Advisor.suggestedRate(incomes.sumOf { it.amountMinor }, spending), horizon, fall, profile,
        activeFrom, open.sumOf { it.amountMinor }, open.minOfOrNull { it.createdAt }, PotSync.target(context),
        ready, parked, floor, balance, taxOwed,
        Advisor.orders(ready, emergencyHeld, emergencyTarget, profile, research.market, inputs.assumptions, planning),
        Advisor.mix(profile, research.market, inputs.assumptions, planning, maxOf(ready, 1_000_000L)),
        emergencyHeld, emergencyTarget, emergencyMonths, typical, inputs, personal, planning, research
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
