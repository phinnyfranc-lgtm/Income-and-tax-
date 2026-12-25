package com.aurum.wealth.engine

import kotlin.math.pow
import kotlin.math.roundToLong
import kotlin.math.sqrt
import kotlin.random.Random

data class SimResult(
    val chance: Double,          // share of paths that reach the future cost
    val beatsInflation: Double,  // share of paths that end above what inflation alone requires
    val poorMinor: Long,         // 1 in 10 paths end below this
    val medianMinor: Long
)

/** Month-by-month simulation: inflation drifts back toward a long-run level, returns vary by instrument. */
object MonteCarlo {
    const val LONG_RUN_INFLATION = 0.05 // midpoint of the central bank target

    fun risk(id: String): Pair<Double, Double> = when (id) { // yearly volatility, inflation pass-through
        "mmf" -> 0.01 to 0.5
        "tbill91", "tbill182", "tbill364" -> 0.008 to 0.5
        "tbond", "infra" -> 0.03 to 0.0
        "equity" -> 0.18 to 0.3
        else -> 0.05 to 0.0
    }

    private fun gaussian(r: Random): Double {
        var u: Double; var v: Double; var s: Double
        do { u = r.nextDouble() * 2 - 1; v = r.nextDouble() * 2 - 1; s = u * u + v * v } while (s >= 1 || s == 0.0)
        return u * sqrt(-2 * kotlin.math.ln(s) / s)
    }

    fun run(goal: GoalInput, instrument: Instrument, inflationNow: Double, paths: Int = 3000, seed: Long = 42,
            riskOverride: Pair<Double, Double>? = null): SimResult {
        val months = goal.monthsLeft.coerceAtLeast(0)
        val premium = (goal.goalInflation ?: inflationNow) - inflationNow
        val (vol, beta) = riskOverride ?: risk(instrument.id)
        val random = Random(seed)
        val finals = LongArray(paths)
        var reached = 0
        var beat = 0
        val step = 1.0 / 12
        for (p in 0 until paths) {
            var inflation = inflationNow
            var costIndex = 1.0
            var wealth = goal.savedMinor.toDouble()
            var inflationOnly = wealth
            repeat(months) {
                inflation += 0.5 * (LONG_RUN_INFLATION - inflation) * step + 0.015 * sqrt(step) * gaussian(random)
                val priceStep = (1 + inflation.coerceAtLeast(-0.05)).pow(step)
                costIndex *= (1 + (inflation + premium).coerceAtLeast(-0.05)).pow(step)
                val yearly = (instrument.netNominal + beta * (inflation - inflationNow)).coerceAtLeast(0.0)
                val monthReturn = (1 + yearly).pow(step) - 1 + vol * sqrt(step) * gaussian(random)
                wealth = wealth * (1 + monthReturn) + goal.monthlyMinor
                inflationOnly = inflationOnly * priceStep + goal.monthlyMinor
            }
            if (wealth >= goal.costTodayMinor * costIndex) reached++
            if (wealth > inflationOnly) beat++
            finals[p] = wealth.roundToLong()
        }
        finals.sort()
        return SimResult(reached.toDouble() / paths, beat.toDouble() / paths, finals[paths / 10], finals[paths / 2])
    }

    /** Smallest monthly amount that reaches the goal in [confidence] of paths. */
    fun monthlyForConfidence(goal: GoalInput, instrument: Instrument, inflationNow: Double, confidence: Double = 0.8): Long {
        if (goal.monthsLeft <= 0) return (goal.costTodayMinor - goal.savedMinor).coerceAtLeast(0)
        fun chance(m: Long) = run(goal.copy(monthlyMinor = m), instrument, inflationNow, paths = 800).chance
        if (chance(0) >= confidence) return 0
        var low = 0L
        var high = (goal.costTodayMinor / goal.monthsLeft).coerceAtLeast(100_00L)
        var guard = 0
        while (chance(high) < confidence && guard++ < 20) high *= 2
        repeat(14) {
            val mid = (low + high) / 2
            if (chance(mid) >= confidence) high = mid else low = mid
        }
        return high
    }
}
