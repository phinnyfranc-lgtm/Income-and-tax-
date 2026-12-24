package com.aurum.wealth.engine

import kotlin.math.roundToLong

enum class TaxHead(val label: String) {
    Employment("Employment pay"), Business("Business income"), BusinessExpense("Business expense"),
    Rental("Residential rent"), Interest("Interest"), Dividend("Dividends"),
    Trading("Trading income"), NotTaxable("Not taxable")
}

data class TaxItem(val head: TaxHead, val amountMinor: Long, val hasInvoice: Boolean)

data class TaxEstimate(
    val totals: Map<TaxHead, Long>,
    val deductibleExpensesMinor: Long,
    val unsupportedExpensesMinor: Long,
    val businessProfitMinor: Long,
    val businessTaxMinor: Long,
    val rentalTaxMinor: Long,
    val rentalNote: String?,
    val totalMinor: Long
)

/** Resident individual rules as understood for 2026. Verify against KRA before filing. */
object Tax {
    private const val K = 100L
    private val bands = listOf( // annual width to rate
        288_000 * K to 0.10, 100_000 * K to 0.25, 5_612_000 * K to 0.30,
        3_600_000 * K to 0.325, Long.MAX_VALUE to 0.35
    )
    private const val PERSONAL_RELIEF = 28_800 * K
    private const val MRI_RATE = 0.075
    private const val MRI_MIN = 288_000 * K
    private const val MRI_MAX = 15_000_000 * K

    fun onIncome(taxableMinor: Long): Long {
        var left = taxableMinor.coerceAtLeast(0)
        var tax = 0.0
        for ((width, rate) in bands) {
            val slice = minOf(left, width)
            tax += slice * rate
            left -= slice
            if (left <= 0) break
        }
        return (tax.roundToLong() - PERSONAL_RELIEF).coerceAtLeast(0)
    }

    /** Amounts are positive. [employmentTaxableMinor] is the year's taxable pay already under PAYE. */
    fun estimate(items: List<TaxItem>, employmentTaxableMinor: Long): TaxEstimate {
        val totals = items.groupBy { it.head }.mapValues { (_, v) -> v.sumOf { it.amountMinor } }
        val expenses = items.filter { it.head == TaxHead.BusinessExpense }
        val deductible = expenses.filter { it.hasInvoice }.sumOf { it.amountMinor }
        val unsupported = expenses.filter { !it.hasInvoice }.sumOf { it.amountMinor }
        val profit = ((totals[TaxHead.Business] ?: 0L) - deductible).coerceAtLeast(0)
        val businessTax = onIncome(employmentTaxableMinor + profit) - onIncome(employmentTaxableMinor)
        val rent = totals[TaxHead.Rental] ?: 0L
        var rentalTax = 0L
        var note: String? = null
        if (rent > 0) {
            if (rent in MRI_MIN..MRI_MAX) rentalTax = (rent * MRI_RATE).roundToLong()
            else note = "Rent is outside the KES 288,000 to 15 million monthly-rental-income range, so it is not estimated here. Review it."
        }
        return TaxEstimate(totals, deductible, unsupported, profit, businessTax, rentalTax, note, businessTax + rentalTax)
    }
}
