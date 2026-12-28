package com.example.familytracker.di

import android.content.Context
import androidx.room.Room
import com.example.familytracker.data.local.FamilyTrackerDatabase
import com.example.familytracker.data.local.dao.LocationDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideDatabase(
        @ApplicationContext context: Context
    ): FamilyTrackerDatabase {
        return Room.databaseBuilder(
            context,
            FamilyTrackerDatabase::class.java,
            "famshare_tracker.db"
        )
            .fallbackToDestructiveMigration(dropAllTables = true)
            .build()
    }

    @Provides
    @Singleton
    fun provideLocationDao(database: FamilyTrackerDatabase): LocationDao {
        return database.locationDao()
    }
}
