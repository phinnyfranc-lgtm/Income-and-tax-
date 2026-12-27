package com.aurum.wealth.data

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(tableName = "accounts")
data class Account(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val type: String,
    val currency: String = "KES"
)

@Entity(
    tableName = "ledger",
    indices = [Index("timestamp"), Index(value = ["reference"], unique = true)]
)
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val timestamp: Long,
    val amountMinor: Long,
    val counterparty: String,
    val category: String,
    val source: String,
    val reference: String? = null,
    val balanceMinor: Long? = null
)

@Entity(tableName = "category_rules")
data class CategoryRule(
    @PrimaryKey val matchKey: String,
    val category: String
)

@Entity(tableName = "unread_messages", indices = [Index(value = ["body"], unique = true)])
data class UnreadMessage(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val body: String,
    val receivedAt: Long,
    val handled: Boolean = false
)

@Entity(tableName = "goals")
data class Goal(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val targetEpochDay: Long,
    val costTodayMinor: Long,
    val goalInflation: Double? = null,
    val savedMinor: Long,
    val monthlyMinor: Long
)

@Entity(tableName = "tax_tags")
data class TaxTag(@PrimaryKey val entryId: Long, val head: String, val invoiceNo: String? = null)

@Entity(tableName = "tax_rules")
data class TaxRule(@PrimaryKey val matchKey: String, val head: String)

/** Money you moved into or out of an investment. kind: setaside, tax, opening, withdrawal, convert. */
@Entity(tableName = "moves")
data class Move(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val instrumentId: String,
    val amountMinor: Long,
    val date: Long,
    val kind: String,
    val waitingFor: String? = null,
    val product: String? = null
)

/** The share reserved from one receipt. batch 0 is the cycle still open. */
@Entity(tableName = "reserves")
data class Reserve(
    @PrimaryKey val entryId: Long,
    val incomeMinor: Long,
    val amountMinor: Long,
    val createdAt: Long,
    val batch: Long = 0,
    val allocated: Boolean = false
)
