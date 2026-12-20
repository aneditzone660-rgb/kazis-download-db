package com.example.database

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        DownloadEntity::class,
        BrowserHistoryEntity::class,
        BookmarkEntity::class,
        UserPreferenceEntity::class,
        QueueMetaEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class KazisTubeDatabase : RoomDatabase() {
    abstract fun downloadDao(): DownloadDao
    abstract fun browserHistoryDao(): BrowserHistoryDao
    abstract fun bookmarkDao(): BookmarkDao
    abstract fun preferenceDao(): PreferenceDao
    abstract fun queueMetaDao(): QueueMetaDao

    companion object {
        const val DB_NAME = "kazistube.db"

        /**
         * Example safe migration slot for future schema upgrades.
         * Never use fallbackToDestructiveMigration() so user history is preserved.
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                // Reserved for future non-destructive schema upgrades
            }
        }

        @Volatile
        private var instance: KazisTubeDatabase? = null

        fun getInstance(context: Context): KazisTubeDatabase {
            return instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    KazisTubeDatabase::class.java,
                    DB_NAME
                )
                    .addMigrations(MIGRATION_1_2)
                    .build()
                    .also { instance = it }
            }
        }
    }
}
