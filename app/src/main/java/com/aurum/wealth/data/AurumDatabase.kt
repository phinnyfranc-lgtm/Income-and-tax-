package com.aurum.wealth.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import net.zetetic.database.sqlcipher.SupportOpenHelperFactory

@Database(entities = [Account::class, LedgerEntry::class], version = 1, exportSchema = false)
abstract class AurumDatabase : RoomDatabase() {
    abstract fun accounts(): AccountDao
    abstract fun ledger(): LedgerDao

    companion object {
        @Volatile private var instance: AurumDatabase? = null

        fun get(context: Context): AurumDatabase =
            instance ?: synchronized(this) {
                instance ?: build(context.applicationContext).also { instance = it }
            }

        private fun build(context: Context): AurumDatabase {
            System.loadLibrary("sqlcipher")
            val factory = SupportOpenHelperFactory(KeyVault.databaseKey(context))
            return Room.databaseBuilder(context, AurumDatabase::class.java, "aurum.db")
                .openHelperFactory(factory)
                .build()
        }
    }
}
