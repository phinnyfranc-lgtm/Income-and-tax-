package com.aurum.wealth.data

import java.time.LocalDate
import java.time.ZoneId
import android.content.Context
object Seed {
    suspend fun ifEmpty(db: AurumDatabase, context: Context) {
        val prefs = context.getSharedPreferences("aurum_state", Context.MODE_PRIVATE)
        if (prefs.getBoolean("seeded", false) || db.ledger().count() > 0) return
        prefs.edit().putBoolean("seeded", true).apply()
        val mpesa = db.accounts().insert(Account(name = "M-Pesa", type = "mobile_money"))
        val bank = db.accounts().insert(Account(name = "Bank", type = "bank"))
        val today = LocalDate.now()
        fun at(day: Int) = today.withDayOfMonth(day.coerceAtMost(today.dayOfMonth))
            .atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        fun kes(v: Long) = v * 100
        db.ledger().insertAll(
            listOf(
                LedgerEntry(accountId = bank, timestamp = at(1), amountMinor = kes(320_000), counterparty = "Salary", category = "Income", source = "sample"),
                LedgerEntry(accountId = bank, timestamp = at(2), amountMinor = -kes(85_000), counterparty = "Rent", category = "Housing", source = "sample"),
                LedgerEntry(accountId = bank, timestamp = at(3), amountMinor = -kes(65_000), counterparty = "School fees", category = "Education", source = "sample"),
                LedgerEntry(accountId = mpesa, timestamp = at(4), amountMinor = -kes(12_400), counterparty = "Naivas", category = "Food", source = "sample"),
                LedgerEntry(accountId = mpesa, timestamp = at(5), amountMinor = -kes(6_500), counterparty = "Fuel", category = "Transport", source = "sample"),
                LedgerEntry(accountId = mpesa, timestamp = at(6), amountMinor = -kes(4_200), counterparty = "KPLC", category = "Utilities", source = "sample"),
                LedgerEntry(accountId = bank, timestamp = at(7), amountMinor = kes(45_000), counterparty = "Consulting", category = "Income", source = "sample"),
                LedgerEntry(accountId = mpesa, timestamp = at(8), amountMinor = -kes(8_900), counterparty = "Restaurant", category = "Dining", source = "sample"),
                LedgerEntry(accountId = mpesa, timestamp = at(9), amountMinor = -kes(1_000), counterparty = "Airtime", category = "Utilities", source = "sample"),
                LedgerEntry(accountId = bank, timestamp = at(10), amountMinor = -kes(9_500), counterparty = "Insurance", category = "Insurance", source = "sample")
            )
        )
    }
}
