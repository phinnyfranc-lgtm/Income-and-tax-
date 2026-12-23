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
import com.aurum.wealth.engine.Assumptions
import com.aurum.wealth.engine.GoalInput
import com.aurum.wealth.engine.Planner
import com.aurum.wealth.engine.Status
import com.aurum.wealth.engine.Verdict
import com.aurum.wealth.ui.theme.Gold
import com.aurum.wealth.ui.theme.Ink
import com.aurum.wealth.ui.theme.Ivory
import com.aurum.wealth.ui.theme.Signal
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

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
    var assumptions by remember { mutableStateOf(PlanSettings.load(context)) }
    val goals by remember { db.goals().observeAll() }.collectAsState(initial = emptyList())
    var editing by remember { mutableStateOf<Goal?>(null) }
    var adding by remember { mutableStateOf(false) }
    var showAssumptions by remember { mutableStateOf(false) }
    var openNote by remember { mutableStateOf<String?>(null) }
    val today = remember { LocalDate.now().withDayOfMonth(1) }

    val shortTermBest = assumptions.instruments.filter { it.grossYield > 0 && it.minMonths < 12 }.maxByOrNull { it.netNominal }
    val shortTermReal = shortTermBest?.let { Planner.realReturn(it.netNominal, assumptions.inflation) }

    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 24.dp)) {
        item {
            Spacer(Modifier.height(40.dp))
            Text("INFLATION", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
            Spacer(Modifier.height(8.dp))
            Text(pct(assumptions.inflation), style = MaterialTheme.typography.displayMedium, color = Ivory.Primary)
            Text(
                "Your hurdle: inflation plus ${String.format(Locale.US, "%.1f", assumptions.margin * 100)} points",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary
            )
            Text(
                "ASSUMPTIONS", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                modifier = Modifier.clickable { showAssumptions = true }.padding(vertical = 16.dp)
            )
            Spacer(Modifier.height(12.dp))
            Text("WHAT MONEY EARNS AFTER TAX, ABOVE INFLATION", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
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
                Spacer(Modifier.height(4.dp))
                Text(
                    if (notSet) "Enter a yield under Assumptions" else
                        "${verdictWord(verdict)}  ·  keep ${pct(inst.netNominal)} a year" + if (inst.isAssumption) "  ·  assumption" else "",
                    style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
                )
                if (openNote == inst.id) {
                    Spacer(Modifier.height(6.dp))
                    Text(inst.note, style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary)
                }
            }
        }
        item {
            if (shortTermBest != null && shortTermReal != null &&
                Planner.verdict(shortTermReal, assumptions.margin) != Verdict.Pass
            ) {
                Spacer(Modifier.height(16.dp))
                Text(
                    "No short-term option beats inflation by your margin right now. The best, ${shortTermBest.name}, earns ${pct(shortTermReal, signed = true)} after tax and inflation.",
                    style = MaterialTheme.typography.bodyMedium, color = Signal.Watch
                )
            }
            Spacer(Modifier.height(36.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("GOALS", style = MaterialTheme.typography.labelSmall, color = Ivory.Secondary)
                Text(
                    "+ ADD GOAL", style = MaterialTheme.typography.labelSmall, color = Gold.Main,
                    modifier = Modifier.clickable { adding = true }
                )
            }
            Spacer(Modifier.height(8.dp))
            if (goals.isEmpty()) {
                Text(
                    "Add a future expense, such as school fees or a deposit, to see what it will cost and what you need to save.",
                    style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
                )
            }
        }
        items(goals, key = { it.id }) { goal -> GoalCard(goal, assumptions, today) { editing = goal } }
        item {
            Spacer(Modifier.height(24.dp))
            Text(
                "Estimates from the assumptions above, not investment or tax advice. Past yields do not guarantee future returns.",
                style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
            )
            Spacer(Modifier.height(24.dp))
        }
    }

    if (adding) GoalDialog(null) { adding = false }
    editing?.let { GoalDialog(it) { editing = null } }
    if (showAssumptions) AssumptionsDialog(assumptions) { saved ->
        showAssumptions = false
        if (saved) assumptions = PlanSettings.load(context)
    }
}

private val monthFormat: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.getDefault())

@Composable
private fun GoalCard(goal: Goal, assumptions: Assumptions, today: LocalDate, onClick: () -> Unit) {
    val target = LocalDate.ofEpochDay(goal.targetEpochDay).withDayOfMonth(1)
    val months = ChronoUnit.MONTHS.between(today, target).toInt()
    val plan = remember(goal, assumptions) {
        Planner.plan(GoalInput(months, goal.costTodayMinor, goal.goalInflation, goal.savedMinor, goal.monthlyMinor), assumptions)
    }
    val statusColor = when (plan.status) {
        Status.OnCourse -> Signal.Positive
        Status.Watch -> Signal.Watch
        Status.Behind -> Signal.Negative
    }
    val statusWord = when (plan.status) {
        Status.OnCourse -> "On course"
        Status.Watch -> "Watch"
        Status.Behind -> "Behind"
    }
    HorizontalDivider(color = Ink.Hairline, thickness = 0.5.dp)
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 18.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(goal.name, style = MaterialTheme.typography.headlineSmall, color = Ivory.Primary)
            Text(statusWord, style = MaterialTheme.typography.bodyLarge, color = statusColor)
        }
        Text(
            "${target.format(monthFormat)}  ·  ${plan.bucket.label}",
            style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary
        )
        Spacer(Modifier.height(10.dp))
        Text(
            "${Money(goal.costTodayMinor).format()} today becomes ${Money(plan.futureCostMinor).format()}",
            style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary
        )
        Text(
            plan.instrument?.let { "Best fit: ${it.name}, ${pct(plan.netReal, signed = true)} above inflation (${verdictWord(plan.verdict).lowercase()})" }
                ?: "No instrument suits this horizon",
            style = MaterialTheme.typography.bodyMedium, color = verdictColor(plan.verdict)
        )
        Text(
            "Needs ${Money(plan.requiredMonthlyMinor).format()} a month  ·  you put in ${Money(goal.monthlyMinor).format()}",
            style = MaterialTheme.typography.bodyMedium, color = Ivory.Secondary
        )
        Spacer(Modifier.height(10.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline)) {
            Box(
                Modifier.fillMaxWidth(plan.fundedPct.coerceIn(0, 100) / 100f).height(1.dp)
                    .background(if (plan.status == Status.OnCourse) Gold.Main else Ivory.Tertiary)
            )
        }
        Text("${plan.fundedPct}% of the future cost funded at this pace", style = MaterialTheme.typography.bodyMedium, color = Ivory.Tertiary)
    }
}