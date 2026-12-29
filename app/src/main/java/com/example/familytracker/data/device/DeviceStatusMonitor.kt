package com.example.familytracker.data.device

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.location.LocationManager
import android.os.BatteryManager
import android.os.Build
import android.os.PowerManager
import androidx.core.content.ContextCompat
import com.example.familytracker.domain.model.PermissionGrantStatus
import com.example.familytracker.domain.model.PermissionStepId
import com.example.familytracker.domain.model.PermissionStepItem
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import javax.inject.Inject
import javax.inject.Singleton

data class BatterySnapshot(
    val percent: Int,
    val isCharging: Boolean
)

@Singleton
class DeviceStatusMonitor @Inject constructor(
    @ApplicationContext private val context: Context
) {

    fun hasFineLocation(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCoarseLocation(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasAnyLocationPermission(): Boolean = hasFineLocation() || hasCoarseLocation()

    fun hasBackgroundLocation(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) return hasFineLocation()
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_BACKGROUND_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNotificationPermission(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return true
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.POST_NOTIFICATIONS
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun isIgnoringBatteryOptimizations(): Boolean {
        val pm = context.getSystemService(Context.POWER_SERVICE) as? PowerManager ?: return true
        return pm.isIgnoringBatteryOptimizations(context.packageName)
    }

    fun isSystemLocationEnabled(): Boolean {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            lm.isLocationEnabled
        } else {
            @Suppress("DEPRECATION")
            lm.isProviderEnabled(LocationManager.GPS_PROVIDER) ||
                lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)
        }
    }

    fun getBatterySnapshot(): BatterySnapshot {
        val intent = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))
            ?: return BatterySnapshot(percent = 100, isCharging = false)

        val level = intent.getIntExtra(BatteryManager.EXTRA_LEVEL, -1)
        val scale = intent.getIntExtra(BatteryManager.EXTRA_SCALE, -1)
        val percent = if (level >= 0 && scale > 0) {
            ((level * 100f) / scale).toInt().coerceIn(0, 100)
        } else {
            100
        }
        val status = intent.getIntExtra(BatteryManager.EXTRA_STATUS, -1)
        val charging = status == BatteryManager.BATTERY_STATUS_CHARGING ||
            status == BatteryManager.BATTERY_STATUS_FULL

        return BatterySnapshot(percent = percent, isCharging = charging)
    }

    fun observeSystemLocationEnabled(): Flow<Boolean> = callbackFlow {
        trySend(isSystemLocationEnabled())

        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                trySend(isSystemLocationEnabled())
            }
        }
        val filter = IntentFilter(LocationManager.PROVIDERS_CHANGED_ACTION).apply {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                addAction(LocationManager.MODE_CHANGED_ACTION)
            }
        }
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )

        awaitClose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }.distinctUntilChanged()

    fun buildRealPermissionSteps(): List<PermissionStepItem> {
        val locationOn = isSystemLocationEnabled()
        val fineGranted = hasFineLocation()
        val bgGranted = hasBackgroundLocation()
        val notifGranted = hasNotificationPermission()
        val batteryUnrestricted = isIgnoringBatteryOptimizations()

        val fineStatus = when {
            !fineGranted -> PermissionGrantStatus.NEEDED
            !locationOn -> PermissionGrantStatus.LOCATION_DISABLED
            else -> PermissionGrantStatus.GRANTED
        }

        return listOf(
            PermissionStepItem(
                id = PermissionStepId.FINE_LOCATION,
                stepNumber = 1,
                title = "Precise Location",
                explanation = "Lets your family see which street or school gate you are at instead of an approximate city circle.",
                privacyNote = "Only shared with members inside your private family group. FamShare never forces GPS on.",
                actionLabel = if (!fineGranted) "Allow precise location" else "Open GPS settings",
                status = fineStatus
            ),
            PermissionStepItem(
                id = PermissionStepId.BACKGROUND_LOCATION,
                stepNumber = 2,
                title = "Background Location (\"Allow all the time\")",
                explanation = "Keeps your live marker updated when your phone is locked in your pocket or backpack during commutes.",
                privacyNote = "A persistent notification is always visible whenever background sharing is active.",
                actionLabel = "Enable all-the-time access",
                status = if (bgGranted) PermissionGrantStatus.GRANTED else PermissionGrantStatus.NEEDED
            ),
            PermissionStepItem(
                id = PermissionStepId.NOTIFICATIONS,
                stepNumber = 3,
                title = "Sharing Status Notification",
                explanation = "Required by Android and our no-hidden-tracking policy so you always see when location sharing is running.",
                privacyNote = "Includes a quick 'Pause' action button for adults right inside the notification.",
                actionLabel = "Allow notifications",
                status = if (notifGranted) PermissionGrantStatus.GRANTED else PermissionGrantStatus.NEEDED
            ),
            PermissionStepItem(
                id = PermissionStepId.BATTERY_OPTIMIZATION,
                stepNumber = 4,
                title = "Unrestricted Battery Usage",
                explanation = "Prevents aggressive OEM battery savers from stopping the location service during long drives.",
                privacyNote = "FamShare adapts automatically—updating every 10–15s while moving and every 3 min when still.",
                actionLabel = "Allow unrestricted battery",
                status = if (batteryUnrestricted) PermissionGrantStatus.GRANTED else PermissionGrantStatus.NEEDED
            )
        )
    }
}
