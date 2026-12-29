package com.example.familytracker.ui.screens.memberdetail

import android.content.Intent
import android.net.Uri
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.BatteryChargingFull
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Directions
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Layers
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.PersonSearch
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.ViewInAr
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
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
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.device.PlaceNameResolver
import com.example.familytracker.data.local.dao.LocationDao
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.domain.model.AppThemeMode
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.MapStyleMode
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.UserSessionState
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.BatteryIndicator
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.FamilyMapView
import com.example.familytracker.ui.components.MapCameraCommand
import com.example.familytracker.ui.components.MemberAvatar
import com.example.familytracker.ui.components.MemberStatusPill
import com.example.familytracker.ui.components.PrimaryButton
import com.example.familytracker.ui.components.RoleBadge
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.SecondaryButton
import com.example.familytracker.ui.components.SheetDetent
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.components.ThreeDetentBottomSheet
import com.example.familytracker.ui.components.YouBadge
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import com.example.familytracker.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class MemberDetailViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val placeNameResolver: PlaceNameResolver,
    private val locationDao: LocationDao
) : ViewModel() {
    val session = repository.sessionState

    val members: StateFlow<List<FamilyMember>> = combine(
        repository.members,
        locationDao.observeLatestLocalPoint(),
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
                val livePlace = when {
                    sess.isSharingPaused -> "Location sharing paused by you"
                    !gpsOn -> "System GPS is turned off"
                    localPoint != null && localPoint.status == "live" ->
                        placeNameResolver.getCachedPlaceName(localPoint.lat, localPoint.lng)
                            ?: member.placeLabel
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

    fun cycleMapStyle() {
        viewModelScope.launch { repository.cycleMapStyle() }
    }

    fun resetPreviewState() {
        viewModelScope.launch { repository.setPreviewState(ScreenPreviewState.LIVE) }
    }
}

@Composable
fun MemberDetailRoute(
    memberUid: String,
    onBack: () -> Unit,
    onOpenHistory: (String) -> Unit,
    viewModel: MemberDetailViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val member = members.find { it.uid == memberUid }

    MemberDetailScreen(
        member = member,
        allMembers = members,
        session = session,
        onBack = onBack,
        onViewHistory = { onOpenHistory(memberUid) },
        onCycleMapStyle = viewModel::cycleMapStyle,
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun MemberDetailScreen(
    member: FamilyMember?,
    session: UserSessionState,
    onBack: () -> Unit,
    onViewHistory: () -> Unit,
    modifier: Modifier = Modifier,
    allMembers: List<FamilyMember> = listOfNotNull(member),
    onCycleMapStyle: () -> Unit = {},
    onResetPreviewState: () -> Unit = {}
) {
    val context = LocalContext.current
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    val ext = FamTheme.colors
    val systemDark = isSystemInDarkTheme()
    val isDarkMap = when (session.mapStyleMode) {
        MapStyleMode.AUTO -> when (session.themeMode) {
            AppThemeMode.SYSTEM -> systemDark
            AppThemeMode.LIGHT -> false
            AppThemeMode.DARK -> true
        }
        MapStyleMode.LIBERTY, MapStyleMode.POSITRON -> false
        MapStyleMode.DARK -> true
    }

    var sheetDetent by rememberSaveable { mutableStateOf(SheetDetent.HALF) }
    var recenterToken by rememberSaveable { mutableIntStateOf(0) }
    var is3dEnabled by rememberSaveable { mutableStateOf(false) }

    // Smoothly follow the selected member as their live location updates
    LaunchedEffect(member?.lat, member?.lng) {
        if (member != null && (member.lat != 0.0 || member.lng != 0.0)) {
            recenterToken++
        }
    }

    fun launchDirections(target: FamilyMember) {
        val encodedLabel = Uri.encode(target.name)
        val geoUri = Uri.parse("geo:${target.lat},${target.lng}?q=${target.lat},${target.lng}($encodedLabel)")
        val intent = Intent(Intent.ACTION_VIEW, geoUri)
        runCatching {
            context.startActivity(intent)
        }.onFailure {
            scope.launch {
                snackbarHostState.showSnackbar("No map navigation app installed on this device.")
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Full-Screen Edge-to-Edge Real MapLibre Map showing ONLY the selected member's live tracking
        FamilyMapView(
            members = if (member != null && session.previewState != ScreenPreviewState.EMPTY) {
                listOf(member)
            } else emptyList(),
            isDarkMap = isDarkMap,
            mapStyleMode = session.mapStyleMode,
            is3dEnabled = is3dEnabled,
            cameraCommand = MapCameraCommand.CenterOn(
                lat = member?.lat ?: 6.9147,
                lng = member?.lng ?: 79.8612,
                zoom = if (is3dEnabled) 16.4 else 16.0,
                token = recenterToken
            ),
            selectedMemberUid = member?.uid,
            onMemberClick = { tapped ->
                if (tapped.uid == member?.uid) {
                    recenterToken++
                }
            },
            modifier = Modifier.fillMaxSize()
        )

        // 2. Floating Top Bar Controls (Back, 3D View, Map Style, Recenter on Member)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                FloatingCircleButton(
                    icon = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to live map",
                    onClick = onBack
                )

                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    FloatingCircleButton(
                        icon = Icons.Rounded.ViewInAr,
                        contentDescription = if (is3dEnabled) "Switch to 2D map" else "Switch to 3D map view",
                        isActive = is3dEnabled,
                        onClick = { is3dEnabled = !is3dEnabled }
                    )

                    FloatingCircleButton(
                        icon = when (session.mapStyleMode) {
                            MapStyleMode.AUTO -> Icons.Rounded.Layers
                            MapStyleMode.LIBERTY -> Icons.Rounded.LightMode
                            MapStyleMode.POSITRON -> Icons.Rounded.Layers
                            MapStyleMode.DARK -> Icons.Rounded.DarkMode
                        },
                        contentDescription = "Switch map style",
                        onClick = onCycleMapStyle
                    )

                    if (member != null) {
                        FloatingCircleButton(
                            icon = Icons.Rounded.MyLocation,
                            contentDescription = "Recenter on ${member.name}",
                            onClick = { recenterToken++ }
                        )
                    }
                }
            }

            if (session.previewState == ScreenPreviewState.OFFLINE) {
                StatusBanner(
                    title = "Offline — showing last cached fix",
                    subtitle = "Live speed and position will update when internet connectivity resumes.",
                    tone = BannerTone.OFFLINE
                )
            }
        }

        // 3. Draggable 3-Detent Bottom Sheet (drag down to PEEK to inspect full-screen map!)
        ThreeDetentBottomSheet(
            detent = sheetDetent,
            onDetentChange = { sheetDetent = it },
            peekHeight = 164.dp,
            topReservedSpace = 96.dp
        ) {
            when {
                session.previewState == ScreenPreviewState.LOADING -> {
                    ScreenSkeletonList(count = 2)
                }

                session.previewState == ScreenPreviewState.EMPTY || member == null -> {
                    EmptyState(
                        icon = Icons.Rounded.PersonSearch,
                        title = "Member not found",
                        description = "This member may have left the family group or been removed by the Admin.",
                        actionText = "Return to Map",
                        onActionClick = onBack
                    )
                }

                session.previewState == ScreenPreviewState.ERROR -> {
                    ErrorStateCard(
                        title = "Telemetry unavailable",
                        description = "Could not load live coordinates for this family member.",
                        onRetry = onResetPreviewState
                    )
                }

                else -> {
                    // Compact header row (always visible even in PEEK mode when map is maximized!)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        MemberAvatar(
                            initials = member.initials,
                            avatarColorHex = member.avatarColorHex,
                            status = member.status,
                            photoUrl = member.photoUrl,
                            size = 56.dp,
                            isMoving = member.isMoving,
                            bearingDegrees = member.bearingDegrees,
                            enableLivePulse = member.status == MemberStatus.LIVE
                        )

                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = member.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )

                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                RoleBadge(role = member.role, isChild = member.isChild)
                                if (member.isCurrentUser) {
                                    YouBadge()
                                }
                                MemberStatusPill(status = member.status)
                            }

                            Text(
                                text = member.placeLabel,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        // Quick Peek/Half/Full toggle pill
                        Box(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(MaterialTheme.colorScheme.surfaceContainer)
                                .clickable {
                                    sheetDetent = when (sheetDetent) {
                                        SheetDetent.PEEK -> SheetDetent.HALF
                                        SheetDetent.HALF -> SheetDetent.PEEK
                                        SheetDetent.FULL -> SheetDetent.PEEK
                                    }
                                }
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = if (sheetDetent == SheetDetent.PEEK) "Details" else "Full map",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                maxLines = 1,
                                softWrap = false
                            )
                        }
                    }

                    // Scrollable body when expanded to HALF or FULL
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxSize()
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(14.dp),
                        contentPadding = PaddingValues(bottom = 28.dp)
                    ) {
                        // Primary & Secondary Actions right at top for instant reachability
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                PrimaryButton(
                                    text = "Directions",
                                    leadingIcon = Icons.Rounded.Directions,
                                    onClick = { launchDirections(member) },
                                    modifier = Modifier.weight(1f)
                                )

                                SecondaryButton(
                                    text = "History",
                                    leadingIcon = Icons.Rounded.History,
                                    onClick = onViewHistory,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        // 2x2 Telemetry Stats Grid
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                val speedHeadline = when {
                                    member.status == MemberStatus.PAUSED -> "Paused"
                                    member.status == MemberStatus.LOCATION_OFF -> "GPS Off"
                                    member.speedKmh < 2f -> "0 km/h"
                                    else -> "${member.speedKmh.roundToInt()} km/h"
                                }
                                val speedNote = if (member.isMoving) {
                                    "Heading ${cardinalDirection(member.bearingDegrees)} (${member.bearingDegrees.roundToInt()}°)"
                                } else {
                                    "Stationary · Low power"
                                }

                                DetailStatTile(
                                    icon = Icons.Rounded.Speed,
                                    label = "Current speed",
                                    value = speedHeadline,
                                    caption = speedNote,
                                    modifier = Modifier.weight(1f)
                                )

                                DetailStatTile(
                                    icon = Icons.Rounded.Schedule,
                                    label = "Last updated",
                                    value = member.lastUpdatedLabel,
                                    caption = if (member.isMoving) "10–15s active cadence" else "2–5m still cadence",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Column(
                                    modifier = Modifier
                                        .weight(1f)
                                        .clip(RoundedCornerShape(20.dp))
                                        .background(ext.elevatedCard)
                                        .border(
                                            1.dp,
                                            MaterialTheme.colorScheme.outlineVariant,
                                            RoundedCornerShape(20.dp)
                                        )
                                        .padding(16.dp),
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.BatteryChargingFull,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.primary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        Text(
                                            text = "Device battery",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    BatteryIndicator(
                                        percent = member.batteryPercent,
                                        isCharging = member.isCharging
                                    )
                                    Text(
                                        text = when {
                                            member.isCharging -> "Plugged in & charging"
                                            member.batteryPercent <= 20 -> "Low battery alert"
                                            else -> "Healthy charge level"
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }

                                DetailStatTile(
                                    icon = if (member.historyVisible) Icons.Rounded.Visibility else Icons.Rounded.VisibilityOff,
                                    label = "Route history",
                                    value = if (member.historyVisible) "Visible" else "Hidden",
                                    caption = if (member.historyVisible) "30-day trips available" else "Hidden by member",
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        item {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(MaterialTheme.colorScheme.surfaceContainer)
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Coordinates",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = "%.5f° N, %.5f° E".format(member.lat, member.lng),
                                    style = MaterialTheme.typography.labelMedium.tabular(),
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }
                }
            }
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
        )
    }
}

@Composable
private fun DetailStatTile(
    icon: ImageVector,
    label: String,
    value: String,
    caption: String,
    modifier: Modifier = Modifier
) {
    val ext = FamTheme.colors
    val shape = RoundedCornerShape(20.dp)
    Column(
        modifier = modifier
            .clip(shape)
            .background(ext.elevatedCard)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, shape)
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Text(
            text = value,
            style = MaterialTheme.typography.headlineSmall.tabular(),
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = caption,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun FloatingCircleButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    isActive: Boolean = false
) {
    val ext = FamTheme.colors
    Box(
        modifier = Modifier
            .size(48.dp)
            .shadow(8.dp, CircleShape, ambientColor = ext.softShadow, spotColor = ext.softShadow)
            .clip(CircleShape)
            .background(if (isActive) MaterialTheme.colorScheme.primary else ext.glassSurface)
            .border(1.dp, if (isActive) MaterialTheme.colorScheme.primary else ext.glassBorder, CircleShape)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (isActive) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.size(22.dp)
        )
    }
}

private fun cardinalDirection(deg: Float): String {
    val dirs = listOf("N", "NE", "E", "SE", "S", "SW", "W", "NW")
    val idx = (((deg % 360 + 360) % 360) / 45f).roundToInt() % 8
    return dirs[idx]
}

private val previewDetailMember = FamilyMember(
    uid = "uid_rohan",
    name = "Rohan Silva",
    initials = "RS",
    avatarColorHex = 0xFF4F46E5,
    role = FamilyRole.MEMBER,
    lat = 6.9182,
    lng = 79.8778,
    speedKmh = 44f,
    bearingDegrees = 24f,
    batteryPercent = 74,
    lastUpdatedEpochMs = 0L,
    lastUpdatedLabel = "6s ago",
    placeLabel = "Heading north on Baseline Corridor",
    status = MemberStatus.LIVE
)

@Preview(name = "Member Detail - Light", showBackground = true)
@Composable
private fun MemberDetailLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        MemberDetailScreen(
            member = previewDetailMember,
            session = UserSessionState(themeMode = AppThemeMode.LIGHT),
            onBack = {},
            onViewHistory = {}
        )
    }
}

@Preview(name = "Member Detail - Dark", showBackground = true)
@Composable
private fun MemberDetailDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        MemberDetailScreen(
            member = previewDetailMember,
            session = UserSessionState(themeMode = AppThemeMode.DARK),
            onBack = {},
            onViewHistory = {}
        )
    }
}
