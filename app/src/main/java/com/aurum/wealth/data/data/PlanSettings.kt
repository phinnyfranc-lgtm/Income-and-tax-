package com.aurum.wealth.data

import android.content.Context
import com.aurum.wealth.engine.Assumptions
import com.aurum.wealth.engine.Defaults

object PlanSettings {
    private fun prefs(context: Context) = context.getSharedPreferences("aurum_plan", Context.MODE_PRIVATE)

    fun load(context: Context): Assumptions {
        val p = prefs(context)
        return Assumptions(
            inflation = p.getString("inflation", null)?.toDoubleOrNull() ?: Defaults.INFLATION,
            margin = p.getString("margin", null)?.toDoubleOrNull() ?: Defaults.MARGIN,
            instruments = Defaults.instruments.map { d ->
                p.getString("yield_${d.id}", null)?.toDoubleOrNull()?.let { d.copy(grossYield = it) } ?: d
            }
        )
    }

    fun save(context: Context, inflation: Double, margin: Double, yields: Map<String, Double>) {
        val e = prefs(context).edit().putString("inflation", inflation.toString()).putString("margin", margin.toString())
        yields.forEach { (id, y) -> e.putString("yield_$id", y.toString()) }
        e.apply()
    }

    fun reset(context: Context) = prefs(context).edit().clear().apply()
}