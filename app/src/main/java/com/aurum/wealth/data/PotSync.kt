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

    fun prefs(context: Context) = context.getSharedPreferences("aurum_setaside", Context.MODE_PRIVATE)

    fun rate(context: Context): Double? = prefs(context).getString("fraction", null)?.toDoubleOrNull()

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

        val all = db.reserves().observeAll().first().filter { !it.allocated }
        val open = all.filter { it.batch == 0L }
        if (open.isEmpty()) return@withLock false
        val now = System.currentTimeMillis()
        val started = open.minOf { it.createdAt }
        val total = open.sumOf { it.amountMinor }
        var ready = Pot.isReady(total, started, now, null)
        if (!ready) {
            val figures = figures(
                db.ledger().observeAll().first(), db.moves().observeAll().first(), PlanSettings.load(context),
                ChoiceStore.load(context).apply(ResearchFeed.load(context).market), profile(context), all.filter { it.batch > 0L }.sumOf { it.amountMinor }
            )
            ready = Pot.isReady(total, started, now, figures.target?.amountMinor)
        }
        if (ready) db.reserves().closeOpen(now)
        ready
    }
}
