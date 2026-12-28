package com.example.familytracker.service

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.example.familytracker.data.device.DeviceStatusMonitor
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class LocationServiceController @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deviceStatusMonitor: DeviceStatusMonitor
) {
    private val _isTrackingRunning = MutableStateFlow(false)
    val isTrackingRunning: StateFlow<Boolean> = _isTrackingRunning.asStateFlow()

    fun startTracking(): Boolean {
        if (!deviceStatusMonitor.hasAnyLocationPermission()) {
            return false
        }
        val intent = Intent(context, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_START
        }
        return runCatching {
            ContextCompat.startForegroundService(context, intent)
            true
        }.getOrDefault(false)
    }

    fun stopTracking() {
        val intent = Intent(context, LocationTrackingService::class.java).apply {
            action = LocationTrackingService.ACTION_STOP
        }
        runCatching {
            context.stopService(intent)
        }
        _isTrackingRunning.value = false
    }

    internal fun markRunning(running: Boolean) {
        _isTrackingRunning.value = running
    }
}
