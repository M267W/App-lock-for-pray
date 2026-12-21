package com.example.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [BlockedAppEntity::class, PrayerLogEntity::class],
    version = 1,
    exportSchema = false,
)
abstract class SalahLockDatabase : RoomDatabase() {
    abstract fun dao(): SalahLockDao

    companion object {
        @Volatile
        private var INSTANCE: SalahLockDatabase? = null

        fun getInstance(context: Context): SalahLockDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    SalahLockDatabase::class.java,
                    "salah_lock.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
