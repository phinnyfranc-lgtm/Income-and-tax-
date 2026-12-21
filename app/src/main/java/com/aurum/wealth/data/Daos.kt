package com.aurum.wealth.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Insert suspend fun insert(account: Account): Long
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<LedgerEntry>>

    @Insert suspend fun insertAll(entries: List<LedgerEntry>)

    @Query("SELECT COUNT(*) FROM ledger")
    suspend fun count(): Int
}
