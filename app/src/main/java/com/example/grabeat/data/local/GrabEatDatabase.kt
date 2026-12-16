package com.example.grabeat.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [ReservationEntity::class, CachedAddress::class],
    version = 2,
    exportSchema = false
)
abstract class GrabEatDatabase : RoomDatabase() {

    abstract fun reservationDao(): ReservationDao
    abstract fun cachedAddressDao(): CachedAddressDao

    companion object {
        @Volatile
        private var INSTANCE: GrabEatDatabase? = null

        fun getDatabase(context: Context): GrabEatDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    GrabEatDatabase::class.java,
                    "grabeat_database"
                )
                    .fallbackToDestructiveMigration()
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}