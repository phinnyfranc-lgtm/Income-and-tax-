package com.aurum.wealth.engine

data class InflationLine(val category: String, val weight: Double, val rate: Double)
data class PersonalInflation(val rate: Double, val coverage: Double, val lines: List<InflationLine>)

object PersonalInflationCalc {
    /**
     * Weights each category's price rise by how much you spend on it. Categories with no published
     * rate are left out, and [PersonalInflation.coverage] says how much of your spending was usable.
     */
    fun compute(spend: Map<String, Long>, rates: Map<String, Double>): PersonalInflation? {
        val total = spend.values.sum()
        val used = spend.filter { it.key in rates && it.value > 0 }
        val usedTotal = used.values.sum()
        if (total <= 0 || usedTotal <= 0) return null
        val lines = used.map { (c, v) -> InflationLine(c, v.toDouble() / usedTotal, rates.getValue(c)) }
            .sortedByDescending { it.weight }
        return PersonalInflation(lines.sumOf { it.weight * it.rate }, usedTotal.toDouble() / total, lines)
    }
}
