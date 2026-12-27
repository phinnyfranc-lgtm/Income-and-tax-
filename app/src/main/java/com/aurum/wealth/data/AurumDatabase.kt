package com.aurum.wealth.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(
    entities = [Account::class, LedgerEntry::class, CategoryRule::class, UnreadMessage::class, Goal::class, TaxTag::class, TaxRule::class, Move::class, Reserve::class],
    version = 8,
    exportSchema = false
)
abstract class AurumDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun ledger(): LedgerDao
    abstract fun rules(): RuleDao
    abstract fun unread(): UnreadDao
    abstract fun goals(): GoalDao
    abstract fun tax(): TaxDao
    abstract fun moves(): MoveDao
    abstract fun reserves(): ReserveDao

    companion object {
        @Volatile private var instance: AurumDatabase? = null

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE ledger ADD COLUMN reference TEXT")
                db.execSQL("ALTER TABLE ledger ADD COLUMN balanceMinor INTEGER")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_ledger_reference ON ledger (reference)")
            }
        }

        private val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS category_rules (matchKey TEXT NOT NULL, category TEXT NOT NULL, PRIMARY KEY(matchKey))")
                db.execSQL("CREATE TABLE IF NOT EXISTS unread_messages (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, body TEXT NOT NULL, receivedAt INTEGER NOT NULL, handled INTEGER NOT NULL)")
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS index_unread_messages_body ON unread_messages (body)")
            }
        }

        private val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS goals (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, name TEXT NOT NULL, targetEpochDay INTEGER NOT NULL, costTodayMinor INTEGER NOT NULL, goalInflation REAL, savedMinor INTEGER NOT NULL, monthlyMinor INTEGER NOT NULL)")
            }
        }

        private val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS tax_tags (entryId INTEGER NOT NULL, head TEXT NOT NULL, invoiceNo TEXT, PRIMARY KEY(entryId))")
                db.execSQL("CREATE TABLE IF NOT EXISTS tax_rules (matchKey TEXT NOT NULL, head TEXT NOT NULL, PRIMARY KEY(matchKey))")
            }
        }

        private val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS moves (id INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, instrumentId TEXT NOT NULL, amountMinor INTEGER NOT NULL, date INTEGER NOT NULL, kind TEXT NOT NULL, waitingFor TEXT)")
            }
        }

        private val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE moves ADD COLUMN product TEXT")
            }
        }

        private val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("CREATE TABLE IF NOT EXISTS reserves (entryId INTEGER NOT NULL, incomeMinor INTEGER NOT NULL, amountMinor INTEGER NOT NULL, createdAt INTEGER NOT NULL, batch INTEGER NOT NULL, allocated INTEGER NOT NULL, PRIMARY KEY(entryId))")
            }
        }

        fun get(context: Context): AurumDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): AurumDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(KeyVault.databaseKey(context))
            return Room.databaseBuilder(context, AurumDatabase::class.java, "aurum.db")
                .openHelperFactory(factory)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .build()
        }
    }
}