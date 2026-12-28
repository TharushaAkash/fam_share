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
import com.google.android.gms.location.LocationCallback
import com.google.android.gms.location.LocationRequest
import com.google.android.gms.location.LocationResult
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import javax.inject.Inject
import kotlin.math.roundToInt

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

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private lateinit var fusedClient: FusedLocationProviderClient

    private var currentCadenceFast = true
    private var currentLowBatteryMode = false
    private var stillSinceEpochMs: Long? = null
    private var lastSavedLat: Double? = null
    private var lastSavedLng: Double? = null
    private var lastSavedEpochMs: Long = 0L
    private var lastQueuedCount = 0
    private var lastNotificationStatus = "Starting live location sharing..."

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

        // Observe system GPS toggle (never force GPS on — transparently reflect status)
        serviceScope.launch {
            deviceStatusMonitor.observeSystemLocationEnabled().collect { enabled ->
                val allowPause = !familyRepository.sessionState.value.isChildSession
                if (!enabled) {
                    lastNotificationStatus = "System GPS is turned off · Waiting"
                    updateNotification(lastNotificationStatus, allowPause)
                    recordStatusOnlyPoint("location_off")
                } else {
                    lastNotificationStatus = "Sharing live location · Active"
                    updateNotification(lastNotificationStatus, allowPause)
                }
            }
        }

        // Observe Room pending queue count for notification visibility
        serviceScope.launch {
            locationDao.observePendingUploadCount().collect { count ->
                lastQueuedCount = count
            }
        }

        requestLocationUpdates(fastMode = true)
        return START_STICKY
    }

    @SuppressLint("MissingPermission")
    private fun requestLocationUpdates(fastMode: Boolean, lowBatteryMode: Boolean = currentLowBatteryMode) {
        if (!deviceStatusMonitor.hasAnyLocationPermission()) return

        currentCadenceFast = fastMode
        currentLowBatteryMode = lowBatteryMode

        val request = when {
            lowBatteryMode && fastMode -> {
                // Low-battery (<15%) moving saver: balanced accuracy every 60s
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, LOW_BATT_MOVING_MS)
                    .setMinUpdateIntervalMillis(30_000L)
                    .setMinUpdateDistanceMeters(25f)
                    .build()
            }
            lowBatteryMode -> {
                // Low-battery (<15%) still saver: every 5 minutes
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, LOW_BATT_STILL_MS)
                    .setMinUpdateIntervalMillis(120_000L)
                    .setMinUpdateDistanceMeters(50f)
                    .build()
            }
            fastMode -> {
                // Normal moving cadence: 10–15 s for smooth live tracking
                LocationRequest.Builder(Priority.PRIORITY_HIGH_ACCURACY, FAST_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(FAST_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(FAST_MIN_DISTANCE_M)
                    .build()
            }
            else -> {
                // Normal still cadence: every ~3 minutes to protect battery & cloud quota
                LocationRequest.Builder(Priority.PRIORITY_BALANCED_POWER_ACCURACY, STILL_INTERVAL_MS)
                    .setMinUpdateIntervalMillis(STILL_MIN_INTERVAL_MS)
                    .setMinUpdateDistanceMeters(STILL_MIN_DISTANCE_M)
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

    private fun handleNewLocation(location: Location) {
        val now = System.currentTimeMillis()
        val speedKmh = (location.speed * 3.6f).coerceAtLeast(0f)
        val isMovingFast = speedKmh >= MOVING_SPEED_THRESHOLD_KMH
        val battery = deviceStatusMonitor.getBatterySnapshot()
        val lowBattery = battery.percent <= LOW_BATTERY_THRESHOLD_PCT && !battery.isCharging

        // Adaptive cadence + low-battery power-saver switching
        val desiredFast = if (isMovingFast) {
            stillSinceEpochMs = null
            true
        } else {
            val firstStill = stillSinceEpochMs ?: now.also { stillSinceEpochMs = it }
            (now - firstStill) < STILL_DOWNGRADE_AFTER_MS
        }

        if (desiredFast != currentCadenceFast || lowBattery != currentLowBatteryMode) {
            requestLocationUpdates(fastMode = desiredFast, lowBatteryMode = lowBattery)
        }

        // Stationary jitter filter: skip duplicate still points (<12m drift within 3 min) to save battery & quota
        val prevLat = lastSavedLat
        val prevLng = lastSavedLng
        if (prevLat != null && prevLng != null && speedKmh < 2f && (now - lastSavedEpochMs) < STILL_INTERVAL_MS) {
            val driftM = com.example.familytracker.domain.RouteTimelineBuilder.haversineMeters(
                prevLat,
                prevLng,
                location.latitude,
                location.longitude
            )
            if (driftM < 12.0) return
        }

        lastSavedLat = location.latitude
        lastSavedLng = location.longitude
        lastSavedEpochMs = now

        val session = familyRepository.sessionState.value
        val dateIso = isoDateFormatter.format(Instant.ofEpochMilli(now))

        val entity = LocationPointEntity(
            familyId = session.familyId.ifBlank { "local_family" },
            uid = session.currentUserUid.ifBlank { "local_user" },
            lat = location.latitude,
            lng = location.longitude,
            speedKmh = speedKmh,
            bearingDegrees = if (location.hasBearing()) location.bearing else 0f,
            accuracyMeters = if (location.hasAccuracy()) location.accuracy else 0f,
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
            val cadenceLabel = if (currentCadenceFast) "12s cadence" else "3m battery-saver"
            val syncLabel = if (queued == 0) "Synced live" else "$queued queued offline"
            lastNotificationStatus = "$speedLabel · ${battery.percent}% battery · $syncLabel ($cadenceLabel)"
            updateNotification(lastNotificationStatus, allowPauseAction = !session.isChildSession)
        }
    }

    private fun recordStatusOnlyPoint(status: String) {
        serviceScope.launch {
            val latest = locationDao.observeLatestLocalPoint().first()
            val battery = deviceStatusMonitor.getBatterySnapshot()
            val session = familyRepository.sessionState.value
            val now = System.currentTimeMillis()
            val entity = LocationPointEntity(
                familyId = session.familyId.ifBlank { "local_family" },
                uid = session.currentUserUid.ifBlank { "local_user" },
                lat = latest?.lat ?: 0.0,
                lng = latest?.lng ?: 0.0,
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

        private const val FAST_INTERVAL_MS = 12_000L
        private const val FAST_MIN_INTERVAL_MS = 8_000L
        private const val FAST_MIN_DISTANCE_M = 10f

        private const val STILL_INTERVAL_MS = 180_000L
        private const val STILL_MIN_INTERVAL_MS = 60_000L
        private const val STILL_MIN_DISTANCE_M = 35f

        private const val MOVING_SPEED_THRESHOLD_KMH = 5f
        private const val STILL_DOWNGRADE_AFTER_MS = 120_000L
        private const val LOW_BATTERY_THRESHOLD_PCT = 15
        private const val LOW_BATT_MOVING_MS = 60_000L
        private const val LOW_BATT_STILL_MS = 300_000L
    }
}
