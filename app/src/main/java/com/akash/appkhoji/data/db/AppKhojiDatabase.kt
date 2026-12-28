package com.akash.appkhoji.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.TypeConverters

@Database(
    entities = [
        InstalledAppEntity::class,
        AppLocationEntity::class,
    ],
    version = 1,
    exportSchema = false,
)
@TypeConverters(AppKhojiConverters::class)
abstract class AppKhojiDatabase : RoomDatabase() {
    abstract fun appDao(): AppDao
    abstract fun locationDao(): LocationDao

    companion object {
        private const val DB_NAME = "appkhoji.db"

        fun create(context: Context): AppKhojiDatabase {
            return Room.databaseBuilder(
                context.applicationContext,
                AppKhojiDatabase::class.java,
                DB_NAME,
            ).build()
        }
    }
}
