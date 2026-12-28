package com.aurum.wealth.engine

import kotlin.math.roundToLong

/** The set-aside rules: reserve a share of each new receipt, protect it, invest it in batches. */
object Pot {
    const val CYCLE_MILLIS = 30L * 24 * 60 * 60 * 1000
    /** Money under these categories is not income, so nothing is set aside from it. */
    val notIncome = setOf("Transfer", "Loan", "Refund")

    fun share(incomeMinor: Long, rate: Double): Long = (incomeMinor * rate).roundToLong()

    /** A cycle closes when it covers the next purchase, or after 30 days. Without a target, time alone. */
    fun isReady(openMinor: Long, startedAt: Long, now: Long, targetMinor: Long?): Boolean =
        openMinor > 0 && ((targetMinor != null && openMinor >= targetMinor) || now - startedAt >= CYCLE_MILLIS)

    /** What the balance should not go below: reserved money not yet parked elsewhere, plus tax. */
    fun floor(reservedMinor: Long, parkedMinor: Long, taxMinor: Long): Long =
        (reservedMinor - parkedMinor).coerceAtLeast(0) + taxMinor

    fun shortfall(floorMinor: Long, balanceMinor: Long?): Long =
        if (balanceMinor == null) 0 else (floorMinor - balanceMinor).coerceAtLeast(0)
}
