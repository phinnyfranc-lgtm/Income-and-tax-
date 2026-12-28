package com.aurum.wealth.data

import android.content.Context
import com.aurum.wealth.engine.Choices

/** Saved as plain lines of text so that backups carry it over. */
object ChoiceStore {
    private fun prefs(context: Context) = context.getSharedPreferences("aurum_choices", Context.MODE_PRIVATE)

    fun load(context: Context): Choices {
        val p = prefs(context)
        fun set(key: String) = p.getString(key, "").orEmpty().split('\n').filter { it.isNotBlank() }.toSet()
        return Choices(
            set("mmf"), set("fixed"), set("saccos"), set("shares"),
            p.getBoolean("noSacco", false), p.getString("broker", "").orEmpty(),
            p.getString("fee", null)?.toDoubleOrNull() ?: 0.02
        )
    }

    fun save(context: Context, c: Choices) {
        prefs(context).edit()
            .putString("mmf", c.mmf.joinToString("\n"))
            .putString("fixed", c.fixed.joinToString("\n"))
            .putString("saccos", c.saccos.joinToString("\n"))
            .putString("shares", c.shares.joinToString("\n"))
            .putBoolean("noSacco", c.noSacco)
            .putString("broker", c.broker)
            .putString("fee", c.brokerFee.toString())
            .apply()
    }
}
