package com.aurum.wealth.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Insert suspend fun insert(account: Account): Long

    @Query("SELECT id FROM accounts ORDER BY id LIMIT 1")
    suspend fun firstId(): Long?
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<LedgerEntry>>

    @Insert suspend fun insert(entry: LedgerEntry)

    @Insert suspend fun insertAll(entries: List<LedgerEntry>)

    @Query("SELECT COUNT(*) FROM ledger")
    suspend fun count(): Int

    @Query("DELETE FROM ledger WHERE source = 'sample'")
    suspend fun deleteSamples()
}