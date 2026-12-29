package com.example.familytracker.ui.screens.home

import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CenterFocusStrong
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.GroupAdd
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familytracker.data.device.ConnectivityMonitor
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.device.PlaceNameResolver
import com.example.familytracker.data.local.dao.LocationDao
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.data.sync.LocationSyncManager
import com.example.familytracker.data.update.AppReleaseInfo
import com.example.familytracker.data.update.AppUpdateManager
import com.example.familytracker.data.update.AppUpdateUiState
import com.example.familytracker.domain.model.AppThemeMode
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.MapStyleMode
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.PermissionGrantStatus
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.UserSessionState
import com.example.familytracker.service.LocationServiceController
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.FamilyMapView
import com.example.familytracker.ui.components.HomeUpdatePopupBanner
import com.example.familytracker.ui.components.MapCameraCommand
import com.example.familytracker.ui.components.MemberCard
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.SheetDetent
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.components.ThreeDetentBottomSheet
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class HomeViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val connectivityMonitor: ConnectivityMonitor,
    private val placeNameResolver: PlaceNameResolver,
    private val locationSyncManager: LocationSyncManager,
    private val appUpdateManager: AppUpdateManager,
    private val locationDao: LocationDao,
    private val serviceController: LocationServiceController
) : ViewModel() {
    val session = repository.sessionState
    val updateState: StateFlow<AppUpdateUiState> = appUpdateManager.uiState
    val isUpdatePopupDismissed: StateFlow<Boolean> = appUpdateManager.isHomePopupDismissed

    fun checkUpdatesIfNeeded() = appUpdateManager.checkForUpdatesIfNeeded()
    fun startUpdateDownload(release: AppReleaseInfo) = appUpdateManager.startInAppDownload(release)
    fun cancelUpdateDownload() = appUpdateManager.cancelDownload()
    fun installUpdateApk(file: java.io.File) {
        appUpdateManager.launchApkInstaller(file)
    }
    fun dismissUpdatePopup() = appUpdateManager.dismissHomePopup()
    val isSystemLocationEnabled: StateFlow<Boolean> = deviceStatusMonitor
        .observeSystemLocationEnabled()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), deviceStatusMonitor.isSystemLocationEnabled())

    val isOnline: StateFlow<Boolean> = connectivityMonitor
        .observeIsOnline()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), connectivityMonitor.isOnlineNow())

    val pendingRoomPoints: StateFlow<Int> = locationDao
        .observePendingUploadCount()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), 0)

    init {
        viewModelScope.launch {
            isOnline.collect { online ->
                if (online) {
                    locationSyncManager.syncPendingLocations()
                }
            }
        }
    }

    private val _hasMissingPermission = MutableStateFlow(
        !deviceStatusMonitor.hasFineLocation() || !deviceStatusMonitor.hasBackgroundLocation()
    )
    val hasMissingPermission: StateFlow<Boolean> = _hasMissingPermission.asStateFlow()

    // Overlay real local Room GPS & phone battery onto the current user's card
    val members: StateFlow<List<FamilyMember>> = combine(
        repository.members,
        locationDao.observeLatestLocalPoint(),
        isSystemLocationEnabled,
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
                val livePlace = when {
                    sess.isSharingPaused -> "Location sharing paused by you"
                    !gpsOn -> "System GPS is turned off"
                    localPoint != null && localPoint.status == "live" ->
                        placeNameResolver.resolvePlaceName(localPoint.lat, localPoint.lng)
                            ?: "Live GPS · %.4f, %.4f".format(localPoint.lat, localPoint.lng)
                    else -> member.placeLabel
                }
                val hasRealLocalCoord = localPoint != null && (localPoint.lat != 0.0 || localPoint.lng != 0.0)
                member.copy(
                    lat = if (hasRealLocalCoord) localPoint.lat else member.lat,
                    lng = if (hasRealLocalCoord) localPoint.lng else member.lng,
                    speedKmh = if (effectiveStatus == MemberStatus.LIVE && localPoint != null) localPoint.speedKmh else 0f,
                    bearingDegrees = localPoint?.bearingDegrees ?: member.bearingDegrees,
                    batteryPercent = battery.percent,
                    isCharging = battery.isCharging,
                    status = effectiveStatus,
                    placeLabel = livePlace,
                    lastUpdatedLabel = if (localPoint != null && effectiveStatus == MemberStatus.LIVE) "Just now" else member.lastUpdatedLabel
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), repository.members.value)

    fun refreshDeviceReadiness() {
        _hasMissingPermission.value = !deviceStatusMonitor.hasFineLocation() ||
            !deviceStatusMonitor.hasBackgroundLocation()
        val sess = repository.sessionState.value
        if (!sess.isSharingPaused && deviceStatusMonitor.hasAnyLocationPermission()) {
            serviceController.startTracking()
        }
    }

    fun cycleMapStyle() {
        viewModelScope.launch { repository.cycleMapStyle() }
    }

    fun resumeSharing() {
        viewModelScope.launch {
            repository.setSharingPaused(false)
            if (deviceStatusMonitor.hasAnyLocationPermission()) {
                serviceController.startTracking()
            }
        }
    }

    fun resetPreviewState() {
        viewModelScope.launch { repository.setPreviewState(ScreenPreviewState.LIVE) }
    }
}

@Composable
fun HomeRoute(
    onOpenMemberDetail: (String) -> Unit,
    onOpenFamily: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit,
    viewModel: HomeViewModel = hiltViewModel()
) {
    val context = LocalContext.current
    val session by viewModel.session.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val hasMissingPermission by viewModel.hasMissingPermission.collectAsStateWithLifecycle()
    val isSystemLocationEnabled by viewModel.isSystemLocationEnabled.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val pendingRoomPoints by viewModel.pendingRoomPoints.collectAsStateWithLifecycle()
    val updateState by viewModel.updateState.collectAsStateWithLifecycle()
    val isUpdatePopupDismissed by viewModel.isUpdatePopupDismissed.collectAsStateWithLifecycle()

    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshDeviceReadiness()
        viewModel.checkUpdatesIfNeeded()
    }

    LaunchedEffect(session.isSharingPaused) {
        if (!session.isSharingPaused) {
            viewModel.refreshDeviceReadiness()
        }
    }

    val effectivePreviewState = if (!isOnline && session.previewState == ScreenPreviewState.LIVE) {
        ScreenPreviewState.OFFLINE
    } else {
        session.previewState
    }

    HomeScreen(
        session = session.copy(
            queuedOfflinePoints = pendingRoomPoints,
            previewState = effectivePreviewState
        ),
        members = members,
        hasMissingPermission = hasMissingPermission,
        isSystemLocationEnabled = isSystemLocationEnabled,
        updateState = updateState,
        isUpdatePopupDismissed = isUpdatePopupDismissed,
        onStartUpdateDownload = viewModel::startUpdateDownload,
        onCancelUpdateDownload = viewModel::cancelUpdateDownload,
        onInstallUpdateApk = viewModel::installUpdateApk,
        onDismissUpdatePopup = viewModel::dismissUpdatePopup,
        onOpenMemberDetail = onOpenMemberDetail,
        onOpenFamily = onOpenFamily,
        onOpenSettings = onOpenSettings,
        onOpenPermissions = onOpenPermissions,
        onOpenLocationSettings = {
            runCatching { context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS)) }
        },
        onCycleMapStyle = viewModel::cycleMapStyle,
        onResumeSharing = viewModel::resumeSharing,
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun HomeScreen(
    session: UserSessionState,
    members: List<FamilyMember>,
    hasMissingPermission: Boolean,
    onOpenMemberDetail: (String) -> Unit,
    onOpenFamily: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenPermissions: () -> Unit,
    onCycleMapStyle: () -> Unit,
    onResumeSharing: () -> Unit,
    modifier: Modifier = Modifier,
    isSystemLocationEnabled: Boolean = true,
    updateState: AppUpdateUiState = AppUpdateUiState.Idle,
    isUpdatePopupDismissed: Boolean = false,
    onStartUpdateDownload: (AppReleaseInfo) -> Unit = {},
    onCancelUpdateDownload: () -> Unit = {},
    onInstallUpdateApk: (java.io.File) -> Unit = {},
    onDismissUpdatePopup: () -> Unit = {},
    onOpenLocationSettings: () -> Unit = {},
    onResetPreviewState: () -> Unit = {}
) {
    val systemDark = isSystemInDarkTheme()
    val appDark = when (session.themeMode) {
        AppThemeMode.SYSTEM -> systemDark
        AppThemeMode.LIGHT -> false
        AppThemeMode.DARK -> true
    }
    val isDarkMap = when (session.mapStyleMode) {
        MapStyleMode.AUTO -> appDark
        MapStyleMode.LIBERTY, MapStyleMode.POSITRON -> false
        MapStyleMode.DARK -> true
    }

    var sheetDetent by rememberSaveable { mutableStateOf(SheetDetent.HALF) }
    var selectedMemberUid by rememberSaveable { mutableStateOf<String?>(null) }
    var is3dEnabled by rememberSaveable { mutableStateOf(false) }

    var cameraToken by rememberSaveable { mutableIntStateOf(0) }
    var cameraCommand by androidx.compose.runtime.remember {
        val validPts = members.map { it.lat to it.lng }.filter { it.first != 0.0 || it.second != 0.0 }
        val initial: MapCameraCommand = when {
            validPts.size == 1 -> MapCameraCommand.CenterOn(validPts.first().first, validPts.first().second, zoom = 15.6, token = 0)
            validPts.size > 1 -> MapCameraCommand.FitPoints(validPts, bottomPaddingDp = 240, token = 0)
            else -> MapCameraCommand.CenterOn(6.9135, 79.8655, zoom = 13.0, token = 0)
        }
        mutableStateOf(initial)
    }
    // Non-saveable so every time the user returns to Home from Settings/Family/Detail,
    // the map automatically centers on live family coordinates without needing to tap Recenter
    var hasAutoCenteredThisVisit by androidx.compose.runtime.remember { mutableStateOf(false) }

    val haptics = LocalHapticFeedback.current
    val ext = FamTheme.colors

    val displayedMembers = when (session.previewState) {
        ScreenPreviewState.LOADING, ScreenPreviewState.EMPTY, ScreenPreviewState.ERROR -> emptyList()
        ScreenPreviewState.LIVE, ScreenPreviewState.OFFLINE -> members
    }

    // Auto-center the MapLibre camera whenever real family GPS coordinates are available on Home entry
    LaunchedEffect(members.size, members.firstOrNull()?.lat, members.firstOrNull()?.lng) {
        if (!hasAutoCenteredThisVisit && members.isNotEmpty()) {
            val validPts = members.map { it.lat to it.lng }.filter { it.first != 0.0 || it.second != 0.0 }
            if (validPts.isNotEmpty()) {
                hasAutoCenteredThisVisit = true
                cameraToken++
                cameraCommand = if (validPts.size == 1) {
                    MapCameraCommand.CenterOn(validPts.first().first, validPts.first().second, zoom = 15.6, token = cameraToken)
                } else {
                    MapCameraCommand.FitPoints(validPts, bottomPaddingDp = 240, token = cameraToken)
                }
            }
        }
    }

    fun fitEveryone() {
        val validPts = members.map { it.lat to it.lng }.filter { it.first != 0.0 || it.second != 0.0 }
        if (validPts.isEmpty()) return
        cameraToken++
        cameraCommand = MapCameraCommand.FitPoints(validPts, bottomPaddingDp = 240, token = cameraToken)
        selectedMemberUid = null
    }

    fun focusMyLocation() {
        val me = members.find { it.isCurrentUser } ?: members.firstOrNull() ?: return
        cameraToken++
        cameraCommand = MapCameraCommand.CenterOn(me.lat, me.lng, zoom = 15.8, token = cameraToken)
        selectedMemberUid = me.uid
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Edge-to-Edge Real MapLibre Map (OpenFreeMap Liberty / Positron / Dark + 3D Buildings)
        FamilyMapView(
            members = displayedMembers,
            isDarkMap = isDarkMap,
            mapStyleMode = session.mapStyleMode,
            is3dEnabled = is3dEnabled,
            cameraCommand = cameraCommand,
            selectedMemberUid = selectedMemberUid,
            onMemberClick = { tapped ->
                if (selectedMemberUid == tapped.uid) {
                    onOpenMemberDetail(tapped.uid)
                } else {
                    selectedMemberUid = tapped.uid
                    cameraToken++
                    cameraCommand = MapCameraCommand.CenterOn(tapped.lat, tapped.lng, zoom = 15.6, token = cameraToken)
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Floating Top Bar + Contextual Status Banners
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            FloatingHomeTopBar(
                familyName = session.familyName,
                members = displayedMembers,
                previewState = session.previewState,
                onOpenFamily = onOpenFamily,
                onOpenSettings = onOpenSettings
            )

            val showUpdatePopup = !isUpdatePopupDismissed && (
                updateState is AppUpdateUiState.Available ||
                    updateState is AppUpdateUiState.Downloading ||
                    updateState is AppUpdateUiState.ReadyToInstall
                )
            if (showUpdatePopup) {
                HomeUpdatePopupBanner(
                    updateState = updateState,
                    onStartDownload = onStartUpdateDownload,
                    onCancelDownload = onCancelUpdateDownload,
                    onInstallApk = onInstallUpdateApk,
                    onDismiss = onDismissUpdatePopup
                )
            }

            when {
                session.previewState == ScreenPreviewState.OFFLINE -> {
                    StatusBanner(
                        title = "Offline · ${session.queuedOfflinePoints} GPS points saved",
                        subtitle = "Cached locally in Room. Will upload automatically when connection returns.",
                        tone = BannerTone.OFFLINE
                    )
                }
                !isSystemLocationEnabled -> {
                    StatusBanner(
                        title = "System location (GPS) is off",
                        subtitle = "FamShare never forces GPS on. Turn on device location to resume live updates.",
                        tone = BannerTone.WARNING,
                        actionLabel = "Settings",
                        onActionClick = onOpenLocationSettings
                    )
                }
                session.isSharingPaused -> {
                    StatusBanner(
                        title = "Location sharing is paused",
                        subtitle = "Your family sees your status as Paused. Tap Resume to share again.",
                        tone = BannerTone.PAUSED,
                        actionLabel = "Resume",
                        onActionClick = onResumeSharing
                    )
                }
                hasMissingPermission -> {
                    StatusBanner(
                        title = "Background permission needed",
                        subtitle = "Grant all-the-time location so updates continue when your screen is off.",
                        tone = BannerTone.WARNING,
                        actionLabel = "Fix",
                        onActionClick = onOpenPermissions
                    )
                }
            }
        }

        // 3. Floating Right-Edge Map Controls (Fit Everyone, My Location, Map Style)
        Column(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .padding(end = 16.dp, bottom = 148.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
            horizontalAlignment = Alignment.End
        ) {
            MapFloatingControlButton(
                icon = Icons.Rounded.CenterFocusStrong,
                contentDescription = "Fit everyone on map",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    fitEveryone()
                }
            )
            MapFloatingControlButton(
                icon = Icons.Rounded.MyLocation,
                contentDescription = "Center on my location",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    focusMyLocation()
                }
            )
            MapFloatingControlButton(
                icon = Icons.Rounded.ViewInAr,
                badgeLabel = if (is3dEnabled) "3D" else "2D",
                contentDescription = if (is3dEnabled) "Switch to 2D map" else "Switch to 3D map view",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    is3dEnabled = !is3dEnabled
                }
            )
            MapFloatingControlButton(
                icon = when (session.mapStyleMode) {
                    MapStyleMode.AUTO -> Icons.Rounded.Layers
                    MapStyleMode.LIBERTY -> Icons.Rounded.LightMode
                    MapStyleMode.POSITRON -> Icons.Rounded.Layers
                    MapStyleMode.DARK -> Icons.Rounded.DarkMode
                },
                badgeLabel = session.mapStyleMode.label,
                contentDescription = "Switch map style, current ${session.mapStyleMode.label}",
                onClick = {
                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                    onCycleMapStyle()
                }
            )
        }

        // 4. Draggable 3-Detent Bottom Sheet (Peek, Half, Full)
        ThreeDetentBottomSheet(
            detent = sheetDetent,
            onDetentChange = { sheetDetent = it },
            peekHeight = 196.dp,
            topReservedSpace = 104.dp
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Family Members",
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = when (session.previewState) {
                            ScreenPreviewState.LOADING -> "Refreshing live telemetry..."
                            ScreenPreviewState.EMPTY -> "No other members joined yet"
                            ScreenPreviewState.ERROR -> "Live feed interrupted"
                            ScreenPreviewState.OFFLINE -> "Showing last known positions"
                            ScreenPreviewState.LIVE -> "${members.count { it.status == MemberStatus.LIVE }} live now · Tap a member to focus"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                // Quick detent pills for 1-tap accessibility alongside drag gestures
                Row(
                    modifier = Modifier
                        .clip(RoundedCornerShape(16.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainer)
                        .padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    SheetDetent.entries.forEach { target ->
                        val active = sheetDetent == target
                        Box(
                            modifier = Modifier
                                .clip(RoundedCornerShape(14.dp))
                                .background(
                                    if (active) ext.accentContainer
                                    else androidx.compose.ui.graphics.Color.Transparent
                                )
                                .clickable { sheetDetent = target }
                                .padding(horizontal = 9.dp, vertical = 5.dp)
                        ) {
                            Text(
                                text = target.name.lowercase().replaceFirstChar { it.uppercase() },
                                style = MaterialTheme.typography.labelSmall,
                                color = if (active) ext.onAccentContainer
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            when (session.previewState) {
                ScreenPreviewState.LOADING -> {
                    ScreenSkeletonList(
                        count = 3,
                        modifier = Modifier.padding(top = 4.dp)
                    )
                }

                ScreenPreviewState.EMPTY -> {
                    EmptyState(
                        icon = Icons.Rounded.GroupAdd,
                        title = "Only you in ${session.familyName}",
                        description = "Show your short-lived family QR code so adults and children can join your live map.",
                        actionText = "Show Invite QR",
                        onActionClick = onOpenFamily
                    )
                }

                ScreenPreviewState.ERROR -> {
                    ErrorStateCard(
                        title = "Could not sync live map",
                        description = "Firebase Realtime Database stream disconnected unexpectedly.",
                        onRetry = onResetPreviewState
                    )
                }

                ScreenPreviewState.LIVE, ScreenPreviewState.OFFLINE -> {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        items(members, key = { it.uid }) { member ->
                            MemberCard(
                                member = member,
                                isSelected = member.uid == selectedMemberUid,
                                onClick = {
                                    selectedMemberUid = member.uid
                                    cameraToken++
                                    cameraCommand = MapCameraCommand.CenterOn(member.lat, member.lng, zoom = 15.8, token = cameraToken)
                                    onOpenMemberDetail(member.uid)
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FloatingHomeTopBar(
    familyName: String,
    members: List<FamilyMember>,
    previewState: ScreenPreviewState,
    onOpenFamily: () -> Unit,
    onOpenSettings: () -> Unit
) {
    val ext = FamTheme.colors
    val shape = RoundedCornerShape(24.dp)

    val liveCount = members.count { it.status == MemberStatus.LIVE }
    val otherCount = (members.size - liveCount).coerceAtLeast(0)
    val subtitle = when (previewState) {
        ScreenPreviewState.LOADING -> "Connecting live stream..."
        ScreenPreviewState.EMPTY -> "1 member · Ready to invite"
        ScreenPreviewState.ERROR -> "Sync error · Tap retry below"
        ScreenPreviewState.OFFLINE -> "Offline mode · Local Room queue active"
        ScreenPreviewState.LIVE -> if (otherCount > 0) {
            "$liveCount sharing live · $otherCount inactive"
        } else {
            "All $liveCount members sharing live"
        }
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(10.dp, shape, ambientColor = ext.softShadow, spotColor = ext.softShadow)
            .clip(shape)
            .border(1.dp, ext.glassBorder, shape),
        color = ext.glassSurface,
        shape = shape
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(12.dp)
                    .clip(CircleShape)
                    .background(
                        when (previewState) {
                            ScreenPreviewState.OFFLINE -> ext.offline
                            ScreenPreviewState.ERROR -> MaterialTheme.colorScheme.error
                            else -> ext.live
                        }
                    )
            )

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = familyName,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            TopBarCircleButton(
                icon = Icons.Rounded.Groups,
                contentDescription = "Family members and invite QR",
                onClick = onOpenFamily
            )

            TopBarCircleButton(
                icon = Icons.Rounded.Settings,
                contentDescription = "Settings and privacy controls",
                onClick = onOpenSettings
            )
        }
    }
}

@Composable
private fun TopBarCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit
) {
    Box(
        modifier = Modifier
            .size(48.dp)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
    }
}

@Composable
private fun MapFloatingControlButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    badgeLabel: String? = null
) {
    val ext = FamTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Surface(
        modifier = Modifier
            .defaultMinSize(minWidth = 50.dp, minHeight = 50.dp)
            .shadow(8.dp, shape, ambientColor = ext.softShadow, spotColor = ext.softShadow)
            .clip(shape)
            .border(1.dp, ext.glassBorder, shape)
            .clickable(onClick = onClick),
        color = ext.glassSurface,
        shape = shape
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.size(22.dp)
            )
            if (badgeLabel != null) {
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = badgeLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

private val previewSampleMembers = listOf(
    FamilyMember(
        uid = "uid_nadia",
        name = "Nadia Silva",
        initials = "NS",
        avatarColorHex = 0xFF2563EB,
        role = FamilyRole.ADMIN,
        lat = 6.9114,
        lng = 79.8632,
        speedKmh = 0f,
        bearingDegrees = 0f,
        batteryPercent = 88,
        isCharging = true,
        lastUpdatedEpochMs = 0L,
        lastUpdatedLabel = "Just now",
        placeLabel = "At Home · Cinnamon Gardens",
        status = MemberStatus.LIVE,
        isCurrentUser = true
    ),
    FamilyMember(
        uid = "uid_rohan",
        name = "Rohan Silva",
        initials = "RS",
        avatarColorHex = 0xFF1D4ED8,
        role = FamilyRole.MEMBER,
        lat = 6.9182,
        lng = 79.8778,
        speedKmh = 42f,
        bearingDegrees = 24f,
        batteryPercent = 74,
        lastUpdatedEpochMs = 0L,
        lastUpdatedLabel = "6s ago",
        placeLabel = "Heading north on Baseline Corridor",
        status = MemberStatus.LIVE
    )
)

@Preview(name = "Home Map - Light", showBackground = true)
@Composable
private fun HomeLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        HomeScreen(
            session = UserSessionState(themeMode = AppThemeMode.LIGHT),
            members = previewSampleMembers,
            hasMissingPermission = false,
            onOpenMemberDetail = {},
            onOpenFamily = {},
            onOpenSettings = {},
            onOpenPermissions = {},
            onCycleMapStyle = {},
            onResumeSharing = {}
        )
    }
}

@Preview(name = "Home Map - Dark", showBackground = true)
@Composable
private fun HomeDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        HomeScreen(
            session = UserSessionState(themeMode = AppThemeMode.DARK),
            members = previewSampleMembers,
            hasMissingPermission = false,
            onOpenMemberDetail = {},
            onOpenFamily = {},
            onOpenSettings = {},
            onOpenPermissions = {},
            onCycleMapStyle = {},
            onResumeSharing = {}
        )
    }
}
