package com.example.familytracker.ui.screens.history

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Replay
import androidx.compose.material.icons.rounded.Route
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.example.familytracker.data.repository.FamilyRepository
import com.example.familytracker.domain.model.AppThemeMode
import com.example.familytracker.domain.model.DateStripDay
import com.example.familytracker.domain.model.DayRouteHistory
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.MapStyleMode
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.RoutePoint
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.TimelineSegment
import com.example.familytracker.domain.model.TimelineSegmentType
import com.example.familytracker.domain.model.UserSessionState
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.BatteryIndicator
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.FamilyMapView
import com.example.familytracker.ui.components.MapCameraCommand
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.StatChip
import com.example.familytracker.ui.components.StatusBanner
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.FamilyTrackerTheme
import com.example.familytracker.ui.theme.rememberReducedMotion
import com.example.familytracker.ui.theme.tabular
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.math.roundToInt

@HiltViewModel
class HistoryViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val locationDao: com.example.familytracker.data.local.dao.LocationDao
) : ViewModel() {
    val session = repository.sessionState
    val members = repository.members

    private val _selectedMemberUid = MutableStateFlow("")
    private val _selectedDate = MutableStateFlow(java.time.LocalDate.now().toString())
    val selectedDate: StateFlow<String> = _selectedDate.asStateFlow()

    fun bindMember(uid: String) {
        if (_selectedMemberUid.value != uid) {
            _selectedMemberUid.value = uid
        }
    }

    fun selectDate(isoDate: String) {
        _selectedDate.value = isoDate
    }

    fun getDateStrip(uid: String): List<DateStripDay> = repository.getDateStrip(uid)

    @OptIn(ExperimentalCoroutinesApi::class)
    val recordedDates: StateFlow<Set<String>> = _selectedMemberUid
        .flatMapLatest { uid ->
            val famId = repository.sessionState.value.familyId
            if (uid.isBlank() || famId.isBlank()) {
                kotlinx.coroutines.flow.flowOf(emptyList())
            } else {
                locationDao.observeRecordedDates(famId, uid)
            }
        }
        .let { flow ->
            kotlinx.coroutines.flow.flow {
                flow.collect { emit(it.toSet()) }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptySet())

    @OptIn(ExperimentalCoroutinesApi::class)
    val routeHistory: StateFlow<DayRouteHistory?> = _selectedMemberUid
        .flatMapLatest { uid ->
            if (uid.isBlank()) kotlinx.coroutines.flow.flowOf(null)
            else _selectedDate.flatMapLatest { date ->
                repository.getRouteHistory(uid, date)
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun resetPreviewState() {
        viewModelScope.launch { repository.setPreviewState(ScreenPreviewState.LIVE) }
    }
}

@Composable
fun HistoryRoute(
    memberUid: String,
    onBack: () -> Unit,
    viewModel: HistoryViewModel = hiltViewModel()
) {
    LaunchedEffect(memberUid) {
        viewModel.bindMember(memberUid)
    }

    val session by viewModel.session.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val selectedDate by viewModel.selectedDate.collectAsStateWithLifecycle()
    val history by viewModel.routeHistory.collectAsStateWithLifecycle()
    val recordedDates by viewModel.recordedDates.collectAsStateWithLifecycle()

    val member = members.find { it.uid == memberUid } ?: members.firstOrNull()
    val stripDays = remember(memberUid, recordedDates) {
        viewModel.getDateStrip(memberUid).map { day ->
            if (recordedDates.isNotEmpty()) {
                day.copy(hasRecordedRoute = day.isoDate in recordedDates)
            } else {
                day
            }
        }
    }

    HistoryScreen(
        member = member,
        dateStrip = stripDays,
        selectedDate = selectedDate,
        history = history,
        session = session,
        onSelectDate = viewModel::selectDate,
        onBack = onBack,
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun HistoryScreen(
    member: FamilyMember?,
    dateStrip: List<DateStripDay>,
    selectedDate: String,
    history: DayRouteHistory?,
    session: UserSessionState,
    onSelectDate: (String) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    onResetPreviewState: () -> Unit = {}
) {
    val reduceMotion = rememberReducedMotion()
    val haptics = LocalHapticFeedback.current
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

    var scrubberProgress by rememberSaveable(selectedDate) { mutableFloatStateOf(0f) }
    var isPlaying by rememberSaveable(selectedDate) { mutableStateOf(false) }
    var selectedSegmentId by rememberSaveable(selectedDate) { mutableStateOf<String?>(null) }

    val points = history?.points.orEmpty()

    // Day replay coroutine animation
    LaunchedEffect(isPlaying, points.size, reduceMotion) {
        if (isPlaying && points.size >= 2) {
            if (scrubberProgress >= 0.99f) scrubberProgress = 0f
            val stepIncrement = if (reduceMotion) 0.12f else 0.025f
            val frameDelay = if (reduceMotion) 350L else 110L
            while (isPlaying && scrubberProgress < 1f) {
                delay(frameDelay)
                scrubberProgress = (scrubberProgress + stepIncrement).coerceAtMost(1f)
                if (scrubberProgress >= 1f) {
                    isPlaying = false
                }
            }
        }
    }

    val interpolatedReplayPoint: RoutePoint? = remember(points, scrubberProgress) {
        if (points.isEmpty()) null
        else if (points.size == 1) points.first()
        else {
            val scaled = scrubberProgress * (points.size - 1)
            val idxA = scaled.toInt().coerceIn(0, points.lastIndex)
            val idxB = (idxA + 1).coerceAtMost(points.lastIndex)
            val frac = (scaled - idxA).coerceIn(0f, 1f)
            val a = points[idxA]
            val b = points[idxB]
            a.copy(
                lat = a.lat + (b.lat - a.lat) * frac,
                lng = a.lng + (b.lng - a.lng) * frac,
                speedKmh = a.speedKmh + (b.speedKmh - a.speedKmh) * frac,
                timeLabel = if (frac < 0.5f) a.timeLabel else b.timeLabel,
                batteryPercent = (a.batteryPercent + (b.batteryPercent - a.batteryPercent) * frac).roundToInt()
            )
        }
    }

    val highlightedRange: IntRange? = remember(history, selectedSegmentId) {
        history?.segments?.find { it.id == selectedSegmentId }?.let {
            it.startPointIndex..it.endPointIndex
        }
    }

    val isHistoryHiddenByOwner = member != null && !member.historyVisible && !member.isCurrentUser

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding(),
            contentPadding = PaddingValues(bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // 1. Header Bar
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 12.dp),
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

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "${member?.name ?: "Member"} · History",
                            style = MaterialTheme.typography.titleLarge,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Kept for 30 days · Cached locally in Room",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 2. 30-Day Date Strip (auto-scrolls to Today)
            item {
                val stripState = rememberLazyListState()
                LaunchedEffect(dateStrip.size) {
                    val idx = dateStrip.indexOfFirst { it.isoDate == selectedDate }
                        .takeIf { it >= 0 } ?: (dateStrip.lastIndex).coerceAtLeast(0)
                    if (dateStrip.isNotEmpty()) {
                        stripState.scrollToItem(idx)
                    }
                }
                LazyRow(
                    state = stripState,
                    contentPadding = PaddingValues(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(dateStrip, key = { it.isoDate }) { day ->
                        val isSelected = day.isoDate == selectedDate
                        val pillShape = RoundedCornerShape(20.dp)
                        Column(
                            modifier = Modifier
                                .defaultMinSize(minWidth = 64.dp, minHeight = 76.dp)
                                .clip(pillShape)
                                .background(
                                    if (isSelected) MaterialTheme.colorScheme.primary
                                    else ext.elevatedCard
                                )
                                .border(
                                    width = 1.dp,
                                    color = if (isSelected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    shape = pillShape
                                )
                                .clickable {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    isPlaying = false
                                    selectedSegmentId = null
                                    onSelectDate(day.isoDate)
                                }
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = day.weekdayShort,
                                style = MaterialTheme.typography.labelSmall,
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.85f)
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = day.dayNumber,
                                style = MaterialTheme.typography.titleMedium.tabular(),
                                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                                else MaterialTheme.colorScheme.onSurface
                            )
                            Box(
                                modifier = Modifier
                                    .size(6.dp)
                                    .clip(CircleShape)
                                    .background(
                                        when {
                                            !day.hasRecordedRoute -> Color.Transparent
                                            isSelected -> MaterialTheme.colorScheme.onPrimary
                                            else -> ext.accent
                                        }
                                    )
                            )
                        }
                    }
                }
            }

            if (session.previewState == ScreenPreviewState.OFFLINE) {
                item {
                    StatusBanner(
                        title = "Offline — viewing Room cached history",
                        subtitle = "Previously downloaded routes remain available without internet.",
                        tone = BannerTone.OFFLINE,
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }

            when {
                session.previewState == ScreenPreviewState.LOADING -> {
                    item {
                        ScreenSkeletonList(
                            count = 3,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                session.previewState == ScreenPreviewState.ERROR -> {
                    item {
                        ErrorStateCard(
                            title = "Could not load route history",
                            description = "Reading history nodes failed. Verify your connection or database permissions.",
                            onRetry = onResetPreviewState,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                isHistoryHiddenByOwner -> {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.VisibilityOff,
                            title = "${member.name.substringBefore(" ")} hid route history",
                            description = "Adults in FamShare can choose to share live location while keeping past daily routes private.",
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                session.previewState == ScreenPreviewState.EMPTY || points.isEmpty() -> {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Route,
                            title = "No trips recorded on this day",
                            description = "${member?.name ?: "Member"} stayed stationary or had location sharing paused all day.",
                            actionText = if (session.previewState == ScreenPreviewState.EMPTY) "Restore sample route" else null,
                            onActionClick = if (session.previewState == ScreenPreviewState.EMPTY) onResetPreviewState else null,
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }

                else -> {
                    // 3. Speed-Colored Route Map + Speed Legend
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(276.dp)
                                    .clip(RoundedCornerShape(24.dp))
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(24.dp)
                                    )
                            ) {
                                FamilyMapView(
                                    members = emptyList(),
                                    isDarkMap = isDarkMap,
                                    mapStyleMode = session.mapStyleMode,
                                    cameraCommand = if (isPlaying && interpolatedReplayPoint != null) {
                                        MapCameraCommand.CenterOn(
                                            lat = interpolatedReplayPoint.lat,
                                            lng = interpolatedReplayPoint.lng,
                                            zoom = 15.2,
                                            token = (scrubberProgress * 100).roundToInt()
                                        )
                                    } else {
                                        MapCameraCommand.FitPoints(
                                            points = points.map { it.lat to it.lng },
                                            bottomPaddingDp = 48,
                                            token = selectedDate.hashCode() + points.size
                                        )
                                    },
                                    routePoints = points,
                                    highlightedRouteRange = highlightedRange,
                                    replayPoint = if (points.size >= 2) interpolatedReplayPoint else points.firstOrNull(),
                                    replayMember = member
                                )
                            }

                            // Speed Legend Strip (Color + Explicit Speed Range Labels)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(ext.elevatedCard)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(16.dp)
                                    )
                                    .horizontalScroll(rememberScrollState())
                                    .padding(horizontal = 14.dp, vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Speed:",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                SpeedLegendItem(color = ext.speedSlow, label = "<5 km/h Walk")
                                SpeedLegendItem(color = ext.speedCity, label = "5–40 City")
                                SpeedLegendItem(color = ext.speedArterial, label = "40–70 Arterial")
                                SpeedLegendItem(color = ext.speedHighway, label = "70+ Highway")
                            }
                        }
                    }

                    // 4. Play Button & Day Scrubber Card (only active when 2+ real GPS points recorded)
                    item {
                        val cardShape = RoundedCornerShape(24.dp)
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp)
                                .clip(cardShape)
                                .background(ext.elevatedCard)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                                .padding(18.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (points.size < 2) {
                                Text(
                                    text = "Recording today's route",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    text = "1 GPS point saved so far (${points.firstOrNull()?.timeLabel.orEmpty()}). Move around for a few minutes and day replay will activate automatically.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            } else {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column {
                                        Text(
                                            text = "Replay the day",
                                            style = MaterialTheme.typography.titleMedium,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = interpolatedReplayPoint?.timeLabel ?: points.first().timeLabel,
                                            style = MaterialTheme.typography.headlineSmall.tabular(),
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }

                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        if (interpolatedReplayPoint != null) {
                                            StatChip(
                                                value = "${interpolatedReplayPoint.speedKmh.roundToInt()} km/h",
                                                icon = Icons.Rounded.Speed
                                            )
                                            BatteryIndicator(
                                                percent = interpolatedReplayPoint.batteryPercent
                                            )
                                        }
                                    }
                                }

                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(52.dp)
                                            .clip(CircleShape)
                                            .background(MaterialTheme.colorScheme.primary)
                                            .clickable {
                                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                                isPlaying = !isPlaying
                                            },
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = when {
                                                isPlaying -> Icons.Rounded.Pause
                                                scrubberProgress >= 0.99f -> Icons.Rounded.Replay
                                                else -> Icons.Rounded.PlayArrow
                                            },
                                            contentDescription = if (isPlaying) "Pause day replay" else "Play day replay",
                                            tint = MaterialTheme.colorScheme.onPrimary,
                                            modifier = Modifier.size(26.dp)
                                        )
                                    }

                                    Slider(
                                        value = scrubberProgress,
                                        onValueChange = { value ->
                                            isPlaying = false
                                            scrubberProgress = value
                                        },
                                        colors = SliderDefaults.colors(
                                            thumbColor = MaterialTheme.colorScheme.primary,
                                            activeTrackColor = MaterialTheme.colorScheme.primary
                                        ),
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                if (history != null) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(
                                            text = "${history.totalDistanceKm} km total",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            text = "${history.movingDurationLabel} active · Top ${history.maxSpeedKmh} km/h",
                                            style = MaterialTheme.typography.labelMedium.tabular(),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    // 5. Timeline of Stops & Trips
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Stops & Trips Timeline",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (selectedSegmentId != null) {
                                Text(
                                    text = "Show full route",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable { selectedSegmentId = null }
                                )
                            }
                        }
                    }

                    items(history?.segments.orEmpty(), key = { it.id }) { segment ->
                        TimelineSegmentCard(
                            segment = segment,
                            isSelected = segment.id == selectedSegmentId,
                            onClick = {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                isPlaying = false
                                selectedSegmentId = if (selectedSegmentId == segment.id) null else segment.id
                                if (points.size > 1) {
                                    scrubberProgress = (segment.startPointIndex.toFloat() / points.lastIndex)
                                        .coerceIn(0f, 1f)
                                }
                            },
                            modifier = Modifier.padding(horizontal = 16.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SpeedLegendItem(
    color: Color,
    label: String
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Box(
            modifier = Modifier
                .width(16.dp)
                .height(6.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall.tabular(),
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TimelineSegmentCard(
    segment: TimelineSegment,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val ext = FamTheme.colors
    val isTrip = segment.type == TimelineSegmentType.TRIP
    val shape = RoundedCornerShape(20.dp)

    Row(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(if (isSelected) ext.accentContainer else ext.elevatedCard)
            .border(
                width = if (isSelected) 1.5.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.outlineVariant,
                shape = shape
            )
            .clickable(onClick = onClick)
            .padding(16.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.Top
    ) {
        Box(
            modifier = Modifier
                .size(42.dp)
                .clip(CircleShape)
                .background(
                    if (isTrip) MaterialTheme.colorScheme.primary.copy(alpha = 0.14f)
                    else MaterialTheme.colorScheme.secondaryContainer
                ),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isTrip) Icons.Rounded.DirectionsCar else Icons.Rounded.Place,
                contentDescription = segment.type.name,
                tint = if (isTrip) MaterialTheme.colorScheme.primary
                else MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.size(20.dp)
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = segment.title,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (isSelected) ext.onAccentContainer else MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f)
                )
                Text(
                    text = segment.durationLabel,
                    style = MaterialTheme.typography.labelMedium.tabular(),
                    color = MaterialTheme.colorScheme.primary
                )
            }

            Text(
                text = segment.timeRangeLabel,
                style = MaterialTheme.typography.labelMedium.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = buildString {
                    append(segment.subtitle)
                    if (segment.distanceKm != null) append(" · ${segment.distanceKm} km")
                    if (segment.maxSpeedKmh != null) append(" · Max ${segment.maxSpeedKmh} km/h")
                },
                style = MaterialTheme.typography.bodySmall.tabular(),
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private val previewHistoryMember = FamilyMember(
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
    placeLabel = "Baseline Corridor",
    status = MemberStatus.LIVE
)

private val previewDateStrip = listOf(
    DateStripDay("2026-12-27", "Sun", "27", "Dec", true, 19.2f),
    DateStripDay("2026-12-28", "Mon", "28", "Dec", true, 16.8f)
)

private val previewHistoryData = DayRouteHistory(
    memberUid = "uid_rohan",
    isoDate = "2026-12-28",
    points = listOf(
        RoutePoint("p1", 6.9114, 79.8632, 0f, 35f, 95, 0L, "07:45 AM"),
        RoutePoint("p2", 6.9195, 79.8768, 48f, 18f, 91, 1L, "08:05 AM"),
        RoutePoint("p3", 6.9255, 79.8495, 74f, 265f, 87, 2L, "08:40 AM")
    ),
    segments = listOf(
        TimelineSegment(
            id = "s1",
            type = TimelineSegmentType.STOP,
            title = "Home · Cinnamon Gardens",
            timeRangeLabel = "Until 07:45 AM",
            subtitle = "Morning departure",
            durationLabel = "Start",
            startPointIndex = 0,
            endPointIndex = 1
        ),
        TimelineSegment(
            id = "s2",
            type = TimelineSegmentType.TRIP,
            title = "Morning Commute",
            timeRangeLabel = "07:45 AM – 08:40 AM",
            subtitle = "Via Baseline & Lakefront",
            distanceKm = 11.5f,
            maxSpeedKmh = 74,
            durationLabel = "55 min",
            startPointIndex = 0,
            endPointIndex = 2
        )
    ),
    totalDistanceKm = 16.8f,
    movingDurationLabel = "1 hr 39 min",
    maxSpeedKmh = 74,
    stopsCount = 2
)

@Preview(name = "History - Light", showBackground = true)
@Composable
private fun HistoryLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        HistoryScreen(
            member = previewHistoryMember,
            dateStrip = previewDateStrip,
            selectedDate = "2026-12-28",
            history = previewHistoryData,
            session = UserSessionState(themeMode = AppThemeMode.LIGHT),
            onSelectDate = {},
            onBack = {}
        )
    }
}

@Preview(name = "History - Dark", showBackground = true)
@Composable
private fun HistoryDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        HistoryScreen(
            member = previewHistoryMember,
            dateStrip = previewDateStrip,
            selectedDate = "2026-12-28",
            history = previewHistoryData,
            session = UserSessionState(themeMode = AppThemeMode.DARK),
            onSelectDate = {},
            onBack = {}
        )
    }
}
