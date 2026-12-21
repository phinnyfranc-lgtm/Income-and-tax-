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

@Entity(tableName = "ledger", indices = [Index("timestamp")])
data class LedgerEntry(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val accountId: Long,
    val timestamp: Long,
    val amountMinor: Long,
    val counterparty: String,
    val category: String,
    val source: String
)
