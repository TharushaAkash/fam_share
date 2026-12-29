package com.example.familytracker.ui.screens.family

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AdminPanelSettings
import androidx.compose.material.icons.rounded.ContentCopy
import androidx.compose.material.icons.rounded.Groups
import androidx.compose.material.icons.rounded.PersonRemove
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.Timer
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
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
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextAlign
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
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.InviteCode
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.UserSessionState
import com.example.familytracker.ui.components.BannerTone
import com.example.familytracker.ui.components.EmptyState
import com.example.familytracker.ui.components.ErrorStateCard
import com.example.familytracker.ui.components.MemberAvatar
import com.example.familytracker.ui.components.MemberStatusPill
import com.example.familytracker.ui.components.QrCodeImage
import com.example.familytracker.ui.components.RoleBadge
import com.example.familytracker.ui.components.ScreenSkeletonList
import com.example.familytracker.ui.components.SecondaryButton
import com.example.familytracker.ui.components.StatusBanner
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

@HiltViewModel
class FamilyViewModel @Inject constructor(
    private val repository: FamilyRepository,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val placeNameResolver: PlaceNameResolver,
    private val locationDao: LocationDao
) : ViewModel() {
    val session = repository.sessionState
    val invite = repository.activeInvite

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

    fun regenerateQr() {
        viewModelScope.launch { repository.regenerateInviteCode() }
    }

    fun removeMember(uid: String) {
        viewModelScope.launch { repository.removeMember(uid) }
    }

    fun restoreSampleMembers() {
        viewModelScope.launch { repository.restoreDefaultMembers() }
    }

    fun resetPreviewState() {
        viewModelScope.launch { repository.setPreviewState(ScreenPreviewState.LIVE) }
    }
}

@Composable
fun FamilyRoute(
    onBack: () -> Unit,
    onOpenMemberDetail: (String) -> Unit,
    viewModel: FamilyViewModel = hiltViewModel()
) {
    val session by viewModel.session.collectAsStateWithLifecycle()
    val members by viewModel.members.collectAsStateWithLifecycle()
    val invite by viewModel.invite.collectAsStateWithLifecycle()

    FamilyScreen(
        session = session,
        members = members,
        invite = invite,
        onBack = onBack,
        onOpenMemberDetail = onOpenMemberDetail,
        onRegenerateQr = viewModel::regenerateQr,
        onRemoveMember = viewModel::removeMember,
        onRestoreMembers = viewModel::restoreSampleMembers,
        onResetPreviewState = viewModel::resetPreviewState
    )
}

@Composable
fun FamilyScreen(
    session: UserSessionState,
    members: List<FamilyMember>,
    invite: InviteCode,
    onBack: () -> Unit,
    onOpenMemberDetail: (String) -> Unit,
    onRegenerateQr: () -> Unit,
    onRemoveMember: (String) -> Unit,
    onRestoreMembers: () -> Unit,
    modifier: Modifier = Modifier,
    onResetPreviewState: () -> Unit = {}
) {
    var pendingRemovalMember by remember { mutableStateOf<FamilyMember?>(null) }
    val isAdmin = session.currentUserRole == FamilyRole.ADMIN
    val isOffline = session.previewState == ScreenPreviewState.OFFLINE
    val ext = FamTheme.colors
    val haptics = LocalHapticFeedback.current

    if (pendingRemovalMember != null) {
        val target = pendingRemovalMember!!
        AlertDialog(
            onDismissRequest = { pendingRemovalMember = null },
            shape = RoundedCornerShape(24.dp),
            title = {
                Text(
                    text = "Remove ${target.name}?",
                    style = MaterialTheme.typography.headlineSmall
                )
            },
            text = {
                Text(
                    text = "${target.name} will immediately lose access to ${session.familyName}'s live map and route history. They will need a new invite QR code to rejoin.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                        onRemoveMember(target.uid)
                        pendingRemovalMember = null
                    }
                ) {
                    Text(
                        text = "Remove member",
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            },
            dismissButton = {
                TextButton(onClick = { pendingRemovalMember = null }) {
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
            verticalArrangement = Arrangement.spacedBy(18.dp)
        ) {
            // Top bar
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
                            contentDescription = "Back to map",
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = session.familyName,
                            style = MaterialTheme.typography.headlineSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "${members.size} members · Signed in as ${session.currentUserRole.label}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    RoleBadge(role = session.currentUserRole, isChild = session.isChildSession)
                }
            }

            if (isOffline) {
                item {
                    StatusBanner(
                        title = "Offline — invite generation paused",
                        subtitle = "Generating a new short-lived invite code or removing members requires internet access.",
                        tone = BannerTone.OFFLINE
                    )
                }
            }

            when (session.previewState) {
                ScreenPreviewState.LOADING -> {
                    item { ScreenSkeletonList(count = 3) }
                }

                ScreenPreviewState.EMPTY -> {
                    item {
                        EmptyState(
                            icon = Icons.Rounded.Groups,
                            title = "No other family members yet",
                            description = "Have family members scan your short-lived invite QR code below to join ${session.familyName}.",
                            actionText = "Show sample family",
                            onActionClick = onResetPreviewState
                        )
                    }
                }

                ScreenPreviewState.ERROR -> {
                    item {
                        ErrorStateCard(
                            title = "Could not load family roster",
                            description = "Database rules check or network connection failed while reading family members.",
                            onRetry = onResetPreviewState
                        )
                    }
                }

                ScreenPreviewState.LIVE, ScreenPreviewState.OFFLINE -> {
                    // Invite QR Card (Admin shows scannable QR; Member sees Admin-managed notice)
                    item {
                        val cardShape = RoundedCornerShape(28.dp)
                        if (isAdmin) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(cardShape)
                                    .background(ext.elevatedCard)
                                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, cardShape)
                                    .padding(22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Timer,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(
                                        text = "Short-lived Invite QR · Expires in ${invite.formattedCountdown}",
                                        style = MaterialTheme.typography.labelLarge.tabular(),
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }

                                QrCodeImage(
                                    payload = invite.qrPayload,
                                    size = 204.dp,
                                    contentDescriptionText = "Invite QR code for ${session.familyName}, code ${invite.code}"
                                )

                                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                    Text(
                                        text = invite.code,
                                        style = MaterialTheme.typography.headlineMedium.tabular(),
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Adults and children scan this QR in FamShare to join ${session.familyName}.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        textAlign = TextAlign.Center
                                    )
                                }

                                val context = LocalContext.current
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    SecondaryButton(
                                        text = "Copy code",
                                        leadingIcon = Icons.Rounded.ContentCopy,
                                        enabled = invite.code.isNotBlank() && invite.code != "------",
                                        onClick = {
                                            val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
                                            cm?.setPrimaryClip(ClipData.newPlainText("FamShare Invite", invite.code))
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                    SecondaryButton(
                                        text = "Share",
                                        leadingIcon = Icons.Rounded.Share,
                                        enabled = invite.code.isNotBlank() && invite.code != "------",
                                        onClick = {
                                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                                type = "text/plain"
                                                putExtra(
                                                    Intent.EXTRA_TEXT,
                                                    "Join ${session.familyName} on FamShare! Open FamShare -> Scan invite QR and enter code: ${invite.code} (expires in ${invite.formattedCountdown})."
                                                )
                                            }
                                            runCatching {
                                                context.startActivity(Intent.createChooser(shareIntent, "Share family invite"))
                                            }
                                        },
                                        modifier = Modifier.weight(1f)
                                    )
                                }

                                SecondaryButton(
                                    text = "Generate Fresh 10-Min QR",
                                    leadingIcon = Icons.Rounded.Refresh,
                                    enabled = !isOffline,
                                    onClick = onRegenerateQr
                                )
                            }
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(24.dp))
                                    .background(ext.elevatedCard)
                                    .border(
                                        1.dp,
                                        MaterialTheme.colorScheme.outlineVariant,
                                        RoundedCornerShape(24.dp)
                                    )
                                    .padding(20.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(46.dp)
                                        .clip(CircleShape)
                                        .background(ext.accentContainer),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.AdminPanelSettings,
                                        contentDescription = null,
                                        tint = ext.onAccentContainer
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Invites managed by Family Admin",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Text(
                                        text = "Ask an Admin in ${session.familyName} to show their invite QR code when adding someone new.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    // Member roster header
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Members (${members.size})",
                                style = MaterialTheme.typography.titleLarge,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (members.size < 5) {
                                Text(
                                    text = "Restore removed members",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.clickable(onClick = onRestoreMembers)
                                )
                            }
                        }
                    }

                    items(members, key = { it.uid }) { member ->
                        val itemShape = RoundedCornerShape(20.dp)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(itemShape)
                                .background(ext.elevatedCard)
                                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, itemShape)
                                .clickable { onOpenMemberDetail(member.uid) }
                                .padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            MemberAvatar(
                                initials = member.initials,
                                avatarColorHex = member.avatarColorHex,
                                status = member.status,
                                photoUrl = member.photoUrl,
                                size = 50.dp,
                                isMoving = member.isMoving,
                                bearingDegrees = member.bearingDegrees
                            )

                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Text(
                                    text = member.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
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
                                    text = buildString {
                                        append(if (member.sharing) "Sharing on" else "Sharing off")
                                        append(" · ")
                                        append(if (member.historyVisible) "History visible" else "History hidden")
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis
                                )
                            }

                            // Admin-only remove action (cannot remove self)
                            if (isAdmin && !member.isCurrentUser) {
                                Box(
                                    modifier = Modifier
                                        .defaultMinSize(minWidth = 48.dp, minHeight = 48.dp)
                                        .clip(CircleShape)
                                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.65f))
                                        .clickable(enabled = !isOffline) {
                                            pendingRemovalMember = member
                                        },
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.PersonRemove,
                                        contentDescription = "Remove ${member.name} from family",
                                        tint = MaterialTheme.colorScheme.error,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

private val previewFamilyMembers = listOf(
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
        lastUpdatedEpochMs = 0L,
        lastUpdatedLabel = "Just now",
        placeLabel = "Cinnamon Gardens",
        status = MemberStatus.LIVE,
        isCurrentUser = true
    ),
    FamilyMember(
        uid = "uid_maya",
        name = "Maya Silva",
        initials = "MS",
        avatarColorHex = 0xFF7C3AED,
        role = FamilyRole.MEMBER,
        isChild = true,
        lat = 6.9145,
        lng = 79.8620,
        speedKmh = 24f,
        bearingDegrees = 140f,
        batteryPercent = 63,
        lastUpdatedEpochMs = 0L,
        lastUpdatedLabel = "9s ago",
        placeLabel = "Viharamahadevi Park",
        status = MemberStatus.LIVE
    )
)

private val previewInvite = InviteCode(
    code = "K7P-94M",
    familyId = "fam_silva_01",
    familyName = "Silva Family",
    expiresAtEpochMs = 0L,
    remainingSeconds = 582
)

@Preview(name = "Family Screen - Light", showBackground = true)
@Composable
private fun FamilyLightPreview() {
    FamilyTrackerTheme(darkTheme = false) {
        FamilyScreen(
            session = UserSessionState(currentUserRole = FamilyRole.ADMIN),
            members = previewFamilyMembers,
            invite = previewInvite,
            onBack = {},
            onOpenMemberDetail = {},
            onRegenerateQr = {},
            onRemoveMember = {},
            onRestoreMembers = {}
        )
    }
}

@Preview(name = "Family Screen - Dark", showBackground = true)
@Composable
private fun FamilyDarkPreview() {
    FamilyTrackerTheme(darkTheme = true) {
        FamilyScreen(
            session = UserSessionState(currentUserRole = FamilyRole.ADMIN),
            members = previewFamilyMembers,
            invite = previewInvite,
            onBack = {},
            onOpenMemberDetail = {},
            onRegenerateQr = {},
            onRemoveMember = {},
            onRestoreMembers = {}
        )
    }
}
