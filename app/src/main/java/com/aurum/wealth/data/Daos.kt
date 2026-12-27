package com.aurum.wealth.data

import androidx.room.Dao
import androidx.room.Update
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {
    @Insert suspend fun insert(account: Account): Long

    @Query("SELECT id FROM accounts ORDER BY id LIMIT 1")
    suspend fun firstId(): Long?

    @Query("SELECT id FROM accounts WHERE name = :name LIMIT 1")
    suspend fun idByName(name: String): Long?
}

@Dao
interface LedgerDao {
    @Query("SELECT * FROM ledger ORDER BY timestamp DESC")
    fun observeAll(): Flow<List<LedgerEntry>>

    @Query("SELECT DISTINCT category FROM ledger")
    fun observeCategories(): Flow<List<String>>

    @Query("SELECT * FROM ledger WHERE category = 'Uncategorised'")
    suspend fun uncategorised(): List<LedgerEntry>

    @Query("UPDATE ledger SET category = :category WHERE id = :id")
    suspend fun setCategory(id: Long, category: String)

    @Insert suspend fun insert(entry: LedgerEntry)

    @Insert suspend fun insertAll(entries: List<LedgerEntry>)

    /** Returns -1 when the reference already exists, which is how duplicates are dropped. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertIgnore(entry: LedgerEntry): Long

    @Query("SELECT COUNT(*) FROM ledger")
    suspend fun count(): Int

    @Query("DELETE FROM ledger WHERE source = 'sample'")
    suspend fun deleteSamples()
}

@Dao
interface RuleDao {
    @Query("SELECT category FROM category_rules WHERE matchKey = :key")
    suspend fun find(key: String): String?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(rule: CategoryRule)
}

@Dao
interface UnreadDao {
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(message: UnreadMessage): Long

    @Query("SELECT * FROM unread_messages WHERE handled = 0 ORDER BY receivedAt DESC")
    fun observeOpen(): Flow<List<UnreadMessage>>

    @Query("UPDATE unread_messages SET handled = 1 WHERE id = :id")
    suspend fun markHandled(id: Long)

    @Query("UPDATE unread_messages SET handled = 1 WHERE body = :body")
    suspend fun markHandledByBody(body: String)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY targetEpochDay ASC")
    fun observeAll(): Flow<List<Goal>>

    @Insert suspend fun insert(goal: Goal): Long

    @Update suspend fun update(goal: Goal)

    @Delete suspend fun delete(goal: Goal)
}

@Dao
interface TaxDao {
    @Query("SELECT * FROM tax_tags")
    fun observeTags(): Flow<List<TaxTag>>

    @Query("SELECT * FROM tax_rules")
    fun observeRules(): Flow<List<TaxRule>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun tag(tag: TaxTag)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun rule(rule: TaxRule)
}

@Dao
interface MoveDao {
    @Query("SELECT * FROM moves ORDER BY date DESC, id DESC")
    fun observeAll(): Flow<List<Move>>

    @Insert suspend fun insert(move: Move)

    @Delete suspend fun delete(move: Move)
}

@Dao
interface ReserveDao {
    @Query("SELECT * FROM reserves")
    fun observeAll(): Flow<List<Reserve>>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(reserve: Reserve)

    @Delete suspend fun delete(reserve: Reserve)

    @Query("UPDATE reserves SET batch = :batch WHERE batch = 0 AND allocated = 0")
    suspend fun closeOpen(batch: Long)

    @Query("UPDATE reserves SET allocated = 1 WHERE batch > 0 AND allocated = 0")
    suspend fun allocateClosed()

    @Query("UPDATE reserves SET allocated = 1 WHERE allocated = 0")
    suspend fun cancelAll()
}
