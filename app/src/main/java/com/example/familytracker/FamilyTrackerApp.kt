package com.example.familytracker

import android.app.Application
import com.example.familytracker.data.sync.SyncScheduler
import dagger.hilt.android.HiltAndroidApp
import org.maplibre.android.MapLibre
import javax.inject.Inject

@HiltAndroidApp
class FamilyTrackerApp : Application() {

    @Inject
    lateinit var syncScheduler: SyncScheduler

    override fun onCreate() {
        super.onCreate()
        MapLibre.getInstance(this)
        syncScheduler.ensureDailyCleanupScheduled()
    }
}
