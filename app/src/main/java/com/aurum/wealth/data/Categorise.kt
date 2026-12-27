package com.aurum.wealth.data

import com.aurum.wealth.capture.matchKey

val DEFAULT_CATEGORIES = listOf(
    "Food", "Transport", "Housing", "Utilities", "Education", "Dining",
    "Insurance", "Income", "Cash", "Fees", "Transfer", "Loan", "Refund", "Other"
)

object Categorise {
    /**
     * Sets this entry's category. With applyToSimilar it also remembers the choice for future
     * messages and fills in every matching entry that is still Uncategorised.
     * Returns how many other entries were changed.
     */
    suspend fun assign(db: AurumDatabase, entry: LedgerEntry, category: String, applyToSimilar: Boolean): Int {
        val name = category.trim()
        if (name.isEmpty()) return 0
        db.ledger().setCategory(entry.id, name)
        if (!applyToSimilar) return 0
        val key = matchKey(entry.counterparty, entry.amountMinor)
        db.rules().upsert(CategoryRule(key, name))
        var changed = 0
        for (other in db.ledger().uncategorised()) {
            if (other.id != entry.id && matchKey(other.counterparty, other.amountMinor) == key) {
                db.ledger().setCategory(other.id, name)
                changed++
            }
        }
        return changed
    }
}
