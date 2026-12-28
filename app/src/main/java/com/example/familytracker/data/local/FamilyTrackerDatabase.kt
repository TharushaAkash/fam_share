package com.example.familytracker.data.local

import androidx.room.Database
import androidx.room.RoomDatabase
import com.example.familytracker.data.local.dao.LocationDao
import com.example.familytracker.data.local.entity.CachedHistoryPointEntity
import com.example.familytracker.data.local.entity.LocationPointEntity

@Database(
    entities = [
        LocationPointEntity::class,
        CachedHistoryPointEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class FamilyTrackerDatabase : RoomDatabase() {
    abstract fun locationDao(): LocationDao
}
