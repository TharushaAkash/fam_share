package com.example.familytracker.data.sync

import com.example.familytracker.data.device.ConnectivityMonitor
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.local.dao.LocationDao
import com.example.familytracker.data.local.entity.CachedHistoryPointEntity
import com.example.familytracker.data.remote.SupabaseClientHolder
import com.example.familytracker.data.remote.dto.LiveLocationRowDto
import com.example.familytracker.data.remote.dto.LocationHistoryInsertDto
import com.example.familytracker.data.repository.FamilyRepository
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.postgrest.postgrest
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.temporal.ChronoUnit
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

enum class SyncOutcome {
    SUCCESS,
    SKIPPED_NOT_READY,
    RETRY_LATER
}

@Singleton
class LocationSyncManager @Inject constructor(
    private val locationDao: LocationDao,
    private val supabaseHolder: SupabaseClientHolder,
    private val familyRepository: FamilyRepository,
    private val connectivityMonitor: ConnectivityMonitor,
    private val deviceStatusMonitor: DeviceStatusMonitor
) {
    private val syncMutex = Mutex()

    private val _lastSyncEpochMs = MutableStateFlow<Long?>(null)
    val lastSyncEpochMs: StateFlow<Long?> = _lastSyncEpochMs.asStateFlow()

    private val _isSyncing = MutableStateFlow(false)
    val isSyncing: StateFlow<Boolean> = _isSyncing.asStateFlow()

    private var lastHistoryUploadEpochMs: Long = 0L
    private var lastHistoryLat: Double? = null
    private var lastHistoryLng: Double? = null

    /**
     * Drains all unuploaded Room location fixes to Supabase:
     * 1. Upserts the newest fix into `live_locations` (for immediate live map updates).
     * 2. Batch-inserts valid GPS fixes into `location_history` (and mirrors them into Room's 30-day cache).
     * 3. Marks uploaded Room rows so they are never re-sent.
     */
    suspend fun syncPendingLocations(): SyncOutcome = syncMutex.withLock {
        if (!supabaseHolder.isConfigured || !familyRepository.isLiveCloudBackend) {
            return SyncOutcome.SKIPPED_NOT_READY
        }
        if (!connectivityMonitor.isOnlineNow()) {
            return SyncOutcome.RETRY_LATER
        }

        val session = familyRepository.sessionState.value
        val supabase = supabaseHolder.client
        val uid = supabase.auth.currentUserOrNull()?.id ?: return SyncOutcome.SKIPPED_NOT_READY
        val familyId = session.familyId.takeIf { it.isNotBlank() && session.hasJoinedFamily }
            ?: return SyncOutcome.SKIPPED_NOT_READY

        _isSyncing.value = true
        return try {
            var totalUploaded = 0
            while (true) {
                val batch = locationDao.getUnuploadedPoints(limit = 100)
                if (batch.isEmpty()) break

                val latest = batch.last()
                val latestIso = Instant.ofEpochMilli(latest.timestampEpochMs).toString()

                // Never upload stale "location_off" if device GPS is actually ON right now
                val effectiveStatus = if (
                    latest.status == "location_off" &&
                    deviceStatusMonitor.isSystemLocationEnabled() &&
                    !session.isSharingPaused
                ) {
                    "live"
                } else {
                    latest.status
                }

                // 1. Upsert latest live location row
                val liveRow = LiveLocationRowDto(
                    familyId = familyId,
                    userId = uid,
                    lat = latest.lat,
                    lng = latest.lng,
                    speed = latest.speedKmh.toDouble(),
                    bearing = latest.bearingDegrees.toDouble(),
                    battery = latest.batteryPercent.coerceIn(0, 100),
                    recordedAt = latestIso,
                    status = effectiveStatus
                )
                supabase.postgrest.from("live_locations").upsert(liveRow) {
                    onConflict = "family_id,user_id"
                }

                // 2. Batch-insert real outdoor movement fixes into 30-day location_history
                // Reject noisy indoor GPS drift (accuracy > 35m or movement inside user's Home zone)
                val homeLat = session.homeLat
                val homeLng = session.homeLng
                val validHistoryPoints = batch.filter { pt ->
                    if (pt.status != "live" || (pt.lat == 0.0 && pt.lng == 0.0)) return@filter false
                    if (pt.accuracyMeters > 35f) return@filter false

                    val isInsideHome = homeLat != null && homeLng != null &&
                        com.example.familytracker.domain.RouteTimelineBuilder.haversineMeters(
                            homeLat, homeLng, pt.lat, pt.lng
                        ) <= 150.0

                    val isFirstAnchor = lastHistoryLat == null || lastHistoryLng == null
                    if (isFirstAnchor) {
                        lastHistoryUploadEpochMs = pt.timestampEpochMs
                        lastHistoryLat = pt.lat
                        lastHistoryLng = pt.lng
                        return@filter true
                    }

                    // If user set Home and is still inside the 150m Home zone, skip indoor walking points
                    if (isInsideHome) {
                        val lastWasInsideHome = com.example.familytracker.domain.RouteTimelineBuilder.haversineMeters(
                            homeLat!!, homeLng!!, lastHistoryLat!!, lastHistoryLng!!
                        ) <= 150.0
                        if (lastWasInsideHome) return@filter false
                    }

                    val elapsedMs = pt.timestampEpochMs - lastHistoryUploadEpochMs
                    val movedM = com.example.familytracker.domain.RouteTimelineBuilder.haversineMeters(
                        lastHistoryLat!!,
                        lastHistoryLng!!,
                        pt.lat,
                        pt.lng
                    )
                    // Record history only when genuinely outside home/stay radius (>=120m)
                    // OR moving outdoors at real speed (>=5 km/h) with >=40m / >=12s spacing
                    val keep = movedM >= 120.0 ||
                        (pt.speedKmh >= 5f && (elapsedMs >= 12_000L || movedM >= 40.0))
                    if (keep) {
                        lastHistoryUploadEpochMs = pt.timestampEpochMs
                        lastHistoryLat = pt.lat
                        lastHistoryLng = pt.lng
                    }
                    keep
                }

                if (validHistoryPoints.isNotEmpty()) {
                    val historyDtos = validHistoryPoints.map { pt ->
                        LocationHistoryInsertDto(
                            familyId = familyId,
                            userId = uid,
                            dateIso = pt.dateIso,
                            lat = pt.lat,
                            lng = pt.lng,
                            speed = pt.speedKmh.toDouble(),
                            bearing = pt.bearingDegrees.toDouble(),
                            battery = pt.batteryPercent.coerceIn(0, 100),
                            recordedAt = Instant.ofEpochMilli(pt.timestampEpochMs).toString()
                        )
                    }
                    supabase.postgrest.from("location_history").insert(historyDtos)

                    // Mirror into Room's local 30-day route cache
                    val cachedEntities = validHistoryPoints.map { pt ->
                        CachedHistoryPointEntity(
                            id = "local_${pt.id}_${UUID.randomUUID().toString().take(8)}",
                            familyId = familyId,
                            uid = uid,
                            dateIso = pt.dateIso,
                            lat = pt.lat,
                            lng = pt.lng,
                            speedKmh = pt.speedKmh,
                            bearingDegrees = pt.bearingDegrees,
                            batteryPercent = pt.batteryPercent,
                            timestampEpochMs = pt.timestampEpochMs
                        )
                    }
                    locationDao.upsertCachedHistory(cachedEntities)
                }

                // 3. Mark batch as uploaded in Room
                locationDao.markPointsUploaded(batch.map { it.id })
                totalUploaded += batch.size

                if (batch.size < 100) break
            }

            if (totalUploaded > 0) {
                _lastSyncEpochMs.value = System.currentTimeMillis()
            }
            SyncOutcome.SUCCESS
        } catch (_: Exception) {
            SyncOutcome.RETRY_LATER
        } finally {
            _isSyncing.value = false
        }
    }

    /**
     * Enforces the 30-day retention rule: each client deletes its own history older than 30 days
     * from both Supabase Postgres and Room local cache.
     */
    suspend fun cleanupOldHistory() {
        val now = Instant.now()
        val thirtyDaysAgo = now.minus(30, ChronoUnit.DAYS)
        val sevenDaysAgo = now.minus(7, ChronoUnit.DAYS)

        // Prune local Room tables
        runCatching {
            locationDao.pruneCachedHistoryOlderThan(thirtyDaysAgo.toEpochMilli())
            locationDao.pruneUploadedOlderThan(sevenDaysAgo.toEpochMilli())
        }

        // Prune current user's >30-day rows on Supabase
        if (!supabaseHolder.isConfigured || !connectivityMonitor.isOnlineNow()) return
        val uid = supabaseHolder.client.auth.currentUserOrNull()?.id ?: return

        runCatching {
            supabaseHolder.client.postgrest.from("location_history").delete {
                filter {
                    eq("user_id", uid)
                    lt("recorded_at", thirtyDaysAgo.toString())
                }
            }
        }
    }
}
