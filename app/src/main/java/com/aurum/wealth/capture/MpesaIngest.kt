package com.aurum.wealth.capture

import android.content.Context
import com.aurum.wealth.data.Account
import com.aurum.wealth.data.AurumDatabase
import com.aurum.wealth.data.LedgerEntry
import com.aurum.wealth.data.UnreadMessage

enum class Outcome { Saved, Unreadable, Ignored }

object MpesaIngest {
    suspend fun ingest(context: Context, body: String): Outcome {
        val db = AurumDatabase.get(context)
        val parsed = try { MpesaParser.parse(body) } catch (e: Exception) { null }
        if (parsed == null) {
            if (!body.contains("Confirmed", ignoreCase = true)) return Outcome.Ignored
            db.unread().insert(UnreadMessage(body = body, receivedAt = System.currentTimeMillis()))
            return Outcome.Unreadable
        }
        val accountId = db.accounts().idByName("M-Pesa")
            ?: db.accounts().insert(Account(name = "M-Pesa", type = "mobile_money"))
        // A rule you created beats the built-in guesses.
        val category = db.rules().find(matchKey(parsed.counterparty, parsed.amountMinor)) ?: parsed.category
        db.ledger().insertIgnore(
            LedgerEntry(
                accountId = accountId, timestamp = parsed.timestamp, amountMinor = parsed.amountMinor,
                counterparty = parsed.counterparty, category = category, source = "mpesa",
                reference = parsed.reference, balanceMinor = parsed.balanceMinor
            )
        )
        if (parsed.feeMinor > 0) {
            db.ledger().insertIgnore(
                LedgerEntry(
                    accountId = accountId, timestamp = parsed.timestamp, amountMinor = -parsed.feeMinor,
                    counterparty = "M-Pesa fee", category = "Fees", source = "mpesa",
                    reference = "${parsed.reference}-FEE"
                )
            )
        }
        db.unread().markHandledByBody(body)
        return Outcome.Saved
    }
}