package com.aurum.wealth.engine

import kotlin.math.roundToLong

object SetAside {
    const val BOND_MINIMUM = 5_000_000L // KES 50,000, the smallest Treasury bill or bond purchase

    fun owed(incomeMinor: Long, fraction: Double, movedMinor: Long): Long =
        ((incomeMinor * fraction).roundToLong() - movedMinor).coerceAtLeast(0)
}
