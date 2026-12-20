package com.aurum.wealth

import java.util.Locale
import kotlin.math.abs

data class Money(val minor: Long, val currency: String = "KES") {
    fun format(): String {
        val sign = if (minor < 0) "\u2212" else ""
        val major = abs(minor) / 100
        return "$sign$currency ${String.format(Locale.US, "%,d", major)}"
    }
}