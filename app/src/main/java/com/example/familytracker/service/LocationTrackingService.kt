package com.example.familytracker.service

import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.location.Location
import android.os.Build
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.familytracker.MainActivity
import com.example.familytracker.R
import com.example.familytracker.data.device.ConnectivityMonitor
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.local.dao.LocationDao
import com.example.familytracker.data.local.entity.LocationPointEntity
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.data.sync.LocationSyncManager
import com.example.familytracker.data.sync.SyncOutcome
import com.example.familytracker.data.sync.SyncScheduler
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Granularity
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@AndroidEntryPoint
class LocationTrackingService : Service() {

    @Inject
    lateinit var locationDao: LocationDao

    @Inject
    lateinit var deviceStatusMonitor: DeviceStatusMonitor

    @Inject
    lateinit var familyRepository: FamilyRepository

    @Inject
    lateinit var serviceController: LocationServiceController

    @Inject
    lateinit var locationSyncManager: LocationSyncManager

    @Inject
    lateinit var syncScheduler: SyncScheduler

    @Inject
    lateinit var connectivityMonitor: ConnectivityMonitor

    private enum class TrackingMode {
        DRIVING,
        WALKING,
        STILL,
        LOW_BATT_MOVING,
        LOW_BATT_STILL
    }

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient

    private var currentMode: TrackingMode = TrackingMode.WALKING
    private var stillSinceEpochMs: Long? = null
    private var lastSavedLat: Double? = null
    private var lastSavedLng: Double? = null
    private var lastSavedEpochMs: Long = 0L
    private var lastUploadedStatus: String = "live"
    private var lastKnownGpsEnabled: Boolean? = null
    private var lastQueuedCount = 0
    private var lastNotificationStatus = "Starting live location sharing..."

    private var gpsObserverJob: Job? = null
    private var gpsPollJob: Job? = null
    private var queueObserverJob: Job? = null

    private val isoDateFormatter = DateTimeFormatter.ofPattern("yyyy-MM-dd")
        .withZone(ZoneId.systemDefault())

    private val locationCallback = object : LocationCallback() {
        override fun onLocationResult(result: LocationResult) {
            val loc = result.lastLocation ?: return
            handleNewLocation(loc)
        }
    }

    override fun onCreate() {
        super.onCreate()
        fusedClient = LocationServices.getFusedLocationProviderClient(this)
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingAndSelf()
                return START_NOT_STICKY
            }
            ACTION_PAUSE_SHARING -> {
                serviceScope.launch {
                    familyRepository.setSharingPaused(true)
                    stopTrackingAndSelf()
                }
                return START_NOT_STICKY
            }
        }

        if (!deviceStatusMonitor.hasAnyLocationPermission()) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        val session = familyRepository.sessionState.value
        if (session.isSharingPaused && !session.isChildSession) {
            stopTrackingAndSelf()
            return START_NOT_STICKY
        }

        startForegroundNotification(lastNotificationStatus, allowPauseAction = !session.isChildSession)
        serviceController.markRunning(true)

        // Observe system GPS toggle (never force GPS on — transparently reflect status & recover immediately)
        gpsObserverJob?.cancel()
        gpsObserverJob = serviceScope.launch {
            deviceStatusMonitor.observeSystemLocationEnabled().collect { enabled ->
                handleGpsEnabledStateChange(enabled)
            }
        }

        // Active 3-second GPS state check as OEM fallback (some Android 12-15 phones throttle MODE_CHANGED broadcasts)
        gpsPollJob?.cancel()
        gpsPollJob = serviceScope.launch {
            while (true) {
                delay(3_000L)
                val enabled = deviceStatusMonitor.isSystemLocationEnabled()
                if (enabled != lastKnownGpsEnabled) {
                    handleGpsEnabledStateChange(enabled)
                }
            }
        }

        // Observe Room pending queue count for notification visibility
        queueObserverJob?.cancel()
        queueObserverJob = serviceScope.launch {
            locationDao.observePendingUploadCount().collect { count ->
                lastQueuedCount = count
            }
        }

        // On start/resume, if GPS is ON but last persisted Room row was "location_off", recover immediately
        serviceScope.launch {
            if (deviceStatusMonitor.isSystemLocationEnabled()) {
                val latest = locationDao.observeLatestLocalPoint().first()
                if (latest?.status == "location_off" || lastUploadedStatus == "location_off") {
                    recoverFromGpsOff()
                }
            }
        }

        requestLocationUpdates(TrackingMode.WALKING, forceRestart = true)
        requestImmediateFreshFix()
        return START_STICKY
    }

    private suspend fun handleGpsEnabledStateChange(enabled: Boolean) {
        val persistedWasOff = locationDao.observeLatestLocalPoint().first()?.status == "location_off"
        val wasDisabled = lastKnownGpsEnabled == false || lastUploadedStatus == "location_off" || persistedWasOff
        lastKnownGpsEnabled = enabled
        val allowPause = !familyRepository.sessionState.value.isChildSession

        if (!enabled) {
            lastUploadedStatus = "location_off"
            lastNotificationStatus = "System GPS is turned off · Waiting"
            updateNotification(lastNotificationStatus, allowPause)
            recordStatusOnlyPoint("location_off")
        } else {
            lastNotificationStatus = "Sharing live location · Active"
            updateNotification(lastNotificationStatus, allowPause)
            if (wasDisabled) {
                recoverFromGpsOff()
            }
        }
    }

    private fun recoverFromGpsOff() {
        // Reset stationary jitter guard so the very next fix ALWAYS uploads
        lastSavedLat = null
        lastSavedLng = null
        lastSavedEpochMs = 0L
        stillSinceEpochMs = null

        // Clear "GPS off" immediately in Supabase while acquiring fresh satellite lock
        recordStatusOnlyPoint("live", onlyIfHasCoordinates = true)
        requestLocationUpdates(TrackingMode.WALKING, forceRestart = true, zeroDistanceFirst = true)
        requestImmediateFreshFix()
    }

    @SuppressLint("MissingPermission")
    private fun requestImmediateFreshFix() {
        if (!deviceStatusMonitor.hasAnyLocationPermission()) return
        if (!deviceStatusMonitor.isSystemLocationEnabled()) return
        runCatching {
            fusedClient.getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { fresh ->
                    if (fresh != null) {
                        handleNewLocation(fresh, forceUpload = lastUploadedStatus != "live")
                    } else {
                        // Indoors fallback: use last fused location so GPS-off status still clears right away
                        fusedClient.lastLocation.addOnSuccessListener { fallback ->
                            if (fallback != null && lastUploadedStatus != "live") {
                                handleNewLocation(fallback, forceUpload = true)
                            }
                        }
                    }
                }
        }
    }

    @SuppressLint("MissingPermission")
    private fun requestLocationUpdates(
        mode: TrackingMode,
        forceRestart: Boolean = false,
        zeroDistanceFirst: Boolean = false
    ) {
        if (!deviceStatusMonitor.hasAnyLocationPermission()) return
        if (!forceRestart && mode == currentMode) return

        currentMode = mode

        val request = when (mode) {
            TrackingMode.DRIVING -> {
                // Smooth live vehicle tracking: high accuracy every ~4s
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, DRIVING_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(DRIVING_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(if (zeroDistanceFirst) 0f else DRIVING_MIN_DISTANCE_M)
                    .setGranularity(Granularity.GRANULARITY_FINE)
                    .setWaitForAccurateLocation(false)
                    .build()
            }
            TrackingMode.WALKING -> {
                // Walking / slow movement: high accuracy every ~8s
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, WALKING_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(WALKING_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(if (zeroDistanceFirst) 0f else WALKING_MIN_DISTANCE_M)
                    .setGranularity(Granularity.GRANULARITY_FINE)
                    .setWaitForAccurateLocation(false)
                    .build()
            }
            TrackingMode.STILL -> {
                // Stationary battery-saver: balanced accuracy every ~2.5 min
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, STILL_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(STILL_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(STILL_MIN_DISTANCE_M)
                    .build()
            }
            TrackingMode.LOW_BATT_MOVING -> {
                // Low-battery (<=15%) moving saver: balanced accuracy every 45s
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, LOW_BATT_MOVING_MS)
                    .setMinUpdateIntervalMillis(25_000L)
                    .setMinUpdateDistanceMeters(25f)
                    .build()
            }
            TrackingMode.LOW_BATT_STILL -> {
                // Low-battery (<=15%) still saver: every 5 minutes
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, LOW_BATT_STILL_MS)
                    .setMinUpdateIntervalMillis(120_000L)
                    .setMinUpdateDistanceMeters(50f)
                    .build()
            }
        }

        runCatching {
            fusedClient.removeLocationUpdates(locationCallback)
            fusedClient.requestLocationUpdates(
                request,
                locationCallback,
                Looper.getMainLooper()
            )
        }
    }

    private fun handleNewLocation(location: Location, forceUpload: Boolean = false) {
        val now = System.currentTimeMillis()
        val recoveringFromGpsOff = forceUpload || lastUploadedStatus != "live"

        // Reject noisy cell-tower / coarse Wi-Fi jumps when we already have a recent accurate fix
        val accuracy = if (location.hasAccuracy()) location.accuracy else 0f
        if (!recoveringFromGpsOff && lastSavedLat != null && (now - lastSavedEpochMs) < 30_000L) {
            val maxAllowedAccuracy = if (currentMode == TrackingMode.DRIVING) 45f else 65f
            if (accuracy > maxAllowedAccuracy) return
        }

        val speedKmh = (location.speed * 3.6f).coerceAtLeast(0f)
        val battery = deviceStatusMonitor.getBatterySnapshot()
        val lowBattery = battery.percent <= LOW_BATTERY_THRESHOLD_PCT && !battery.isCharging

        // 3-tier adaptive cadence + low-battery power-saver switching
        val desiredMode = when {
            lowBattery && speedKmh >= WALKING_SPEED_THRESHOLD_KMH -> {
                stillSinceEpochMs = null
                TrackingMode.LOW_BATT_MOVING
            }
            lowBattery -> {
                val firstStill = stillSinceEpochMs ?: now.also { stillSinceEpochMs = it }
                if ((now - firstStill) < STILL_DOWNGRADE_AFTER_MS) TrackingMode.LOW_BATT_MOVING
                else TrackingMode.LOW_BATT_STILL
            }
            speedKmh >= DRIVING_SPEED_THRESHOLD_KMH -> {
                stillSinceEpochMs = null
                TrackingMode.DRIVING
            }
            speedKmh >= WALKING_SPEED_THRESHOLD_KMH -> {
                stillSinceEpochMs = null
                TrackingMode.WALKING
            }
            else -> {
                val firstStill = stillSinceEpochMs ?: now.also { stillSinceEpochMs = it }
                if ((now - firstStill) < STILL_DOWNGRADE_AFTER_MS) {
                    if (currentMode == TrackingMode.DRIVING) TrackingMode.DRIVING else TrackingMode.WALKING
                } else {
                    TrackingMode.STILL
                }
            }
        }

        if (desiredMode != currentMode) {
            requestLocationUpdates(desiredMode)
        }

        // Stationary jitter filter: skip duplicate still points (<10m drift within 2.5 min)
        // NEVER skip when recovering from GPS-off so others immediately see "Live" again!
        val prevLat = lastSavedLat
        val prevLng = lastSavedLng
        if (!recoveringFromGpsOff && prevLat != null && prevLng != null && speedKmh < 2f && (now - lastSavedEpochMs) < STILL_INTERVAL_MS) {
            val driftM = com.example.familytracker.domain.RouteTimelineBuilder.haversineMeters(
                prevLat,
                prevLng,
                location.latitude,
                location.longitude
            )
            if (driftM < 10.0) return
        }

        // Compute bearing from previous coordinate if hardware bearing is missing while moving
        val computedBearing = when {
            location.hasBearing() && location.bearing != 0f -> location.bearing
            prevLat != null && prevLng != null && speedKmh >= 2.5f ->
                computeBearingDegrees(prevLat, prevLng, location.latitude, location.longitude)
            else -> 0f
        }

        lastSavedLat = location.latitude
        lastSavedLng = location.longitude
        lastSavedEpochMs = now
        lastUploadedStatus = "live"

        val session = familyRepository.sessionState.value
        val dateIso = isoDateFormatter.format(Instant.ofEpochMilli(now))

        val entity = LocationPointEntity(
            familyId = session.familyId.ifBlank { "local_family" },
            uid = session.currentUserUid.ifBlank { "local_user" },
            lat = location.latitude,
            lng = location.longitude,
            speedKmh = speedKmh,
            bearingDegrees = computedBearing,
            accuracyMeters = accuracy,
            batteryPercent = battery.percent,
            isCharging = battery.isCharging,
            timestampEpochMs = now,
            dateIso = dateIso,
            status = "live",
            uploaded = false
        )

        serviceScope.launch {
            locationDao.insertPendingPoint(entity)

            // Phase 4: immediate upload when online, WorkManager fallback when offline
            if (connectivityMonitor.isOnlineNow()) {
                val outcome = locationSyncManager.syncPendingLocations()
                if (outcome == SyncOutcome.RETRY_LATER) {
                    syncScheduler.enqueuePendingUpload()
                }
            } else {
                syncScheduler.enqueuePendingUpload()
            }

            val queued = locationDao.observePendingUploadCount().first()
            lastQueuedCount = queued

            val speedLabel = if (speedKmh < 2f) "Still" else "${speedKmh.roundToInt()} km/h"
            val cadenceLabel = when (currentMode) {
                TrackingMode.DRIVING -> "Live 4s"
                TrackingMode.WALKING -> "Active 8s"
                TrackingMode.STILL -> "Still saver"
                TrackingMode.LOW_BATT_MOVING, TrackingMode.LOW_BATT_STILL -> "Low-batt saver"
            }
            val syncLabel = if (queued == 0) "Synced live" else "$queued queued offline"
            lastNotificationStatus = "$speedLabel · ${battery.percent}% battery · $syncLabel ($cadenceLabel)"
            updateNotification(lastNotificationStatus, allowPauseAction = !session.isChildSession)
        }
    }

    private fun computeBearingDegrees(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val phi1 = Math.toRadians(lat1)
        val phi2 = Math.toRadians(lat2)
        val dLambda = Math.toRadians(lng2 - lng1)
        val y = sin(dLambda) * cos(phi2)
        val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
        return ((Math.toDegrees(atan2(y, x)) + 360.0) % 360.0).toFloat()
    }

    private fun recordStatusOnlyPoint(status: String, onlyIfHasCoordinates: Boolean = false) {
        serviceScope.launch {
            val latest = locationDao.observeLatestLocalPoint().first()
            val remoteMe = familyRepository.members.value.find { it.isCurrentUser }
            val lat = when {
                latest != null && (latest.lat != 0.0 || latest.lng != 0.0) -> latest.lat
                remoteMe != null && (remoteMe.lat != 0.0 || remoteMe.lng != 0.0) -> remoteMe.lat
                else -> 0.0
            }
            val lng = when {
                latest != null && (latest.lat != 0.0 || latest.lng != 0.0) -> latest.lng
                remoteMe != null && (remoteMe.lat != 0.0 || remoteMe.lng != 0.0) -> remoteMe.lng
                else -> 0.0
            }
            if (onlyIfHasCoordinates && lat == 0.0 && lng == 0.0) return@launch

            val battery = deviceStatusMonitor.getBatterySnapshot()
            val session = familyRepository.sessionState.value
            val now = System.currentTimeMillis()
            lastUploadedStatus = status
            val entity = LocationPointEntity(
                familyId = session.familyId.ifBlank { "local_family" },
                uid = session.currentUserUid.ifBlank { "local_user" },
                lat = lat,
                lng = lng,
                speedKmh = 0f,
                bearingDegrees = 0f,
                accuracyMeters = 0f,
                batteryPercent = battery.percent,
                isCharging = battery.isCharging,
                timestampEpochMs = now,
                dateIso = isoDateFormatter.format(Instant.ofEpochMilli(now)),
                status = status,
                uploaded = false
            )
            locationDao.insertPendingPoint(entity)
            if (connectivityMonitor.isOnlineNow()) {
                val outcome = locationSyncManager.syncPendingLocations()
                if (outcome == SyncOutcome.RETRY_LATER) {
                    syncScheduler.enqueuePendingUpload()
                }
            } else {
                syncScheduler.enqueuePendingUpload()
            }
        }
    }

    private fun startForegroundNotification(contentText: String, allowPauseAction: Boolean) {
        val notification = buildNotification(contentText, allowPauseAction)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            ServiceCompat.startForeground(
                this,
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(contentText: String, allowPauseAction: Boolean) {
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        nm.notify(NOTIFICATION_ID, buildNotification(contentText, allowPauseAction))
    }

    private fun buildNotification(contentText: String, allowPauseAction: Boolean): Notification {
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPendingIntent = PendingIntent.getActivity(
            this,
            100,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_launcher_foreground)
            .setContentTitle("FamShare · Sharing location")
            .setContentText(contentText)
            .setStyle(NotificationCompat.BigTextStyle().bigText(contentText))
            .setOngoing(true)
            .setSilent(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setContentIntent(contentPendingIntent)

        if (allowPauseAction) {
            val pauseIntent = Intent(this, LocationTrackingService::class.java).apply {
                action = ACTION_PAUSE_SHARING
            }
            val pausePendingIntent = PendingIntent.getService(
                this,
                101,
                pauseIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            builder.addAction(
                0,
                "Pause sharing",
                pausePendingIntent
            )
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        val nm = getSystemService(NOTIFICATION_SERVICE) as? NotificationManager ?: return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Live Location Sharing",
            NotificationManager.IMPORTANCE_LOW
        ).apply {
            description = "Persistent indicator shown whenever FamShare is sharing your location."
            setShowBadge(false)
        }
        nm.createNotificationChannel(channel)
    }

    private fun stopTrackingAndSelf() {
        runCatching { fusedClient.removeLocationUpdates(locationCallback) }
        serviceController.markRunning(false)
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { fusedClient.removeLocationUpdates(locationCallback) }
        serviceController.markRunning(false)
        serviceScope.cancel()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    companion object {
        const val CHANNEL_ID = "famshare_location_sharing"
        const val NOTIFICATION_ID = 4001

        const val ACTION_START = "com.example.familytracker.action.START_TRACKING"
        const val ACTION_STOP = "com.example.familytracker.action.STOP_TRACKING"
        const val ACTION_PAUSE_SHARING = "com.example.familytracker.action.PAUSE_SHARING"

        private const val DRIVING_INTERVAL_MS = 4_000L
        private const val DRIVING_MIN_INTERVAL_MS = 2_500L
        private const val DRIVING_MIN_DISTANCE_M = 5f

        private const val WALKING_INTERVAL_MS = 8_000L
        private const val WALKING_MIN_INTERVAL_MS = 5_000L
        private const val WALKING_MIN_DISTANCE_M = 5f

        private const val STILL_INTERVAL_MS = 150_000L
        private const val STILL_MIN_INTERVAL_MS = 60_000L
        private const val STILL_MIN_DISTANCE_M = 20f

        private const val DRIVING_SPEED_THRESHOLD_KMH = 12f
        private const val WALKING_SPEED_THRESHOLD_KMH = 3f
        private const val STILL_DOWNGRADE_AFTER_MS = 90_000L
        private const val LOW_BATTERY_THRESHOLD_PCT = 15
        private const val LOW_BATT_MOVING_MS = 45_000L
        private const val LOW_BATT_STILL_MS = 300_000L
    }
}
