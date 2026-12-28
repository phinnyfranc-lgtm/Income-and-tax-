package com.aurum.wealth.engine

import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt
import kotlin.math.roundToLong

enum class Profile(val label: String, val cash: Double, val income: Double, val govt: Double, val sacco: Double, val shares: Double) {
    Conservative("Conservative", 0.30, 0.40, 0.30, 0.0, 0.0),
    Balanced("Balanced", 0.15, 0.25, 0.20, 0.10, 0.30),
    Growth("Growth", 0.10, 0.15, 0.15, 0.10, 0.50)
}

data class Market(
    val mmf: List<Fund> = emptyList(), val usd: List<Fund> = emptyList(),
    val fixed: List<Fund> = emptyList(), val saccos: List<Fund> = emptyList(),
    val shares: List<Share> = emptyList()
)

data class Order(
    val instrumentId: String, val product: String, val amountMinor: Long,
    val why: String, val waitingFor: String? = null
)

data class CycleTarget(val amountMinor: Long, val purpose: String)

data class Allocation(val id: String, val name: String, val weight: Double, val net: Double, val volatility: Double)

/** The advisor's routine: safety first, then spread by risk profile across what beats inflation. */
object Advisor {
    private const val SHARE_MINIMUM = 500_000L // KES 5,000, below this fees eat too much
    private const val BROKER_FEE = 0.02

    /** horizon: 0 under 2 years, 1 two to five, 2 longer. fall: 0 would sell, 1 would wait, 2 would buy more. */
    fun profile(horizon: Int, fall: Int): Profile = when {
        horizon == 0 -> Profile.Conservative
        horizon + fall <= 1 -> Profile.Conservative
        horizon + fall == 2 -> Profile.Balanced
        else -> Profile.Growth
    }

    fun suggestedRate(incomeMinor: Long, spendingMinor: Long): Int {
        if (incomeMinor <= 0) return 10
        val spare = (incomeMinor - spendingMinor).toDouble() / incomeMinor
        return ((spare * 0.75 * 100 / 5).roundToInt() * 5).coerceIn(5, 30)
    }

    /** Six months of spending when income swings, three when it is steady. */
    fun emergencyMonths(monthlyIncome: List<Long>): Int {
        if (monthlyIncome.size < 2) return 3
        val average = monthlyIncome.average()
        if (average <= 0) return 6
        return if ((monthlyIncome.max() - monthlyIncome.min()) / average > 0.4) 6 else 3
    }

    /** Highest after-tax yield you can actually join, ignoring suspiciously high outliers. */
    fun best(funds: List<Fund>, amountMinor: Long): Fund? {
        if (funds.isEmpty()) return null
        val median = funds.map { it.gross }.sorted()[funds.size / 2]
        return funds.filter { (it.minimumKes ?: 0) * 100 <= maxOf(amountMinor, 100_000L) && it.gross <= median + 0.03 }
            .maxByOrNull { it.net }
    }

    /** When none can be joined with this amount, the one with the lowest minimum. */
    private fun easiest(funds: List<Fund>) = funds.minByOrNull { it.minimumKes ?: 0 }

    private fun government(a: Assumptions) = a.instruments
        .filter { (it.id == "tbond" || it.id == "infra") && it.grossYield > 0 }.maxByOrNull { it.netNominal }

    private fun equity(a: Assumptions) = a.instruments.firstOrNull { it.id == "equity" }

    /** The target mix, with anything that loses to inflation moved into the best safe option. */
    fun mix(profile: Profile, m: Market, a: Assumptions, inflation: Double, amountMinor: Long): List<Allocation> {
        val list = mutableListOf<Allocation>()
        (best(m.mmf, amountMinor) ?: easiest(m.mmf))?.let { list += Allocation("mmf", it.name, profile.cash, it.net, 0.01) }
        best(m.fixed, amountMinor)?.let { list += Allocation("fif", it.name, profile.income, it.net, 0.05) }
        government(a)?.let { list += Allocation(it.id, it.name, profile.govt, it.netNominal, 0.03) }
        m.saccos.firstOrNull()?.let { list += Allocation("sacco", "${it.name} SACCO", profile.sacco, it.net, 0.02) }
        if (Research.shortlist(m.shares).isNotEmpty()) equity(a)?.let {
            list += Allocation("shares", "NSE shares", profile.shares, it.netNominal, 0.18)
        }
        if (list.isEmpty()) return list
        val safe = list.filter { it.id != "shares" && it.net > inflation }.maxByOrNull { it.net }
            ?: list.filter { it.id != "shares" }.maxByOrNull { it.net } ?: list.first()
        val kept = list.filter { it.id == safe.id || (it.net > inflation && it.weight > 0) }
        val spare = 1.0 - kept.sumOf { it.weight }
        return kept.map { if (it.id == safe.id) it.copy(weight = it.weight + spare) else it }.filter { it.weight > 0.001 }
    }

    private fun pct(v: Double) = String.format(Locale.US, "%.1f%%", v * 100)

    private fun why(net: Double, inflation: Double) =
        "${pct(net)} after tax, ${String.format(Locale.US, "%+.1f", ((1 + net) / (1 + inflation) - 1) * 100)}% over inflation"

    /**
     * How much the open cycle needs before the next real purchase can happen: the safety net first,
     * then whichever of shares or a bond is closest. Null means nothing needs a set amount.
     */
    fun nextTarget(
        emergencyHeld: Long, emergencyTarget: Long, waiting: Map<String, Long>,
        mix: List<Allocation>, m: Market
    ): CycleTarget? {
        val gap = emergencyTarget - emergencyHeld
        if (gap > 0) {
            val minimum = (best(m.mmf, gap)?.minimumKes ?: 0) * 100
            return CycleTarget(maxOf(gap, minimum), "fill your safety net")
        }
        return mix.mapNotNull { part ->
            val needed: Long
            val purpose: String
            when (part.id) {
                "tbond", "infra" -> {
                    needed = SetAside.BOND_MINIMUM
                    purpose = "buy a ${part.name}"
                }
                "shares" -> {
                    val picks = Research.shortlist(m.shares)
                    if (picks.isEmpty()) return@mapNotNull null
                    val oneOfEach = (picks.size * picks.maxOf { it.share.price } * 100 * (1 + BROKER_FEE)).roundToLong()
                    needed = maxOf(SHARE_MINIMUM, oneOfEach)
                    purpose = "buy your shortlisted shares"
                }
                else -> return@mapNotNull null
            }
            if (part.weight <= 0) return@mapNotNull null
            // Money already waiting for this purchase counts towards it.
            val short = needed - (waiting[part.id] ?: 0L).coerceAtLeast(0) % needed
            CycleTarget(kotlin.math.ceil(short / part.weight).toLong(), purpose)
        }.minByOrNull { it.amountMinor }
    }

    fun orders(
        amountMinor: Long, emergencyHeld: Long, emergencyTarget: Long,
        profile: Profile, m: Market, a: Assumptions, inflation: Double,
        broker: String = "", brokerFee: Double = BROKER_FEE
    ): List<Order> {
        if (amountMinor <= 0) return emptyList()
        val cash = best(m.mmf, amountMinor) ?: easiest(m.mmf) ?: return emptyList()
        val tooSmall = (cash.minimumKes ?: 0) * 100 > maxOf(amountMinor, 100_000L)
        val note = if (tooSmall) " Its minimum to open is KES ${String.format(Locale.US, "%,d", cash.minimumKes)}." else ""
        val out = mutableListOf<Order>()
        val emergency = minOf((emergencyTarget - emergencyHeld).coerceAtLeast(0), amountMinor)
        if (emergency > 0) out += Order("mmf", cash.name, emergency, "Emergency fund first. ${why(cash.net, inflation)}$note")
        val rest = amountMinor - emergency
        if (rest <= 0) return out
        val mix = mix(profile, m, a, inflation, rest)
        var left = rest
        mix.forEachIndexed { index, part ->
            val amount = if (index == mix.lastIndex) left else (rest * part.weight).roundToLong()
            left -= amount
            if (amount <= 0) return@forEachIndexed
            when (part.id) {
                "tbond", "infra" -> out += if (amount < SetAside.BOND_MINIMUM)
                    Order("mmf", cash.name, amount, "Held until KES 50,000 builds up for a ${part.name}", part.id)
                else Order(part.id, part.name, amount, why(part.net, inflation))

                "shares" -> {
                    val picks = Research.shortlist(m.shares)
                    var spent = 0L
                    if (amount >= SHARE_MINIMUM) {
                        val each = amount / picks.size
                        for (p in picks) {
                            val quantity = floor(each * (1 - brokerFee) / (p.share.price * 100)).toLong()
                            if (quantity < 1) continue
                            val cost = (quantity * p.share.price * 100 * (1 + brokerFee)).roundToLong()
                            spent += cost
                            out += Order("shares", "${p.share.code} x $quantity", cost,
                                "${p.share.name} at KES ${p.share.price}. P/E ${String.format(Locale.US, "%.1f", p.share.pe)}, dividend ${pct(p.share.dividendYield)}. Includes ${pct(brokerFee)} fees.${if (broker.isBlank()) "" else " Buy through $broker."}")
                        }
                    }
                    if (amount - spent > 0) out += Order("mmf", cash.name, amount - spent, "Held for your next share purchase", "shares")
                }

                else -> out += Order(part.id, part.name, amount, why(part.net, inflation))
            }
        }
        return out
    }
}
