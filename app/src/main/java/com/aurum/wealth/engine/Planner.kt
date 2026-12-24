package com.aurum.wealth.engine

import kotlin.math.pow
import kotlin.math.roundToLong

enum class Bucket(val label: String) { Liquidity("Liquidity"), Near("Near"), Middle("Middle"), LongTerm("Long term") }
enum class Verdict { Pass, Thin, Fail }
enum class Status { OnCourse, Watch, Behind }

data class Instrument(
    val id: String,
    val name: String,
    val minMonths: Int,
    val grossYield: Double,
    val taxRate: Double,
    val netQuoted: Boolean = false,
    val isAssumption: Boolean = false,
    val note: String = ""
) {
    /** Annual return you keep: quoted yield after tax, unless the quote is already after tax. */
    val netNominal: Double get() = if (netQuoted) grossYield else grossYield * (1 - taxRate)
}

data class Assumptions(val inflation: Double, val margin: Double, val instruments: List<Instrument>)

data class GoalInput(
    val monthsLeft: Int,
    val costTodayMinor: Long,
    val goalInflation: Double?,
    val savedMinor: Long,
    val monthlyMinor: Long
)

data class GoalPlan(
    val bucket: Bucket,
    val futureCostMinor: Long,
    val instrument: Instrument?,
    val netReal: Double,
    val verdict: Verdict,
    val requiredMonthlyMinor: Long,
    val projectedMinor: Long,
    val fundedPct: Int,
    val status: Status
)

object Defaults {
    const val INFLATION = 0.076 // KNBS annual inflation, November 2026
    const val MARGIN = 0.02

    val instruments = listOf(
        Instrument("mmf", "Money-market fund", 0, 0.105, 0.0, netQuoted = true,
            note = "Top published yield was about 10.5% in early December 2026. Your fund may pay less, and you should confirm whether its quoted yield is after tax and fees."),
        Instrument("tbill91", "91-day Treasury bill", 0, 0.087493, 0.15,
            note = "CBK auction of 17 December 2026. Tax shown is the usual 15% on interest; confirm for you."),
        Instrument("tbill182", "182-day Treasury bill", 6, 0.088048, 0.15, note = "CBK auction of 17 December 2026."),
        Instrument("tbill364", "364-day Treasury bill", 12, 0.089987, 0.15, note = "CBK auction of 17 December 2026."),
        Instrument("tbond", "Treasury bond", 36, 0.13, 0.15, isAssumption = true,
            note = "Recent auctions averaged roughly 11 to 14% depending on the bond. Set the one you plan to buy. Tax rate varies by tenor, so verify."),
        Instrument("infra", "Infrastructure bond (tax-exempt)", 36, 0.0, 0.0, isAssumption = true,
            note = "Not counted until you enter a yield. Set it when the Treasury issues one."),
        Instrument("equity", "Listed equities (NSE)", 84, 0.13, 0.0, netQuoted = true, isAssumption = true,
            note = "A long-run planning assumption after tax, not a forecast. Prices can fall for years.")
    )
}

object Planner {
    fun realReturn(netNominal: Double, inflation: Double) = (1 + netNominal) / (1 + inflation) - 1

    fun verdict(real: Double, margin: Double) = when {
        real >= margin -> Verdict.Pass
        real > 0 -> Verdict.Thin
        else -> Verdict.Fail
    }

    fun bucketFor(months: Int) = when {
        months < 12 -> Bucket.Liquidity
        months < 36 -> Bucket.Near
        months < 84 -> Bucket.Middle
        else -> Bucket.LongTerm
    }

    private fun monthly(annual: Double) = (1 + annual).pow(1.0 / 12) - 1

    fun futureCost(todayMinor: Long, inflation: Double, months: Int): Long =
        (todayMinor * (1 + inflation).pow(months / 12.0)).roundToLong()

    fun projected(savedMinor: Long, monthlyMinor: Long, annualNet: Double, months: Int): Long {
        val i = monthly(annualNet)
        val growth = (1 + i).pow(months)
        val annuity = if (i == 0.0) months.toDouble() else (growth - 1) / i
        return (savedMinor * growth + monthlyMinor * annuity).roundToLong()
    }

    fun requiredMonthly(targetMinor: Long, savedMinor: Long, annualNet: Double, months: Int): Long {
        if (months <= 0) return (targetMinor - savedMinor).coerceAtLeast(0)
        val i = monthly(annualNet)
        val growth = (1 + i).pow(months)
        val gap = targetMinor - savedMinor * growth
        if (gap <= 0) return 0
        val annuity = if (i == 0.0) months.toDouble() else (growth - 1) / i
        return (gap / annuity).roundToLong()
    }

    fun plan(goal: GoalInput, a: Assumptions): GoalPlan {
        val months = goal.monthsLeft.coerceAtLeast(0)
        val goalInflation = goal.goalInflation ?: a.inflation
        val future = futureCost(goal.costTodayMinor, goalInflation, months)
        val best = a.instruments.filter { it.grossYield > 0 && it.minMonths <= months }.maxByOrNull { it.netNominal }
        val net = best?.netNominal ?: 0.0
        val real = realReturn(net, goalInflation)
        val projected = projected(goal.savedMinor, goal.monthlyMinor, net, months)
        val funded = if (future <= 0) 100 else (projected * 100 / future).toInt()
        return GoalPlan(
            bucket = bucketFor(months), futureCostMinor = future, instrument = best,
            netReal = real, verdict = verdict(real, a.margin),
            requiredMonthlyMinor = requiredMonthly(future, goal.savedMinor, net, months),
            projectedMinor = projected, fundedPct = funded,
            status = when { funded >= 100 -> Status.OnCourse; funded >= 80 -> Status.Watch; else -> Status.Behind }
        )
    }
}
