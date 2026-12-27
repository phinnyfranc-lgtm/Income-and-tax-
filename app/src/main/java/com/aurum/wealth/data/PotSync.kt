package com.aurum.wealth.data

import android.content.Context
import com.aurum.wealth.engine.Pot
import java.time.LocalDate
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Keeps one reservation per new receipt and closes cycles. Safe to run as often as you like. */
object PotSync {
    private val lock = Mutex()
    const val DEFAULT_TARGET = 1_000_000L // KES 10,000

    fun prefs(context: Context) = context.getSharedPreferences("aurum_setaside", Context.MODE_PRIVATE)

    fun rate(context: Context): Double? = prefs(context).getString("fraction", null)?.toDoubleOrNull()

    fun target(context: Context): Long = prefs(context).getString("target", null)?.toLongOrNull() ?: DEFAULT_TARGET

    /** The moment the method was switched on. Nothing received before it is ever reserved. */
    fun activeFrom(context: Context): Long {
        val p = prefs(context)
        val saved = p.getString("activeFrom", null)?.toLongOrNull()
        if (saved != null) return saved
        if (rate(context) == null) return Long.MAX_VALUE
        val now = System.currentTimeMillis()
        p.edit().putString("activeFrom", now.toString()).apply()
        return now
    }

    /** True when this run closed a cycle. */
    suspend fun sync(context: Context): Boolean = lock.withLock {
        val rate = rate(context) ?: return@withLock false
        val from = activeFrom(context)
        val db = AurumDatabase.get(context)
        // Messages carry time to the minute, so allow for the minute in which you switched on.
        val entries = db.ledger().observeAll().first().filter { it.timestamp >= from - from % 60_000 }
        val byId = entries.associateBy { it.id }
        val existing = db.reserves().observeAll().first().associateBy { it.entryId }

        for (e in entries) {
            if (e.amountMinor > 0 && e.source != "sample" && e.category !in Pot.notIncome && e.id !in existing) {
                db.reserves().insert(Reserve(e.id, e.amountMinor, Pot.share(e.amountMinor, rate), e.timestamp))
            }
        }
        // A receipt you later mark as a transfer, loan or refund gives its reservation back.
        for (r in existing.values) {
            val e = byId[r.entryId]
            if (!r.allocated && (e == null || e.category in Pot.notIncome)) db.reserves().delete(r)
        }

        val open = db.reserves().observeAll().first().filter { !it.allocated && it.batch == 0L }
        val now = System.currentTimeMillis()
        val ready = Pot.isReady(open.sumOf { it.amountMinor }, open.minOfOrNull { it.createdAt } ?: now, now, target(context))
        if (ready) db.reserves().closeOpen(now)
        ready
    }
}
