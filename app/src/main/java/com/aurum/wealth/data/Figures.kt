package com.aurum.wealth.data

import android.content.Context
import com.aurum.wealth.engine.Advisor
import com.aurum.wealth.engine.Allocation
import com.aurum.wealth.engine.CycleTarget
import com.aurum.wealth.engine.Market
import com.aurum.wealth.engine.PersonalInflation
import com.aurum.wealth.engine.PersonalInflationCalc
import com.aurum.wealth.engine.Pot
import com.aurum.wealth.engine.Profile

private const val DAY = 24L * 60 * 60 * 1000

data class Figures(
    val spending: Long,
    val recentIncome: Long,
    val monthlyIncome: Long,
    val personal: PersonalInflation?,
    val planningRate: Double,
    val emergencyHeld: Long,
    val emergencyTarget: Long,
    val emergencyMonths: Int,
    val mix: List<Allocation>,
    val target: CycleTarget?
)

fun profile(context: Context): Profile {
    val p = context.getSharedPreferences("aurum_setaside", Context.MODE_PRIVATE)
    val horizon = p.getInt("horizon", -1)
    val fall = p.getInt("fall", -1)
    return if (horizon < 0 || fall < 0) Profile.Conservative else Advisor.profile(horizon, fall)
}

/** One calculation shared by the screen and the background cycle, so they can never disagree. */
fun figures(
    entries: List<LedgerEntry>, moves: List<Move>, inputs: PlanInputs, market: Market,
    profile: Profile, readyMinor: Long, now: Long = System.currentTimeMillis()
): Figures {
    val real = entries.filter { it.source != "sample" && it.category !in Pot.notIncome }
    val recent = real.filter { it.timestamp >= now - 90 * DAY }
    val months = recent.minOfOrNull { it.timestamp }?.let { ((now - it) / (30 * DAY) + 1).coerceIn(1L, 3L) } ?: 1L
    val spend = recent.filter { it.amountMinor < 0 }.groupBy { it.category }
        .mapValues { (_, list) -> -list.sumOf { it.amountMinor } }
    val spending = spend.values.sum()
    val incomes = recent.filter { it.amountMinor > 0 }
    val income = incomes.sumOf { it.amountMinor }
    val byMonth = incomes.groupBy { (now - it.timestamp) / (30 * DAY) }.values.map { l -> l.sumOf { it.amountMinor } }

    val personal = PersonalInflationCalc.compute(spend, inputs.categoryRates)
    val national = inputs.assumptions.inflation
    val planning = if (personal != null && personal.coverage >= 0.5) maxOf(national, personal.rate) else national

    val cashIds = setOf("mmf", "tbill91", "tbill182", "tbill364")
    val held = moves.filter { it.instrumentId in cashIds && it.waitingFor == null }.sumOf { it.amountMinor }
    val emergencyMonths = Advisor.emergencyMonths(byMonth)
    val emergencyTarget = emergencyMonths * (spending / months)
    val mix = Advisor.mix(profile, market, inputs.assumptions, planning, maxOf(readyMinor, 1_000_000L))
    val waiting = moves.filter { it.waitingFor != null && it.waitingFor != "pot" }
        .groupBy { it.waitingFor!! }.mapValues { (_, l) -> l.sumOf { it.amountMinor } }
    // Money already awaiting investment is counted as if it has reached the safety net.
    val target = Advisor.nextTarget(held + readyMinor, emergencyTarget, waiting, mix, market)

    return Figures(spending, income, income / months, personal, planning, held, emergencyTarget, emergencyMonths, mix, target)
}
