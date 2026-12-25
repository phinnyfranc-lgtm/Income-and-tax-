package com.aurum.wealth.engine

import kotlin.math.roundToLong

enum class Style(val label: String, val liquid: Double, val medium: Double, val long: Double) {
    Cautious("Cautious", 0.4, 0.6, 0.0),
    Balanced("Balanced", 0.2, 0.5, 0.3),
    Growth("Growth", 0.1, 0.3, 0.6)
}

data class Slice(
    val instrumentId: String,
    val name: String,
    val amountMinor: Long,
    val why: String,
    val waitingFor: String? = null
)

data class Picks(val liquid: Instrument?, val medium: Instrument?, val long: Instrument?)

/** Decides where a sum you are setting aside should go. No goals or forms needed. */
object SetAside {
    const val BOND_MINIMUM = 5_000_000L // KES 50,000, the smallest Treasury bill or bond purchase

    fun owed(incomeMinor: Long, fraction: Double, movedMinor: Long): Long =
        ((incomeMinor * fraction).roundToLong() - movedMinor).coerceAtLeast(0)

    fun picks(a: Assumptions, inflation: Double): Picks {
        val usable = a.instruments.filter { it.grossYield > 0 }
        fun passes(i: Instrument) = Planner.realReturn(i.netNominal, inflation) >= a.margin
        return Picks(
            usable.filter { it.minMonths < 12 }.maxByOrNull { it.netNominal },
            usable.filter { it.minMonths in 12..83 && passes(it) }.maxByOrNull { it.netNominal },
            usable.filter { it.minMonths >= 84 && passes(it) }.maxByOrNull { it.netNominal }
        )
    }

    /** Weight of each pick for a style, with a share that has no passing instrument moved to a safer one. */
    fun weights(style: Style, p: Picks): List<Pair<Instrument, Double>> {
        val liquid = p.liquid ?: return emptyList()
        var safe = style.liquid
        var medium = style.medium
        var long = style.long
        if (p.long == null) { medium += long; long = 0.0 }
        if (p.medium == null) { safe += medium; medium = 0.0 }
        return listOfNotNull(
            liquid to safe,
            p.medium?.let { it to medium },
            p.long?.let { it to long }
        ).filter { it.second > 0 }
    }

    fun allocate(
        amountMinor: Long, emergencyHeldMinor: Long, emergencyTargetMinor: Long,
        style: Style, a: Assumptions, inflation: Double
    ): List<Slice> {
        if (amountMinor <= 0) return emptyList()
        val p = picks(a, inflation)
        val liquid = p.liquid ?: return emptyList()
        fun real(i: Instrument) = String.format(java.util.Locale.US, "%+.1f%% after tax and inflation", Planner.realReturn(i.netNominal, inflation) * 100)
        val slices = mutableListOf<Slice>()
        val emergency = minOf((emergencyTargetMinor - emergencyHeldMinor).coerceAtLeast(0), amountMinor)
        if (emergency > 0) slices += Slice(liquid.id, liquid.name, emergency, "Emergency fund first. ${real(liquid)}")
        val rest = amountMinor - emergency
        if (rest <= 0) return slices
        val parts = weights(style, p)
        var left = rest
        parts.forEachIndexed { index, (instrument, weight) ->
            val amount = if (index == parts.lastIndex) left else (rest * weight).roundToLong()
            left -= amount
            val needsMinimum = instrument.id.startsWith("tbill") || instrument.id == "tbond" || instrument.id == "infra"
            slices += if (needsMinimum && amount < BOND_MINIMUM) {
                Slice(liquid.id, liquid.name, amount, "Held here until KES 50,000 builds up for: ${instrument.name}, ${real(instrument)}", instrument.id)
            } else {
                Slice(instrument.id, instrument.name, amount, real(instrument))
            }
        }
        return slices.filter { it.amountMinor > 0 }
    }
}
