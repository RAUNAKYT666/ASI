package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [AnalyzedAppEntity::class],
    version = 1,
    exportSchema = false
)
abstract class AsiDatabase : RoomDatabase() {
    abstract fun analyzedAppDao(): AnalyzedAppDao

    companion object {
        @Volatile
        private var INSTANCE: AsiDatabase? = null

        fun getInstance(context: Context): AsiDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AsiDatabase::class.java,
                    "asi_manager_local.db"
                )
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                    .also { INSTANCE = it }
            }
        }
    }
}
