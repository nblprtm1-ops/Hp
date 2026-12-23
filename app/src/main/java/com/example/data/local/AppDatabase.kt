package com.example.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        PhoneModelEntity::class,
        StorageVariantEntity::class,
        ConditionTierEntity::class,
        ScreenshotAssetEntity::class,
        PriceEntryEntity::class,
        PendingCaptureEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun ledgerDao(): LedgerDao

    companion object {
        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "bukuharga.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}
