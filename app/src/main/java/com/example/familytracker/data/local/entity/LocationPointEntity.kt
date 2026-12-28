package com.example.familytracker.data.local.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * Offline-first GPS capture queue. Every fix recorded by LocationTrackingService is persisted
 * here first so zero points are lost when offline; Phase 4 syncs uploaded=false rows to Firebase.
 */
@Entity(
    tableName = "pending_location_points",
    indices = [
        Index(value = ["uploaded", "timestampEpochMs"]),
        Index(value = ["dateIso"])
    ]
)
data class LocationPointEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val familyId: String,
    val uid: String,
    val lat: Double,
    val lng: Double,
    val speedKmh: Float,
    val bearingDegrees: Float,
    val accuracyMeters: Float,
    val batteryPercent: Int,
    val isCharging: Boolean,
    val timestampEpochMs: Long,
    val dateIso: String,
    val status: String,
    val uploaded: Boolean = false
)

/**
 * 30-day cached route history table (reduces Firebase Spark download quota by caching past days).
 */
@Entity(
    tableName = "cached_history_points",
    indices = [
        Index(value = ["familyId", "uid", "dateIso"]),
        Index(value = ["timestampEpochMs"])
    ]
)
data class CachedHistoryPointEntity(
    @PrimaryKey
    val id: String,
    val familyId: String,
    val uid: String,
    val dateIso: String,
    val lat: Double,
    val lng: Double,
    val speedKmh: Float,
    val bearingDegrees: Float,
    val batteryPercent: Int,
    val timestampEpochMs: Long
)
