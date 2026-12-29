package com.example.familytracker.ui.screens.settings

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ExitToApp
import androidx.compose.material.icons.automirrored.rounded.Logout
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.CameraAlt
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DeleteForever
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.InstallMobile
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsSuggest
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.SystemUpdate
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familytracker.BuildConfig
import com.example.familytracker.data.device.ConnectivityMonitor
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.device.PlaceNameResolver
import com.example.familytracker.data.device.ProfilePhotoProcessor
import com.example.familytracker.data.local.dao.LocationDao
import com.example.familytracker.data.local.entity.LocationPointEntity
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.data.sync.LocationSyncManager
import com.example.familytracker.data.sync.SyncOutcome
import com.example.familytracker.data.sync.SyncScheduler
import com.example.familytracker.data.update.AppReleaseInfo
import com.example.familytracker.data.update.AppUpdateManager
import com.example.familytracker.data.update.AppUpdateUiState
import com.example.familytracker.domain.model.AppThemeMode
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.UserSessionState
import com.example.familytracker.service.LocationServiceController
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.InAppDownloadProgressView
import com.example.familytracker.ui.components.MemberAvatar
import com.example.familytracker.ui.components.MemberStatusPill
import com.example.familytracker.ui.components.PrimaryButton
import com.example.familytracker.ui.components.RoleBadge
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.SecondaryButton
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.components.formatSizeMb
import com.example.familytracker.ui.theme.BrandAccent
import com.example.familytracker.ui.theme.BrandPrimary
import com.example.familytracker.ui.theme.BrandPrimaryDeep
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import com.example.familytracker.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.io.File
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val serviceController: LocationServiceController,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val placeNameResolver: PlaceNameResolver,
    private val connectivityMonitor: ConnectivityMonitor,
    private val locationSyncManager: LocationSyncManager,
    private val syncScheduler: SyncScheduler,
    private val appUpdateManager: AppUpdateManager,
    private val locationDao: LocationDao
) : ViewModel() {
    val session = repository.sessionState
    val isTrackingRunning: StateFlow<Boolean> = serviceController.isTrackingRunning
    val isOnline: StateFlow<Boolean> = connectivityMonitor
        .observeIsOnline()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), connectivityMonitor.isOnlineNow())
    val isSyncing: StateFlow<Boolean> = locationSyncManager.isSyncing
    val lastSyncEpochMs: StateFlow<Long?> = locationSyncManager.lastSyncEpochMs
    val pendingRoomPoints: StateFlow<Int> = locationDao
        .observePendingUploadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)
    val latestLocalPoint: StateFlow<LocationPointEntity?> = locationDao
        .observeLatestLocalPoint()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    // Overlay real-time local GPS & battery status onto current user so Settings never shows stale GPS OFF
    val members: StateFlow<List<FamilyMember>> = combine(
        repository.members,
        latestLocalPoint,
        deviceStatusMonitor.observeSystemLocationEnabled(),
        repository.sessionState
    ) { list, localPoint, gpsOn, sess ->
        val battery = deviceStatusMonitor.getBatterySnapshot()
        list.map { member ->
            if (!member.isCurrentUser) member
            else {
                val effectiveStatus = when {
                    sess.isSharingPaused -> MemberStatus.PAUSED
                    !gpsOn -> MemberStatus.LOCATION_OFF
                    !deviceStatusMonitor.hasAnyLocationPermission() -> MemberStatus.LOCATION_OFF
                    else -> MemberStatus.LIVE
                }
                val hasRealLocalCoord = localPoint != null && (localPoint.lat != 0.0 || localPoint.lng != 0.0)
                member.copy(
                    lat = if (hasRealLocalCoord) localPoint.lat else member.lat,
                    lng = if (hasRealLocalCoord) localPoint.lng else member.lng,
                    batteryPercent = battery.percent,
                    isCharging = battery.isCharging,
                    status = effectiveStatus
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.members.value)

    val updateState: StateFlow<AppUpdateUiState> = appUpdateManager.uiState

    var isUpdatingPhoto by mutableStateOf(false)
        private set

    var isSettingHome by mutableStateOf(false)
        private set

    var isDeletingHistory by mutableStateOf(false)
        private set

    var photoError by mutableStateOf<String?>(null)
        private set

    var actionSuccessMessage by mutableStateOf<String?>(null)
        private set

    fun clearActionSuccessMessage() {
        actionSuccessMessage = null
    }

    @android.annotation.SuppressLint("MissingPermission")
    fun setCurrentLocationAsHome(context: Context) {
        viewModelScope.launch {
            isSettingHome = true
            photoError = null
            actionSuccessMessage = null

            val local = latestLocalPoint.value
            val currentMe = members.value.find { it.isCurrentUser }

            val candidateLat = when {
                local != null && (local.lat != 0.0 || local.lng != 0.0) -> local.lat
                currentMe != null && (currentMe.lat != 0.0 || currentMe.lng != 0.0) -> currentMe.lat
                else -> null
            }
            val candidateLng = when {
                local != null && (local.lat != 0.0 || local.lng != 0.0) -> local.lng
                currentMe != null && (currentMe.lat != 0.0 || currentMe.lng != 0.0) -> currentMe.lng
                else -> null
            }

            if (candidateLat != null && candidateLng != null) {
                val label = placeNameResolver.resolvePlaceName(candidateLat, candidateLng)
                repository.setHomeLocation(candidateLat, candidateLng, label)
                actionSuccessMessage = "Home location saved (${label ?: "%.4f, %.4f".format(candidateLat, candidateLng)})."
                isSettingHome = false
                return@launch
            }

            if (!deviceStatusMonitor.hasAnyLocationPermission() || !deviceStatusMonitor.isSystemLocationEnabled()) {
                photoError = "Turn on GPS and grant location permission to set your current location as Home."
                isSettingHome = false
                return@launch
            }

            // Fallback: request a fresh single GPS fix directly from FusedLocationProviderClient
            val fused = com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(context)
            fused.getCurrentLocation(com.google.android.gms.location.Priority.PRIORITY_HIGH_ACCURACY, null)
                .addOnSuccessListener { loc ->
                    viewModelScope.launch {
                        if (loc != null) {
                            val label = placeNameResolver.resolvePlaceName(loc.latitude, loc.longitude)
                            repository.setHomeLocation(loc.latitude, loc.longitude, label)
                            actionSuccessMessage = "Home location saved (${label ?: "%.4f, %.4f".format(loc.latitude, loc.longitude)})."
                        } else {
                            photoError = "Could not get a GPS fix yet. Step near a window or wait a few seconds and try again."
                        }
                        isSettingHome = false
                    }
                }
                .addOnFailureListener {
                    photoError = "Could not read current location. Please try again."
                    isSettingHome = false
                }
        }
    }

    fun clearHomeLocation() {
        viewModelScope.launch {
            repository.clearHomeLocation()
            actionSuccessMessage = "Home location cleared."
        }
    }

    fun deleteMyRouteHistory() {
        viewModelScope.launch {
            isDeletingHistory = true
            photoError = null
            actionSuccessMessage = null
            repository.clearMyRouteHistory().fold(
                onSuccess = {
                    actionSuccessMessage = "Your route history has been permanently deleted."
                },
                onFailure = { err ->
                    photoError = err.message ?: "Could not delete route history. Check your internet connection."
                }
            )
            isDeletingHistory = false
        }
    }

    fun onProfilePhotoPicked(context: Context, uri: Uri) {
        viewModelScope.launch {
            isUpdatingPhoto = true
            photoError = null
            val encoded = ProfilePhotoProcessor.encodeGalleryUriToDataUri(context, uri)
            encoded.fold(
                onSuccess = { dataUri ->
                    repository.updateProfilePhoto(dataUri).onFailure { err ->
                        photoError = err.message ?: "Could not save profile photo."
                    }
                },
                onFailure = { err ->
                    photoError = err.message ?: "Could not process selected photo."
                }
            )
            isUpdatingPhoto = false
        }
    }

    fun clearPhotoError() {
        photoError = null
    }

    fun checkForUpdates() = appUpdateManager.checkForUpdates(silentIfUpToDate = false)
    fun downloadUpdate(release: AppReleaseInfo) = appUpdateManager.startInAppDownload(release)
    fun cancelUpdateDownload() = appUpdateManager.cancelDownload()
    fun installUpdateApk(file: File) {
        appUpdateManager.launchApkInstaller(file)
    }

    fun syncNow() {
        viewModelScope.launch {
            val result = locationSyncManager.syncPendingLocations()
            if (result != SyncOutcome.SUCCESS) {
                syncScheduler.enqueuePendingUpload()
            }
        }
    }

    fun setSharingPaused(paused: Boolean) {
        viewModelScope.launch {
            repository.setSharingPaused(paused)
            if (paused) {
                serviceController.stopTracking()
            } else if (deviceStatusMonitor.hasAnyLocationPermission()) {
                serviceController.startTracking()
            }
        }
    }

    fun startTrackingNow() {
        if (!repository.sessionState.value.isSharingPaused && deviceStatusMonitor.hasAnyLocationPermission()) {
            serviceController.startTracking()
        }
    }

    fun setHistoryVisible(visible: Boolean) {
        viewModelScope.launch { repository.setHistoryVisible(visible) }
    }

    fun setThemeMode(mode: AppThemeMode) {
        viewModelScope.launch { repository.setThemeMode(mode) }
    }

    fun signOut(onSignedOut: () -> Unit) {
        viewModelScope.launch {
            serviceController.stopTracking()
            repository.signOut()
            onSignedOut()
        }
    }

    fun leaveFamily(onLeftFamily: () -> Unit) {
        viewModelScope.launch {
            serviceController.stopTracking()
            repository.leaveFamily()
            onLeftFamily()
        }
    }

    fun deleteFamily(onDeleted: () -> Unit) {
        viewModelScope.launch {
            photoError = null
            serviceController.stopTracking()
            val result = repository.deleteFamily()
            result.fold(
                onSuccess = { onDeleted() },
                onFailure = { err ->
                    photoError = err.message ?: "Could not delete family group. Make sure delete_family_group SQL is run in Supabase."
                }
            )
        }
    }

    fun resetPreviewState() {
        viewModelScope.launch { repository.setPreviewState(ScreenPreviewState.LIVE) }
    }
}

@Composable
fun SettingsRoute(
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit,
    onSignedOut: () -> Unit,
    onLeftFamily: () -> Unit,
    onReplayOnboarding: () -> Unit,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val isTrackingRunning by viewModel.isTrackingRunning.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val isSyncing by viewModel.isSyncing.collectAsStateWithLifecycle()
    val lastSyncEpochMs by viewModel.lastSyncEpochMs.collectAsStateWithLifecycle()
    val pendingRoomPoints by viewModel.pendingRoomPoints.collectAsStateWithLifecycle()
    val latestLocalPoint by viewModel.latestLocalPoint.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()

    val currentUser = members.find { it.isCurrentUser }

    val photoPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia()
    ) { uri ->
        if (uri != null) {
            viewModel.onProfilePhotoPicked(context, uri)
        }
    }

    SettingsScreen(
        session = session,
        currentUser = currentUser,
        isTrackingRunning = isTrackingRunning,
        isOnline = isOnline,
        isSyncing = isSyncing,
        lastSyncEpochMs = lastSyncEpochMs,
        pendingRoomPoints = pendingRoomPoints,
        latestLocalPoint = latestLocalPoint,
        updateState = updateState,
        isUpdatingPhoto = viewModel.isUpdatingPhoto,
        isSettingHome = viewModel.isSettingHome,
        isDeletingHistory = viewModel.isDeletingHistory,
        photoError = viewModel.photoError,
        actionSuccessMessage = viewModel.actionSuccessMessage,
        onPickProfilePhoto = {
            photoPickerLauncher.launch(
                PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly)
            )
        },
        onDismissPhotoError = viewModel::clearPhotoError,
        onDismissSuccessMessage = viewModel::clearActionSuccessMessage,
        onSetCurrentLocationAsHome = { viewModel.setCurrentLocationAsHome(context) },
        onClearHomeLocation = viewModel::clearHomeLocation,
        onDeleteMyRouteHistory = viewModel::deleteMyRouteHistory,
        onCheckForUpdates = viewModel::checkForUpdates,
        onDownloadUpdate = viewModel::downloadUpdate,
        onCancelDownload = viewModel::cancelUpdateDownload,
        onInstallUpdate = viewModel::installUpdateApk,
        onBack = onBack,
        onOpenPermissions = onOpenPermissions,
        onStartTrackingNow = viewModel::startTrackingNow,
        onSyncNow = viewModel::syncNow,
        onSetSharingPaused = viewModel::setSharingPaused,
        onSetHistoryVisible = viewModel::setHistoryVisible,
        onSetThemeMode = viewModel::setThemeMode,
        onSignOut = { viewModel.signOut(onSignedOut) },
        onLeaveFamily = { viewModel.leaveFamily(onLeftFamily) },
        onDeleteFamily = { viewModel.deleteFamily(onLeftFamily) },
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun SettingsScreen(
    session: UserSessionState,
    onBack: () -> Unit,
    onOpenPermissions: () -> Unit,
    onSetSharingPaused: (Boolean) -> Unit,
    onSetHistoryVisible: (Boolean) -> Unit,
    onSetThemeMode: (AppThemeMode) -> Unit,
    onSignOut: () -> Unit,
    onLeaveFamily: () -> Unit,
    modifier: Modifier = Modifier,
    onDeleteFamily: () -> Unit = {},
    currentUser: FamilyMember? = null,
    isTrackingRunning: Boolean = false,
    isOnline: Boolean = true,
    isSyncing: Boolean = false,
    lastSyncEpochMs: Long? = null,
    pendingRoomPoints: Int = 0,
    latestLocalPoint: LocationPointEntity? = null,
    updateState: AppUpdateUiState = AppUpdateUiState.Idle,
    isUpdatingPhoto: Boolean = false,
    isSettingHome: Boolean = false,
    isDeletingHistory: Boolean = false,
    photoError: String? = null,
    actionSuccessMessage: String? = null,
    onPickProfilePhoto: () -> Unit = {},
    onDismissPhotoError: () -> Unit = {},
    onDismissSuccessMessage: () -> Unit = {},
    onSetCurrentLocationAsHome: () -> Unit = {},
    onClearHomeLocation: () -> Unit = {},
    onDeleteMyRouteHistory: () -> Unit = {},
    onCheckForUpdates: () -> Unit = {},
    onDownloadUpdate: (AppReleaseInfo) -> Unit = {},
    onCancelDownload: () -> Unit = {},
    onInstallUpdate: (File) -> Unit = {},
    onStartTrackingNow: () -> Unit = {},
    onSyncNow: () -> Unit = {},
    onResetPreviewState: () -> Unit = {}
) {
    val context = LocalContext.current
    var showSignOutDialog by remember { mutableStateOf(false) }
    var showLeaveFamilyDialog by remember { mutableStateOf(false) }
    var showDeleteFamilyDialog by remember { mutableStateOf(false) }
    var showDeleteHistoryDialog by remember { mutableStateOf(false) }
    val ext = FamTheme.colors

    if (showDeleteHistoryDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteHistoryDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete route history?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "This permanently deletes all of your saved 30-day route history from both the cloud and this phone. Your live location sharing will continue normally.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteHistoryDialog = false
                        onDeleteMyRouteHistory()
                    }
                ) {
                    Text(
                        "Delete history",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteHistoryDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    if (showDeleteFamilyDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteFamilyDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Delete ${session.familyName}?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "This permanently deletes the entire family group, removes all members, cancels all invite QR codes, and deletes all live and 30-day route history. This cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showDeleteFamilyDialog = false
                        onDeleteFamily()
                    }
                ) {
                    Text(
                        "Delete permanently",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteFamilyDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    if (showSignOutDialog) {
        AlertDialog(
            onDismissRequest = { showSignOutDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Sign out of FamShare?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "Background location updates will stop immediately and the persistent sharing notification will close.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showSignOutDialog = false
                        onSignOut()
                    }
                ) {
                    Text("Sign out", style = MaterialTheme.typography.labelLarge)
                }
            },
            dismissButton = {
                TextButton(onClick = { showSignOutDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    if (showLeaveFamilyDialog) {
        AlertDialog(
            onDismissRequest = { showLeaveFamilyDialog = false },
            shape = RoundedCornerShape(24.dp),
            title = { Text("Leave ${session.familyName}?", style = MaterialTheme.typography.headlineSmall) },
            text = {
                Text(
                    "Your live marker will be removed from ${session.familyName}. You will need a new invite QR code to rejoin.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showLeaveFamilyDialog = false
                        onLeaveFamily()
                    }
                ) {
                    Text(
                        "Leave family",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { showLeaveFamilyDialog = false }) {
                    Text("Cancel", style = MaterialTheme.typography.labelLarge)
                }
            }
        )
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Top App Bar
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(48.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                            .clickable(onClick = onBack),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Text(
                        text = "Settings",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }

            if (photoError != null) {
                item {
                    StatusBanner(
                        title = "Action could not complete",
                        subtitle = photoError,
                        tone = BannerTone.ERROR,
                        actionLabel = "Dismiss",
                        onActionClick = onDismissPhotoError
                    )
                }
            }

            if (actionSuccessMessage != null) {
                item {
                    StatusBanner(
                        title = "Updated",
                        subtitle = actionSuccessMessage,
                        tone = BannerTone.INFO,
                        actionLabel = "OK",
                        onActionClick = onDismissSuccessMessage
                    )
                }
            }

            when (session.previewState) {
                ScreenPreviewState.LOADING -> item { ScreenSkeletonList(count = 3) }
                ScreenPreviewState.EMPTY -> item {
                    EmptyState(
                        icon = Icons.Rounded.SettingsSuggest,
                        title = "No profile preferences loaded",
                        description = "Sign in to manage your sharing and route history controls.",
                        actionText = "Reload settings",
                        onActionClick = onResetPreviewState
                    )
                }
                ScreenPreviewState.ERROR -> item {
                    ErrorStateCard(
                        title = "Could not load settings",
                        description = "Please try again.",
                        onRetry = onResetPreviewState
                    )
                }
                ScreenPreviewState.LIVE, ScreenPreviewState.OFFLINE -> {
                    // 1. Hero Profile Card with Gallery Photo Picker
                    item {
                        ProfileHeroCard(
                            name = currentUser?.name ?: "My Profile",
                            initials = currentUser?.initials ?: "ME",
                            avatarColorHex = currentUser?.avatarColorHex ?: 0xFF2563EB,
                            photoUrl = currentUser?.photoUrl,
                            role = session.currentUserRole,
                            isChild = session.isChildSession,
                            familyName = session.familyName.ifBlank { "No family group" },
                            status = currentUser?.status ?: if (session.isSharingPaused) MemberStatus.PAUSED else MemberStatus.LIVE,
                            isUploading = isUpdatingPhoto,
                            onChangePhoto = onPickProfilePhoto
                        )
                    }

                    // 2. Privacy & Location Controls
                    item {
                        SettingsGroupCard(sectionLabel = "PRIVACY & TRACKING") {
                            SettingsSwitchItem(
                                icon = Icons.Rounded.PauseCircle,
                                title = "Pause location sharing",
                                subtitle = if (session.isChildSession) {
                                    "Managed by parent for child accounts"
                                } else if (session.isSharingPaused) {
                                    "Paused · Family sees status as Paused"
                                } else {
                                    "Active · Persistent notification visible"
                                },
                                checked = session.isSharingPaused,
                                enabled = !session.isChildSession,
                                onCheckedChange = onSetSharingPaused
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                            SettingsSwitchItem(
                                icon = Icons.Rounded.History,
                                title = "Share 30-day route history",
                                subtitle = if (session.isChildSession) {
                                    "Always visible to your family group"
                                } else {
                                    "Allow ${session.familyName} to replay your trips"
                                },
                                checked = session.isHistoryVisible,
                                enabled = !session.isChildSession,
                                onCheckedChange = onSetHistoryVisible
                            )

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(onClick = onOpenPermissions)
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                IconBadge(icon = Icons.Rounded.Shield)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Android permissions",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Location, notifications & unrestricted battery",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    // 2b. Home Location & Route History Management
                    item {
                        SettingsGroupCard(sectionLabel = "HOME ZONE & ROUTE HISTORY") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                IconBadge(icon = Icons.Rounded.Home)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Home location",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = if (session.homeLat != null && session.homeLng != null) {
                                            session.homeLabel?.takeIf { it.isNotBlank() }
                                                ?: "%.4f° N, %.4f° E".format(session.homeLat, session.homeLng)
                                        } else {
                                            "Not set · Set Home so indoor walking isn't logged as trips"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                SecondaryButton(
                                    text = if (isSettingHome) "Saving..." else if (session.homeLat != null) "Update to current" else "Set current as Home",
                                    leadingIcon = Icons.Rounded.MyLocation,
                                    enabled = !isSettingHome,
                                    onClick = onSetCurrentLocationAsHome,
                                    modifier = Modifier.weight(1f)
                                )
                                if (session.homeLat != null) {
                                    TextButton(
                                        onClick = onClearHomeLocation,
                                        modifier = Modifier.defaultMinSize(minHeight = 48.dp)
                                    ) {
                                        Text(
                                            text = "Clear",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    }
                                }
                            }

                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .defaultMinSize(minHeight = 56.dp)
                                    .clip(RoundedCornerShape(16.dp))
                                    .clickable(enabled = !isDeletingHistory) { showDeleteHistoryDialog = true }
                                    .padding(vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                IconBadge(
                                    icon = Icons.Rounded.DeleteForever,
                                    tint = MaterialTheme.colorScheme.error,
                                    containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.7f)
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isDeletingHistory) "Deleting route history..." else "Delete my route history",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    Text(
                                        text = "Clears all saved trips from cloud and this device",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                Icon(
                                    imageVector = Icons.Rounded.ChevronRight,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.error.copy(alpha = 0.7f)
                                )
                            }
                        }
                    }

                    // 3. Location Service & Room Sync Telemetry (Clean 3-Tile Strip)
                    item {
                        SettingsGroupCard(sectionLabel = "SYNC & DEVICE HEALTH") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                CompactTelemetryTile(
                                    label = "Service",
                                    value = if (isTrackingRunning) "Active" else "Stopped",
                                    isPositive = isTrackingRunning,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactTelemetryTile(
                                    label = "Cloud",
                                    value = when {
                                        isSyncing -> "Syncing"
                                        !isOnline -> "Offline"
                                        lastSyncEpochMs != null -> "Synced"
                                        else -> "Online"
                                    },
                                    isPositive = isOnline && !isSyncing,
                                    modifier = Modifier.weight(1f)
                                )
                                CompactTelemetryTile(
                                    label = "Room",
                                    value = if (pendingRoomPoints == 0) "0 queued" else "$pendingRoomPoints left",
                                    isPositive = pendingRoomPoints == 0,
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            if (latestLocalPoint != null) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(16.dp))
                                        .background(MaterialTheme.colorScheme.surfaceContainer)
                                        .padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalArrangement = Arrangement.spacedBy(3.dp)
                                ) {
                                    Text(
                                        text = "Last captured GPS fix",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    Text(
                                        text = "%.5f° N, %.5f° E · %d km/h · %d%% battery".format(
                                            latestLocalPoint.lat,
                                            latestLocalPoint.lng,
                                            latestLocalPoint.speedKmh.roundToInt(),
                                            latestLocalPoint.batteryPercent
                                        ),
                                        style = MaterialTheme.typography.bodySmall.tabular(),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                if (!isTrackingRunning && !session.isSharingPaused) {
                                    SecondaryButton(
                                        text = "Start GPS",
                                        onClick = onStartTrackingNow,
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                                SecondaryButton(
                                    text = if (isSyncing) "Syncing..." else "Sync now",
                                    leadingIcon = Icons.Rounded.Refresh,
                                    enabled = !isSyncing,
                                    onClick = onSyncNow,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }

                    // 4. Appearance
                    item {
                        SettingsGroupCard(sectionLabel = "APPEARANCE") {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconBadge(icon = Icons.Rounded.Palette)
                                Column {
                                    Text(
                                        text = "App theme",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Matches map and interface colors",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(18.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                                    .padding(4.dp),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                AppThemeMode.entries.forEach { mode ->
                                    val selected = session.themeMode == mode
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .defaultMinSize(minHeight = 46.dp)
                                            .clip(RoundedCornerShape(14.dp))
                                            .background(
                                                if (selected) MaterialTheme.colorScheme.primary
                                                else Color.Transparent
                                            )
                                            .clickable { onSetThemeMode(mode) }
                                            .padding(horizontal = 8.dp, vertical = 10.dp),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Text(
                                            text = when (mode) {
                                                AppThemeMode.SYSTEM -> "System"
                                                AppThemeMode.LIGHT -> "Light"
                                                AppThemeMode.DARK -> "Dark"
                                            },
                                            style = MaterialTheme.typography.titleSmall,
                                            color = if (selected) MaterialTheme.colorScheme.onPrimary
                                            else MaterialTheme.colorScheme.onSurfaceVariant,
                                            maxLines = 1,
                                            softWrap = false
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. App Updates (GitHub Releases + In-App Animated Downloader)
                    item {
                        SettingsGroupCard(sectionLabel = "APP UPDATES · GITHUB RELEASES") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                IconBadge(icon = Icons.Rounded.SystemUpdate)
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "FamShare v${BuildConfig.VERSION_NAME}",
                                        style = MaterialTheme.typography.titleMedium.tabular(),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "GitHub · ${BuildConfig.GITHUB_REPO}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }

                            when (updateState) {
                                is AppUpdateUiState.Idle -> {
                                    SecondaryButton(
                                        text = "Check for updates",
                                        leadingIcon = Icons.Rounded.Refresh,
                                        onClick = onCheckForUpdates
                                    )
                                }

                                is AppUpdateUiState.Checking -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(MaterialTheme.colorScheme.surfaceContainer)
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        CircularProgressIndicator(
                                            modifier = Modifier.size(20.dp),
                                            strokeWidth = 2.2.dp
                                        )
                                        Text(
                                            text = "Checking GitHub Releases...",
                                            style = MaterialTheme.typography.bodyMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                    }
                                }

                                is AppUpdateUiState.UpToDate -> {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(ext.liveContainer)
                                            .padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.CheckCircle,
                                            contentDescription = null,
                                            tint = ext.onLiveContainer,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Text(
                                            text = "You're up to date (v${updateState.currentVersion})",
                                            style = MaterialTheme.typography.labelLarge,
                                            color = ext.onLiveContainer,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    SecondaryButton(
                                        text = "Check again",
                                        leadingIcon = Icons.Rounded.Refresh,
                                        onClick = onCheckForUpdates
                                    )
                                }

                                is AppUpdateUiState.Available -> {
                                    Column(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(16.dp))
                                            .background(ext.accentContainer)
                                            .padding(14.dp),
                                        verticalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Text(
                                            text = "New release: v${updateState.release.versionName} (${formatSizeMb(updateState.release.apkSizeBytes)})",
                                            style = MaterialTheme.typography.titleSmall.tabular(),
                                            color = ext.onAccentContainer
                                        )
                                        Text(
                                            text = updateState.release.changelog,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = ext.onAccentContainer.copy(alpha = 0.85f),
                                            maxLines = 4,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    PrimaryButton(
                                        text = "Download & Install v${updateState.release.versionName}",
                                        leadingIcon = Icons.Rounded.Download,
                                        onClick = { onDownloadUpdate(updateState.release) }
                                    )
                                }

                                is AppUpdateUiState.Downloading -> {
                                    InAppDownloadProgressView(
                                        versionName = updateState.release.versionName,
                                        progress = updateState.progress,
                                        downloadedBytes = updateState.downloadedBytes,
                                        totalBytes = updateState.totalBytes,
                                        onCancel = onCancelDownload
                                    )
                                }

                                is AppUpdateUiState.ReadyToInstall -> {
                                    PrimaryButton(
                                        text = "Install v${updateState.release.versionName} Now",
                                        leadingIcon = Icons.Rounded.InstallMobile,
                                        onClick = { onInstallUpdate(updateState.apkFile) }
                                    )
                                }

                                is AppUpdateUiState.Error -> {
                                    Text(
                                        text = updateState.message,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.error
                                    )
                                    SecondaryButton(
                                        text = "Retry update check",
                                        leadingIcon = Icons.Rounded.Refresh,
                                        onClick = onCheckForUpdates
                                    )
                                }
                            }
                        }
                    }

                    // 6. About Developer Card
                    item {
                        SettingsGroupCard(sectionLabel = "ABOUT DEVELOPER") {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(52.dp)
                                        .clip(RoundedCornerShape(18.dp))
                                        .background(
                                            Brush.linearGradient(
                                                listOf(BrandPrimaryDeep, BrandPrimary, BrandAccent)
                                            )
                                        ),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Code,
                                        contentDescription = null,
                                        tint = Color.White,
                                        modifier = Modifier.size(26.dp)
                                    )
                                }

                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = BuildConfig.DEVELOPER_NAME,
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Creator of FamShare · Private Family Locator",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            Text(
                                text = "Built for private family safety with zero ads, zero subscriptions, and transparent location sharing. Powered by Jetpack Compose, MapLibre OpenFreeMap, Room, and Supabase.",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )

                            SecondaryButton(
                                text = "View Project on GitHub",
                                leadingIcon = Icons.AutoMirrored.Rounded.OpenInNew,
                                onClick = {
                                    val url = "https://github.com/${BuildConfig.GITHUB_REPO}"
                                    runCatching {
                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                                    }
                                }
                            )
                        }
                    }

                    // 7. Account & Family Actions
                    item {
                        SettingsGroupCard(sectionLabel = "ACCOUNT") {
                            SecondaryButton(
                                text = "Sign out",
                                leadingIcon = Icons.AutoMirrored.Rounded.Logout,
                                onClick = { showSignOutDialog = true }
                            )
                            SecondaryButton(
                                text = "Leave ${session.familyName.ifBlank { "Family" }}",
                                leadingIcon = Icons.AutoMirrored.Rounded.ExitToApp,
                                isDestructive = true,
                                onClick = { showLeaveFamilyDialog = true }
                            )
                            if (session.currentUserRole == FamilyRole.ADMIN && session.hasJoinedFamily) {
                                SecondaryButton(
                                    text = "Delete ${session.familyName.ifBlank { "Family" }} Group",
                                    leadingIcon = Icons.Rounded.DeleteForever,
                                    isDestructive = true,
                                    onClick = { showDeleteFamilyDialog = true }
                                )
                            }
                        }
                    }

                    item { Spacer(modifier = Modifier.height(12.dp)) }
                }
            }
        }
    }
}

@Composable
private fun ProfileHeroCard(
    name: String,
    initials: String,
    avatarColorHex: Long,
    photoUrl: String?,
    role: FamilyRole,
    isChild: Boolean,
    familyName: String,
    status: MemberStatus,
    isUploading: Boolean,
    onChangePhoto: () -> Unit
) {
    val ext = FamTheme.colors
    val shape = RoundedCornerShape(28.dp)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .background(ext.elevatedCard)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Interactive Avatar + Camera Edit Button
            Box(
                modifier = Modifier
                    .size(80.dp)
                    .clickable(enabled = !isUploading, onClick = onChangePhoto),
                contentAlignment = Alignment.Center
            ) {
                MemberAvatar(
                    initials = initials,
                    avatarColorHex = avatarColorHex,
                    status = status,
                    photoUrl = photoUrl,
                    size = 72.dp
                )

                if (isUploading) {
                    Box(
                        modifier = Modifier
                            .size(72.dp)
                            .clip(CircleShape)
                            .background(Color(0x880B0F19)),
                        contentAlignment = Alignment.Center
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(24.dp),
                            strokeWidth = 2.5.dp,
                            color = Color.White
                        )
                    }
                }

                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .size(28.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primary)
                        .border(2.dp, MaterialTheme.colorScheme.surface, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CameraAlt,
                        contentDescription = "Change profile photo",
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RoleBadge(role = role, isChild = isChild)
                    MemberStatusPill(status = status)
                }

                Text(
                    text = "$familyName · Tap photo to update",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SettingsGroupCard(
    sectionLabel: String,
    content: @Composable () -> Unit
) {
    val ext = FamTheme.colors
    val shape = RoundedCornerShape(24.dp)
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = sectionLabel,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = 6.dp)
        )
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(ext.elevatedCard)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            content()
        }
    }
}

@Composable
private fun IconBadge(
    icon: ImageVector,
    tint: Color = FamTheme.colors.onAccentContainer,
    containerColor: Color = FamTheme.colors.accentContainer
) {
    Box(
        modifier = Modifier
            .size(40.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(containerColor),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = tint,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun CompactTelemetryTile(
    label: String,
    value: String,
    isPositive: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = FamTheme.colors
    val bg = if (isPositive) ext.liveContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainer
    val fg = if (isPositive) ext.onLiveContainer else MaterialTheme.colorScheme.onSurface

    Column(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg.copy(alpha = 0.75f),
            maxLines = 1,
            softWrap = false
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge.tabular(),
            color = fg,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SettingsSwitchItem(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .clip(RoundedCornerShape(14.dp))
            .clickable(enabled = enabled) { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        IconBadge(icon = icon)
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface
                else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f)
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            enabled = enabled,
            onCheckedChange = onCheckedChange
        )
    }
}

@Preview(name = "Settings - Light", showBackground = true)
@Composable
private fun SettingsLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        SettingsScreen(
            session = UserSessionState(themeMode = AppThemeMode.LIGHT),
            isTrackingRunning = true,
            isOnline = true,
            onBack = {},
            onOpenPermissions = {},
            onSetSharingPaused = {},
            onSetHistoryVisible = {},
            onSetThemeMode = {},
            onSignOut = {},
            onLeaveFamily = {}
        )
    }
}

@Preview(name = "Settings - Dark", showBackground = true)
@Composable
private fun SettingsDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        SettingsScreen(
            session = UserSessionState(themeMode = AppThemeMode.DARK),
            isTrackingRunning = true,
            isOnline = true,
            onBack = {},
            onOpenPermissions = {},
            onSetSharingPaused = {},
            onSetHistoryVisible = {},
            onSetThemeMode = {},
            onSignOut = {},
            onLeaveFamily = {}
        )
    }
}
