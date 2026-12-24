package com.aurum.wealth.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.aurum.wealth.Money
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.Goal
import com.aurum.wealth.data.PlanSettings
import com.aurum.wealth.data.RatesFeed
import com.aurum.wealth.engine.Assumptions
import com.aurum.wealth.engine.GoalInput
import com.aurum.wealth.engine.MonteCarlo
import com.aurum.wealth.engine.PersonalInflationCalc
import com.aurum.wealth.engine.Planner
import com.aurum.wealth.engine.SimResult
import com.aurum.wealth.engine.Verdict
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private fun pct(value: Double, signed: Boolean = false) =
    String.format(Locale.US, if (signed) "%+.2f%%" else "%.2f%%", value * 100)

private fun verdictColor(v: Verdict): Color = when (v) {
    Verdict.Pass -> Signal.Positive
    Verdict.Thin -> Signal.Watch
    Verdict.Fail -> Signal.Negative
}

private fun verdictWord(v: Verdict) = when (v) {
    Verdict.Pass -> "Beats inflation"
    Verdict.Thin -> "Barely beats inflation"
    Verdict.Fail -> "Loses to inflation"
}

@Composable
fun PlanScreen() {
    val context = LocalContext.current
    val db = remember { AurumDatabase.get(context) }
    var inputs by remember { mutableStateOf(PlanSettings.load(context)) }
    val goals by remember { db.goals().observeAll() }.collectAsState(initial = emptyList())
    val entries by remember { db.ledger().observeAll() }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Goal?>(null) }
    var adding by remember { mutableStateOf(false) }
    var showAssumptions by remember { mutableStateOf(false) }
    var openNote by remember { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now().withDayOfMonth(1) }

    LaunchedEffect(Unit) {
        if (RatesFeed.refresh(context)) inputs = PlanSettings.load(context)
    }

    val assumptions = inputs.assumptions
    val since = remember { System.currentTimeMillis() - 90L * 24 * 60 * 60 * 1000 }
    val spend = entries.filter { it.amountMinor < 0 && it.timestamp >= since && it.source != "sample" }
        .groupBy { it.category }
        .mapValues { (_, list) -> -list.sumOf { it.amountMinor } }
    val personal = PersonalInflationCalc.compute(spend, inputs.categoryRates)
    // Use your own rate only when it covers enough spending, and never plan below the national figure.
    val planning = if (personal != null && personal.coverage >= 0.5) maxOf(assumptions.inflation, personal.rate) else assumptions.inflation
    val goalAssumptions = assumptions.copy(inflation = planning)

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            Spacer(Modifier.height(40.dp))
            Text("NATIONAL INFLATION", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Text(pct(assumptions.inflation), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
            Text(inputs.inflationSource, style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
            Spacer(Modifier.height(20.dp))
            Text("YOUR INFLATION", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            if (personal == null) {
                Text(
                    "Categorise your spending to see your own rate.",
                    style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
                )
            } else {
                Text(pct(personal.rate), style = MaterialTheme.typography.displayMedium, color = Gold.Main)
                Text(
                    "Based on ${(personal.coverage * 100).toInt()}% of the last 90 days of spending. " +
                        personal.lines.take(3).joinToString { "${it.category} ${pct(it.rate)}" },
                    style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
                )
            }
            Spacer(Modifier.height(12.dp))
            Text(
                "Goals without their own rate are planned at ${pct(planning)}, plus ${String.format(Locale.US, "%.1f", assumptions.margin * 100)} points margin.",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary
            )
            Text(
                "ASSUMPTIONS", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                modifier = Modifier.clickable { showAssumptions = true }.padding(vertical = 16.dp)
            )
            Text("EARNINGS AFTER TAX, ABOVE NATIONAL INFLATION", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(8.dp))
        }
        items(assumptions.instruments, key = { it.id }) { inst ->
            val notSet = inst.grossYield <= 0
            val real = Planner.realReturn(inst.netNominal, assumptions.inflation)
            val verdict = Planner.verdict(real, assumptions.margin)
            HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
            Column(Modifier.fillMaxWidth().clickable { openNote = if (openNote == inst.id) null else inst.id }.padding(vertical = 14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(inst.name, style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
                    Text(
                        if (notSet) "Not set" else pct(real, signed = true),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (notSet) Ivory.Tertiary else verdictColor(verdict)
                    )
                }
                Text(
                    if (notSet) "Enter a yield under Assumptions" else
                        "${verdictWord(verdict)}  ·  keep ${pct(inst.netNominal)} a year" + if (inst.isAssumption) "  ·  assumption" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
                )
                if (openNote == inst.id) Text(inst.note, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
            }
        }
        item {
            Spacer(Modifier.height(36.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("GOALS", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
                Text(
                    "+ ADD GOAL", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                    modifier = Modifier.clickable { adding = true }
                )
            }
            Spacer(Modifier.height(8.dp))
            if (goals.isEmpty()) Text(
                "Add a future expense to see what it will cost and how likely you are to meet it.",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
            )
        }
        items(goals, key = { it.id }) { goal -> GoalCard(goal, goalAssumptions, today) { editing = goal } }
        item {
            Spacer(Modifier.height(24.dp))
            Text(
                "Chances come from a simulation of these assumptions. They are estimates, not promises or investment advice.",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (adding) GoalDialog(null) { adding = false }
    editing?.let { GoalDialog(it) { editing = null } }
    if (showAssumptions) AssumptionsDialog(inputs) {
        showAssumptions = false
        inputs = PlanSettings.load(context)
    }
}

private val monthFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())

private data class Outlook(val sim: SimResult, val monthly80: Long)

@Composable
private fun GoalCard(goal: Goal, assumptions: Assumptions, today: LocalDate, onClick: () -> Unit) {
    val target = LocalDate.ofEpochDay(goal.targetEpochDay).withDayOfMonth(1)
    val months = ChronoUnit.MONTHS.between(today, target).toInt()
    val input = GoalInput(months, goal.costTodayMinor, goal.goalInflation, goal.savedMinor, goal.monthlyMinor)
    val plan = Planner.plan(input, assumptions)
    val outlook by produceState<Outlook?>(initialValue = null, input, assumptions) {
        value = null
        value = withContext(Dispatchers.Default) {
            plan.instrument?.let {
                Outlook(
                    MonteCarlo.run(input, it, assumptions.inflation),
                    MonteCarlo.monthlyForConfidence(input, it, assumptions.inflation)
                )
            }
        }
    }
    val chance = outlook?.sim?.chance
    val statusColor = when {
        chance == null -> Ivory.Tertiary
        chance >= 0.8 -> Signal.Positive
        chance >= 0.5 -> Signal.Watch
        else -> Signal.Negative
    }
    val statusWord = when {
        chance == null -> "Calculating"
        chance >= 0.8 -> "On course"
        chance >= 0.5 -> "Watch"
        else -> "Behind"
    }
    HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(goal.name, style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
            Text(statusWord, style = MaterialTheme.typography.bodyLarge, color = statusColor)
        }
        Text("${target.format(monthFormat)}  ·  ${plan.bucket.label}", style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
        Spacer(Modifier.height(10.dp))
        Text(
            "${Money(goal.costTodayMinor).format()} today becomes about ${Money(plan.futureCostMinor).format()}",
            style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary
        )
        Text(
            plan.instrument?.let { "Best fit: ${it.name}, ${pct(plan.netReal, signed = true)} above its inflation" }
                ?: "No instrument suits this horizon",
            style = MaterialTheme.typography.bodyMedium, color = verdictColor(plan.verdict)
        )
        outlook?.let { o ->
            Spacer(Modifier.height(10.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline)) {
                Box(Modifier.fillMaxWidth(o.sim.chance.toFloat()).height(1.dp).background(if (o.sim.chance >= 0.8) Gold.Main else Ivory.Tertiary))
            }
            Text("${(o.sim.chance * 100).toInt()}% chance of reaching it", style = MaterialTheme.typography.bodyLarge, color = Ivory.Primary)
            Text(
                "${(o.sim.beatsInflation * 100).toInt()}% chance your money beats inflation  ·  poor case ${Money(o.sim.poorMinor).format()}",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary
            )
            Text(
                "For an 80% chance put in ${Money(o.monthly80).format()} a month. You put in ${Money(goal.monthlyMinor).format()}.",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary
            )
        }
    }
}
