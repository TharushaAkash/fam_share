package com.example.familytracker.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.data.sync.SyncScheduler
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Restarts transparent foreground location sharing after device reboot or APK update
 * ONLY when location permission is granted and the user has not paused sharing.
 */
@AndroidEntryPoint
class BootCompletedReceiver : BroadcastReceiver() {

    @Inject
    lateinit var deviceStatusMonitor: DeviceStatusMonitor

    @Inject
    lateinit var familyRepository: FamilyRepository

    @Inject
    lateinit var serviceController: LocationServiceController

    @Inject
    lateinit var syncScheduler: SyncScheduler

    override fun onReceive(context: Context, intent: Intent) {
        val action = intent.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != Intent.ACTION_LOCKED_BOOT_COMPLETED &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED
        ) {
            return
        }

        val pendingResult = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                // Allow DataStore & auth session to hydrate briefly after boot
                delay(1500L)
                syncScheduler.ensureDailyCleanupScheduled()
                syncScheduler.enqueuePendingUpload()

                val session = familyRepository.sessionState.value
                val shouldShare = deviceStatusMonitor.hasAnyLocationPermission() &&
                    (!session.isSharingPaused || session.isChildSession)

                if (shouldShare) {
                    serviceController.startTracking()
                }
            } finally {
                pendingResult.finish()
            }
        }
    }
}
