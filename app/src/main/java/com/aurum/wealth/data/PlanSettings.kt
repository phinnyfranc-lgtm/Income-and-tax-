package com.aurum.wealth.data

import android.content.Context
import com.aurum.wealth.engine.Assumptions
import com.aurum.wealth.engine.Defaults

data class PlanInputs(
    val assumptions: Assumptions,
    val inflationSource: String,
    val categoryRates: Map<String, Double>,
    val overridden: Set<String>
)

/** Rates are automatic. Anything you type under Assumptions overrides them until you clear it. */
object PlanSettings {
    // A new file name, so values saved by the previous version do not freeze the automatic rates.
    private fun prefs(context: Context) = context.getSharedPreferences("aurum_overrides", Context.MODE_PRIVATE)

    fun load(context: Context): PlanInputs {
        val p = prefs(context)
        fun override(key: String) = p.getString(key, null)?.toDoubleOrNull()
        val rates = RatesFeed.cached(context) ?: RatesFeed.bundled
        val inflation = override("inflation") ?: rates.inflation
        val instruments = Defaults.instruments.map { d ->
            // 182 and 364 day bills are estimated from the 91 day rate and the 17 December 2026 spreads.
            val (auto, note) = when (d.id) {
                "tbill91" -> rates.tbill91 to "Automatic: CBK 91-day rate, ${rates.tbillAsOf}. Tax taken as 15%."
                "tbill182" -> rates.tbill91 + 0.00055 to "Automatic estimate from the 91-day rate, ${rates.tbillAsOf}."
                "tbill364" -> rates.tbill91 + 0.00249 to "Automatic estimate from the 91-day rate, ${rates.tbillAsOf}."
                else -> d.grossYield to d.note
            }
            d.copy(grossYield = override("yield_${d.id}") ?: auto, note = note)
        }
        val shift = inflation - rates.categoryHeadline
        return PlanInputs(
            Assumptions(inflation, override("margin") ?: Defaults.MARGIN, instruments),
            if (p.contains("inflation")) "your own figure" else "CBK and KNBS, ${rates.inflationAsOf}",
            rates.categories.mapValues { (it.value + shift).coerceAtLeast(0.0) },
            p.all.keys
        )
    }

    /** A null value removes that override and returns the figure to automatic. */
    fun save(context: Context, values: Map<String, Double?>) {
        val edit = prefs(context).edit()
        values.forEach { (key, v) -> if (v == null) edit.remove(key) else edit.putString(key, v.toString()) }
        edit.apply()
    }
}
