package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        BankAlertEntity::class,
        ScamVpaEntity::class,
        RiskEventEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class VeriPayDatabase : RoomDatabase() {
    abstract fun veriPayDao(): VeriPayDao

    companion object {
        @Volatile
        private var INSTANCE: VeriPayDatabase? = null

        fun getInstance(context: Context): VeriPayDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VeriPayDatabase::class.java,
                    "veripay_ai_ledger.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
