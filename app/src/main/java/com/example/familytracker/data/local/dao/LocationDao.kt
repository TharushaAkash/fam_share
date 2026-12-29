package com.example.familytracker.data.local.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.familytracker.data.local.entity.CachedHistoryPointEntity
import com.example.familytracker.data.local.entity.LocationPointEntity
import kotlinx.coroutines.flow.Flow

@Dao
interface LocationDao {

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertPendingPoint(point: LocationPointEntity): Long

    @Query("SELECT COUNT(*) FROM pending_location_points WHERE uploaded = 0")
    fun observePendingUploadCount(): Flow<Int>

    @Query("SELECT * FROM pending_location_points ORDER BY timestampEpochMs DESC LIMIT 1")
    fun observeLatestLocalPoint(): Flow<LocationPointEntity?>

    @Query("SELECT * FROM pending_location_points WHERE uploaded = 0 ORDER BY timestampEpochMs ASC LIMIT :limit")
    suspend fun getUnuploadedPoints(limit: Int = 100): List<LocationPointEntity>

    @Query("UPDATE pending_location_points SET uploaded = 1 WHERE id IN (:ids)")
    suspend fun markPointsUploaded(ids: List<Long>)

    @Query("DELETE FROM pending_location_points WHERE uploaded = 1 AND timestampEpochMs < :cutoffEpochMs")
    suspend fun pruneUploadedOlderThan(cutoffEpochMs: Long)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCachedHistory(points: List<CachedHistoryPointEntity>)

    @Query(
        """
        SELECT * FROM cached_history_points
        WHERE familyId = :familyId AND uid = :uid AND dateIso = :dateIso
        ORDER BY timestampEpochMs ASC
        """
    )
    fun observeCachedHistoryForDay(
        familyId: String,
        uid: String,
        dateIso: String
    ): Flow<List<CachedHistoryPointEntity>>

    @Query("SELECT DISTINCT dateIso FROM cached_history_points WHERE familyId = :familyId AND uid = :uid")
    fun observeRecordedDates(familyId: String, uid: String): Flow<List<String>>

    @Query("DELETE FROM cached_history_points WHERE timestampEpochMs < :cutoffEpochMs")
    suspend fun pruneCachedHistoryOlderThan(cutoffEpochMs: Long)

    @Query("DELETE FROM cached_history_points WHERE uid = :uid")
    suspend fun deleteCachedHistoryForUser(uid: String)
}
