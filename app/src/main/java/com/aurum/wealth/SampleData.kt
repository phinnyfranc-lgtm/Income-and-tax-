package com.aurum.wealth

object SampleData {
    val netWorthTrend: List<Long> = listOf(
        4_120_000L, 4_185_000L, 4_160_000L, 4_240_000L, 4_310_000L, 4_290_000L,
        4_405_000L, 4_480_000L, 4_560_000L, 4_610_000L, 4_690_000L, 4_760_000L
    ).map { it * 100 }

    val monthlySurplus = Money(185_000L * 100)
    const val realChangeSinceJanuary = "+2.1%"
    const val nextDue = "School fees, 3 Jan"
    val nextDueAmount = Money(65_000L * 100)
    const val awaitingReview = "7 transactions"
    const val goalAtRisk = "House deposit"
    const val goalStatus = "Watch"
}