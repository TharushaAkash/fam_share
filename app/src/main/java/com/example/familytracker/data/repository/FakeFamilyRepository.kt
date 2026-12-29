package com.example.familytracker.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.familytracker.domain.model.AppThemeMode
import com.example.familytracker.domain.model.DateStripDay
import com.example.familytracker.domain.model.DayRouteHistory
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.InviteCode
import com.example.familytracker.domain.model.MapStyleMode
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.PermissionGrantStatus
import com.example.familytracker.domain.model.PermissionStepId
import com.example.familytracker.domain.model.PermissionStepItem
import com.example.familytracker.domain.model.RoutePoint
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.TimelineSegment
import com.example.familytracker.domain.model.TimelineSegmentType
import com.example.familytracker.domain.model.UserSessionState
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "famshare_phase1_prefs")

@Singleton
class FakeFamilyRepository @Inject constructor(
    @ApplicationContext private val context: Context
) : FamilyRepository {

    override val isLiveCloudBackend: Boolean = false

    private val _isSessionHydrated = MutableStateFlow(false)
    override val isSessionHydrated: StateFlow<Boolean> = _isSessionHydrated.asStateFlow()

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SIGNED_IN = booleanPreferencesKey("signed_in")
        val CHILD_SESSION = booleanPreferencesKey("child_session")
        val JOINED_FAMILY = booleanPreferencesKey("joined_family")
        val PERMISSIONS_DONE = booleanPreferencesKey("permissions_done")
        val FAMILY_NAME = stringPreferencesKey("family_name")
        val SHARING_PAUSED = booleanPreferencesKey("sharing_paused")
        val HISTORY_VISIBLE = booleanPreferencesKey("history_visible")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MAP_STYLE_MODE = stringPreferencesKey("map_style_mode")
        val SHOW_STATE_PILL = booleanPreferencesKey("show_state_pill")
    }

    private val _sessionState = MutableStateFlow(UserSessionState())
    override val sessionState: StateFlow<UserSessionState> = _sessionState.asStateFlow()

    private val _members = MutableStateFlow(buildInitialMembers())
    override val members: StateFlow<List<FamilyMember>> = _members.asStateFlow()

    private val _permissionSteps = MutableStateFlow(buildInitialPermissions())
    override val permissionSteps: StateFlow<List<PermissionStepItem>> = _permissionSteps.asStateFlow()

    private val _activeInvite = MutableStateFlow(
        InviteCode(
            code = "K7P-94M",
            familyId = "fam_silva_01",
            familyName = "Silva Family",
            expiresAtEpochMs = System.currentTimeMillis() + 600_000L,
            remainingSeconds = 600
        )
    )
    override val activeInvite: StateFlow<InviteCode> = _activeInvite.asStateFlow()

    private var tickStep = 0

    init {
        // Hydrate saved preferences from DataStore
        repoScope.launch {
            context.dataStore.data.collect { prefs ->
                val paused = prefs[Keys.SHARING_PAUSED] ?: false
                val histVis = prefs[Keys.HISTORY_VISIBLE] ?: true
                val theme = prefs[Keys.THEME_MODE]?.let {
                    runCatching { AppThemeMode.valueOf(it) }.getOrNull()
                } ?: AppThemeMode.SYSTEM
                val mapStyle = prefs[Keys.MAP_STYLE_MODE]?.let {
                    runCatching { MapStyleMode.valueOf(it) }.getOrNull()
                } ?: MapStyleMode.AUTO

                _sessionState.update { current ->
                    current.copy(
                        hasCompletedOnboarding = prefs[Keys.ONBOARDING_DONE] ?: current.hasCompletedOnboarding,
                        isSignedIn = prefs[Keys.SIGNED_IN] ?: current.isSignedIn,
                        isChildSession = prefs[Keys.CHILD_SESSION] ?: current.isChildSession,
                        hasJoinedFamily = prefs[Keys.JOINED_FAMILY] ?: current.hasJoinedFamily,
                        hasCompletedPermissions = prefs[Keys.PERMISSIONS_DONE] ?: current.hasCompletedPermissions,
                        familyName = prefs[Keys.FAMILY_NAME] ?: current.familyName,
                        isSharingPaused = paused,
                        isHistoryVisible = histVis,
                        themeMode = theme,
                        mapStyleMode = mapStyle,
                        showFloatingStatePill = prefs[Keys.SHOW_STATE_PILL] ?: true
                    )
                }
                syncCurrentUserMemberFlags(paused = paused, historyVisible = histVis)
                _isSessionHydrated.value = true
            }
        }

        // Simulate smooth live GPS glides every 2.8 seconds for moving family members
        repoScope.launch {
            val rohanWaypoints = listOf(
                6.9125 to 79.8772,
                6.9162 to 79.8778,
                6.9204 to 79.8781,
                6.9245 to 79.8774,
                6.9278 to 79.8752,
                6.9245 to 79.8774,
                6.9195 to 79.8779
            )
            val mayaWaypoints = listOf(
                6.9168 to 79.8602,
                6.9145 to 79.8620,
                6.9122 to 79.8638,
                6.9102 to 79.8648,
                6.9126 to 79.8629,
                6.9151 to 79.8612
            )

            while (true) {
                delay(2800L)
                tickStep++
                val rPrev = rohanWaypoints[(tickStep - 1).mod(rohanWaypoints.size)]
                val rNext = rohanWaypoints[tickStep.mod(rohanWaypoints.size)]
                val rBearing = computeBearing(rPrev.first, rPrev.second, rNext.first, rNext.second)

                val mPrev = mayaWaypoints[(tickStep - 1).mod(mayaWaypoints.size)]
                val mNext = mayaWaypoints[tickStep.mod(mayaWaypoints.size)]
                val mBearing = computeBearing(mPrev.first, mPrev.second, mNext.first, mNext.second)

                _members.update { list ->
                    list.map { member ->
                        when (member.uid) {
                            "uid_rohan" -> member.copy(
                                lat = rNext.first,
                                lng = rNext.second,
                                bearingDegrees = rBearing,
                                speedKmh = 38f + (tickStep % 4) * 3f,
                                lastUpdatedEpochMs = System.currentTimeMillis(),
                                lastUpdatedLabel = "Just now"
                            )
                            "uid_maya" -> member.copy(
                                lat = mNext.first,
                                lng = mNext.second,
                                bearingDegrees = mBearing,
                                speedKmh = 24f + (tickStep % 3) * 2f,
                                lastUpdatedEpochMs = System.currentTimeMillis(),
                                lastUpdatedLabel = "4s ago"
                            )
                            else -> member
                        }
                    }
                }
            }
        }

        // Tick short-lived invite QR countdown every second
        repoScope.launch {
            while (true) {
                delay(1000L)
                _activeInvite.update { invite ->
                    val nextRem = (invite.remainingSeconds - 1).coerceAtLeast(0)
                    invite.copy(remainingSeconds = nextRem)
                }
            }
        }
    }

    override suspend fun completeOnboarding() {
        _sessionState.update { it.copy(hasCompletedOnboarding = true) }
        context.dataStore.edit { it[Keys.ONBOARDING_DONE] = true }
    }

    override suspend fun signInWithGoogle(
        idToken: String?,
        rawNonce: String?,
        displayName: String?,
        photoUrl: String?
    ): Result<Unit> {
        delay(350L)
        _sessionState.update {
            it.copy(
                isSignedIn = true,
                isChildSession = false,
                currentUserRole = FamilyRole.ADMIN
            )
        }
        context.dataStore.edit {
            it[Keys.SIGNED_IN] = true
            it[Keys.CHILD_SESSION] = false
        }
        return Result.success(Unit)
    }

    override suspend fun signInAsAdultAnonymous(adultName: String): Result<Unit> =
        signInWithGoogle(displayName = adultName)

    override suspend fun signInAsChild(childName: String): Result<Unit> {
        delay(300L)
        _sessionState.update {
            it.copy(
                isSignedIn = true,
                isChildSession = true,
                currentUserRole = FamilyRole.MEMBER,
                isSharingPaused = false
            )
        }
        context.dataStore.edit {
            it[Keys.SIGNED_IN] = true
            it[Keys.CHILD_SESSION] = true
            it[Keys.SHARING_PAUSED] = false
        }
        return Result.success(Unit)
    }

    override suspend fun createFamily(familyName: String): Result<Unit> {
        val cleaned = familyName.trim().ifEmpty { "Silva Family" }
        delay(300L)
        _sessionState.update {
            it.copy(
                hasJoinedFamily = true,
                familyName = cleaned,
                currentUserRole = FamilyRole.ADMIN
            )
        }
        _activeInvite.update { it.copy(familyName = cleaned) }
        context.dataStore.edit {
            it[Keys.JOINED_FAMILY] = true
            it[Keys.FAMILY_NAME] = cleaned
        }
        return Result.success(Unit)
    }

    override suspend fun joinFamilyWithCode(inviteCode: String, memberName: String?): Result<Unit> {
        delay(350L)
        val normalized = com.example.familytracker.data.remote.InviteQrParser.extractCodeKey(inviteCode)
        if (normalized == null || normalized == "EXPIRED") {
            return Result.failure(IllegalArgumentException("This invite QR code has expired or is invalid. Ask your family Admin for a fresh QR code."))
        }
        _sessionState.update {
            it.copy(
                hasJoinedFamily = true,
                familyName = "Silva Family"
            )
        }
        context.dataStore.edit {
            it[Keys.JOINED_FAMILY] = true
            it[Keys.FAMILY_NAME] = "Silva Family"
        }
        return Result.success(Unit)
    }

    override suspend fun grantPermission(stepId: PermissionStepId) {
        _permissionSteps.update { steps ->
            steps.map { item ->
                if (item.id == stepId) item.copy(status = PermissionGrantStatus.GRANTED)
                else item
            }
        }
    }

    override suspend fun completePermissionsSetup() {
        _permissionSteps.update { steps ->
            steps.map { it.copy(status = PermissionGrantStatus.GRANTED) }
        }
        _sessionState.update { it.copy(hasCompletedPermissions = true) }
        context.dataStore.edit { it[Keys.PERMISSIONS_DONE] = true }
    }

    override suspend fun setSharingPaused(paused: Boolean) {
        if (_sessionState.value.isChildSession) return
        _sessionState.update { it.copy(isSharingPaused = paused) }
        syncCurrentUserMemberFlags(paused = paused, historyVisible = _sessionState.value.isHistoryVisible)
        context.dataStore.edit { it[Keys.SHARING_PAUSED] = paused }
    }

    override suspend fun setHistoryVisible(visible: Boolean) {
        if (_sessionState.value.isChildSession) return
        _sessionState.update { it.copy(isHistoryVisible = visible) }
        syncCurrentUserMemberFlags(paused = _sessionState.value.isSharingPaused, historyVisible = visible)
        context.dataStore.edit { it[Keys.HISTORY_VISIBLE] = visible }
    }

    override suspend fun setHomeLocation(lat: Double, lng: Double, label: String?) {
        _sessionState.update { it.copy(homeLat = lat, homeLng = lng, homeLabel = label) }
    }

    override suspend fun clearHomeLocation() {
        _sessionState.update { it.copy(homeLat = null, homeLng = null, homeLabel = null) }
    }

    override suspend fun clearMyRouteHistory(): Result<Unit> = Result.success(Unit)

    override suspend fun updateProfilePhoto(photoDataUri: String): Result<Unit> {
        _members.update { list ->
            list.map { if (it.isCurrentUser) it.copy(photoUrl = photoDataUri) else it }
        }
        return Result.success(Unit)
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        _sessionState.update { it.copy(themeMode = mode) }
        context.dataStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setMapStyleMode(mode: MapStyleMode) {
        _sessionState.update { it.copy(mapStyleMode = mode) }
        context.dataStore.edit { it[Keys.MAP_STYLE_MODE] = mode.name }
    }

    override suspend fun cycleMapStyle() {
        val next = when (_sessionState.value.mapStyleMode) {
            MapStyleMode.AUTO -> MapStyleMode.LIBERTY
            MapStyleMode.LIBERTY -> MapStyleMode.POSITRON
            MapStyleMode.POSITRON -> MapStyleMode.DARK
            MapStyleMode.DARK -> MapStyleMode.AUTO
        }
        setMapStyleMode(next)
    }

    override suspend fun regenerateInviteCode() {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val part1 = (1..3).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
        val part2 = (1..3).map { alphabet[Random.nextInt(alphabet.length)] }.joinToString("")
        _activeInvite.value = InviteCode(
            code = "$part1-$part2",
            familyId = _sessionState.value.familyId,
            familyName = _sessionState.value.familyName,
            expiresAtEpochMs = System.currentTimeMillis() + 600_000L,
            remainingSeconds = 600
        )
    }

    override suspend fun removeMember(uid: String) {
        _members.update { list -> list.filterNot { it.uid == uid || (it.isCurrentUser && it.uid == uid) } }
    }

    override suspend fun restoreDefaultMembers() {
        _members.value = buildInitialMembers()
        syncCurrentUserMemberFlags(
            paused = _sessionState.value.isSharingPaused,
            historyVisible = _sessionState.value.isHistoryVisible
        )
    }

    override suspend fun setPreviewState(state: ScreenPreviewState) {
        _sessionState.update { it.copy(previewState = state) }
    }

    override suspend fun setShowFloatingStatePill(visible: Boolean) {
        _sessionState.update { it.copy(showFloatingStatePill = visible) }
        context.dataStore.edit { it[Keys.SHOW_STATE_PILL] = visible }
    }

    override suspend fun setCurrentUserRoleForDemo(role: FamilyRole, isChild: Boolean) {
        _sessionState.update {
            it.copy(
                currentUserRole = role,
                isChildSession = isChild,
                isSharingPaused = if (isChild) false else it.isSharingPaused
            )
        }
        _members.update { list ->
            list.map { m ->
                if (m.isCurrentUser) {
                    m.copy(
                        role = role,
                        isChild = isChild,
                        sharing = if (isChild) true else !(_sessionState.value.isSharingPaused),
                        status = if (isChild || !_sessionState.value.isSharingPaused) MemberStatus.LIVE else MemberStatus.PAUSED
                    )
                } else m
            }
        }
    }

    override suspend fun signOut() {
        _sessionState.update {
            it.copy(
                isSignedIn = false,
                hasJoinedFamily = false,
                previewState = ScreenPreviewState.LIVE
            )
        }
        context.dataStore.edit {
            it[Keys.SIGNED_IN] = false
            it[Keys.JOINED_FAMILY] = false
        }
    }

    override suspend fun leaveFamily() {
        _sessionState.update {
            it.copy(
                hasJoinedFamily = false,
                previewState = ScreenPreviewState.LIVE
            )
        }
        context.dataStore.edit {
            it[Keys.JOINED_FAMILY] = false
        }
    }

    override suspend fun deleteFamily(): Result<Unit> {
        leaveFamily()
        return Result.success(Unit)
    }

    override suspend fun resetToOnboarding() {
        _permissionSteps.value = buildInitialPermissions()
        _members.value = buildInitialMembers()
        _sessionState.update {
            it.copy(
                hasCompletedOnboarding = false,
                isSignedIn = false,
                hasJoinedFamily = false,
                hasCompletedPermissions = false,
                previewState = ScreenPreviewState.LIVE
            )
        }
        context.dataStore.edit {
            it[Keys.ONBOARDING_DONE] = false
            it[Keys.SIGNED_IN] = false
            it[Keys.JOINED_FAMILY] = false
            it[Keys.PERMISSIONS_DONE] = false
        }
    }

    override fun getDateStrip(memberUid: String): List<DateStripDay> = listOf(
        DateStripDay("2026-12-22", "Tue", "22", "Dec", hasRecordedRoute = true, totalDistanceKm = 18.4f),
        DateStripDay("2026-12-23", "Wed", "23", "Dec", hasRecordedRoute = true, totalDistanceKm = 24.1f),
        DateStripDay("2026-12-24", "Thu", "24", "Dec", hasRecordedRoute = false, totalDistanceKm = 0f),
        DateStripDay("2026-12-25", "Fri", "25", "Dec", hasRecordedRoute = true, totalDistanceKm = 11.6f),
        DateStripDay("2026-12-26", "Sat", "26", "Dec", hasRecordedRoute = false, totalDistanceKm = 0f),
        DateStripDay("2026-12-27", "Sun", "27", "Dec", hasRecordedRoute = true, totalDistanceKm = 19.2f),
        DateStripDay("2026-12-28", "Mon", "28", "Dec", hasRecordedRoute = true, totalDistanceKm = 16.8f)
    )

    override fun getRouteHistory(memberUid: String, isoDate: String): Flow<DayRouteHistory?> {
        val member = _members.value.find { it.uid == memberUid }
        if (member != null && !member.historyVisible && !member.isCurrentUser) {
            return flowOf(null)
        }
        val stripDay = getDateStrip(memberUid).find { it.isoDate == isoDate }
        if (stripDay != null && !stripDay.hasRecordedRoute) {
            return flowOf(
                DayRouteHistory(
                    memberUid = memberUid,
                    isoDate = isoDate,
                    points = emptyList(),
                    segments = emptyList(),
                    totalDistanceKm = 0f,
                    movingDurationLabel = "0m",
                    maxSpeedKmh = 0,
                    stopsCount = 1
                )
            )
        }
        return flowOf(buildSampleRouteHistory(memberUid, isoDate))
    }

    private fun syncCurrentUserMemberFlags(paused: Boolean, historyVisible: Boolean) {
        _members.update { list ->
            list.map { member ->
                if (member.isCurrentUser) {
                    member.copy(
                        sharing = !paused,
                        historyVisible = historyVisible,
                        status = if (paused) MemberStatus.PAUSED else MemberStatus.LIVE,
                        lastUpdatedLabel = if (paused) "Paused" else "Just now",
                        placeLabel = if (paused) "Location sharing paused by you" else "At Home · Cinnamon Gardens"
                    )
                } else member
            }
        }
    }

    private fun computeBearing(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Float {
        val dLon = Math.toRadians(lng2 - lng1)
        val y = sin(dLon) * cos(Math.toRadians(lat2))
        val x = cos(Math.toRadians(lat1)) * sin(Math.toRadians(lat2)) -
            sin(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * cos(dLon)
        val brng = Math.toDegrees(atan2(y, x))
        return ((brng + 360.0) % 360.0).toFloat()
    }

    private fun buildInitialMembers(): List<FamilyMember> {
        val now = System.currentTimeMillis()
        return listOf(
            FamilyMember(
                uid = "uid_nadia",
                name = "Nadia Silva",
                initials = "NS",
                avatarColorHex = 0xFF2563EB,
                role = FamilyRole.ADMIN,
                isChild = false,
                sharing = true,
                historyVisible = true,
                lat = 6.9114,
                lng = 79.8632,
                speedKmh = 0f,
                bearingDegrees = 0f,
                batteryPercent = 88,
                isCharging = true,
                lastUpdatedEpochMs = now,
                lastUpdatedLabel = "Just now",
                placeLabel = "At Home · Cinnamon Gardens",
                status = MemberStatus.LIVE,
                isCurrentUser = true
            ),
            FamilyMember(
                uid = "uid_rohan",
                name = "Rohan Silva",
                initials = "RS",
                avatarColorHex = 0xFF4F46E5,
                role = FamilyRole.MEMBER,
                isChild = false,
                sharing = true,
                historyVisible = true,
                lat = 6.9162,
                lng = 79.8778,
                speedKmh = 44f,
                bearingDegrees = 18f,
                batteryPercent = 74,
                isCharging = false,
                lastUpdatedEpochMs = now - 6_000L,
                lastUpdatedLabel = "6s ago",
                placeLabel = "Heading north on Baseline Corridor",
                status = MemberStatus.LIVE
            ),
            FamilyMember(
                uid = "uid_maya",
                name = "Maya Silva",
                initials = "MS",
                avatarColorHex = 0xFF7C3AED,
                role = FamilyRole.MEMBER,
                isChild = true,
                sharing = true,
                historyVisible = true,
                lat = 6.9145,
                lng = 79.8620,
                speedKmh = 26f,
                bearingDegrees = 145f,
                batteryPercent = 63,
                isCharging = false,
                lastUpdatedEpochMs = now - 9_000L,
                lastUpdatedLabel = "9s ago",
                placeLabel = "School Shuttle · Viharamahadevi Park",
                status = MemberStatus.LIVE
            ),
            FamilyMember(
                uid = "uid_leo",
                name = "Leo Silva",
                initials = "LS",
                avatarColorHex = 0xFFD97706,
                role = FamilyRole.MEMBER,
                isChild = true,
                sharing = true,
                historyVisible = true,
                lat = 6.8992,
                lng = 79.8682,
                speedKmh = 0f,
                bearingDegrees = 0f,
                batteryPercent = 18,
                isCharging = false,
                lastUpdatedEpochMs = now - 660_000L,
                lastUpdatedLabel = "11m ago",
                placeLabel = "Aquatic Club · Havelock Town",
                status = MemberStatus.STALE
            ),
            FamilyMember(
                uid = "uid_kamala",
                name = "Kamala Perera",
                initials = "KP",
                avatarColorHex = 0xFFBE185D,
                role = FamilyRole.MEMBER,
                isChild = false,
                sharing = false,
                historyVisible = false,
                lat = 6.9248,
                lng = 79.8476,
                speedKmh = 0f,
                bearingDegrees = 0f,
                batteryPercent = 52,
                isCharging = false,
                lastUpdatedEpochMs = now - 2_520_000L,
                lastUpdatedLabel = "42m ago",
                placeLabel = "Galle Face Terrace · GPS turned off",
                status = MemberStatus.LOCATION_OFF
            )
        )
    }

    private fun buildInitialPermissions(): List<PermissionStepItem> = listOf(
        PermissionStepItem(
            id = PermissionStepId.FINE_LOCATION,
            stepNumber = 1,
            title = "Precise Location",
            explanation = "Lets your family see which street or school gate you are at instead of an approximate city circle.",
            privacyNote = "Only shared with members inside your family group.",
            actionLabel = "Allow precise location",
            status = PermissionGrantStatus.GRANTED
        ),
        PermissionStepItem(
            id = PermissionStepId.BACKGROUND_LOCATION,
            stepNumber = 2,
            title = "Background Location (\"Allow all the time\")",
            explanation = "Keeps your live marker updated when your phone is locked in your pocket or backpack during commutes.",
            privacyNote = "A persistent notification is always shown whenever background sharing is active.",
            actionLabel = "Enable all-the-time access",
            status = PermissionGrantStatus.NEEDED
        ),
        PermissionStepItem(
            id = PermissionStepId.NOTIFICATIONS,
            stepNumber = 3,
            title = "Sharing Status Notification",
            explanation = "Required by Android and our no-hidden-tracking rule so you always see when location sharing is running.",
            privacyNote = "Includes a quick 'Pause Sharing' action for adults right in the notification.",
            actionLabel = "Allow notifications",
            status = PermissionGrantStatus.NEEDED
        ),
        PermissionStepItem(
            id = PermissionStepId.BATTERY_OPTIMIZATION,
            stepNumber = 4,
            title = "Unrestricted Battery Usage",
            explanation = "Prevents aggressive OEM battery savers from freezing location updates during long drives.",
            privacyNote = "FamShare adapts automatically—updating every few minutes when you are still to save battery.",
            actionLabel = "Allow unrestricted battery",
            status = PermissionGrantStatus.NEEDED
        )
    )

    private fun buildSampleRouteHistory(memberUid: String, isoDate: String): DayRouteHistory {
        val rawWaypoints = listOf(
            // Stop 1: Home (07:30 - 07:45)
            Triple(6.9114, 79.8632, 0f) to ("07:35 AM" to 96),
            Triple(6.9118, 79.8640, 4f) to ("07:46 AM" to 95),
            // Morning city commute to Hillcrest Academy
            Triple(6.9132, 79.8665, 28f) to ("07:50 AM" to 95),
            Triple(6.9148, 79.8705, 36f) to ("07:54 AM" to 94),
            Triple(6.9158, 79.8748, 46f) to ("07:58 AM" to 94),
            Triple(6.9185, 79.8776, 58f) to ("08:03 AM" to 93),
            Triple(6.9228, 79.8779, 64f) to ("08:07 AM" to 92),
            Triple(6.9265, 79.8768, 34f) to ("08:11 AM" to 92),
            Triple(6.9282, 79.8742, 14f) to ("08:14 AM" to 91),
            // Stop 2: Hillcrest Academy Drop-off / Campus
            Triple(6.9285, 79.8736, 0f) to ("08:16 AM" to 91),
            Triple(6.9284, 79.8728, 8f) to ("08:25 AM" to 90),
            // Fast arterial & expressway run west toward Galle Face Office
            Triple(6.9288, 79.8685, 52f) to ("08:29 AM" to 89),
            Triple(6.9292, 79.8620, 76f) to ("08:33 AM" to 88),
            Triple(6.9286, 79.8555, 78f) to ("08:37 AM" to 88),
            Triple(6.9264, 79.8502, 42f) to ("08:42 AM" to 87),
            Triple(6.9249, 79.8478, 12f) to ("08:46 AM" to 86),
            // Stop 3: Oceanfront Studio / Galle Face
            Triple(6.9246, 79.8475, 0f) to ("01:15 PM" to 81),
            // Afternoon coastal & park return
            Triple(6.9205, 79.8486, 32f) to ("04:35 PM" to 77),
            Triple(6.9154, 79.8504, 38f) to ("04:41 PM" to 76),
            Triple(6.9095, 79.8535, 44f) to ("04:47 PM" to 75),
            Triple(6.9032, 79.8602, 35f) to ("04:54 PM" to 74),
            Triple(6.8994, 79.8678, 18f) to ("05:01 PM" to 73),
            // Stop 4: Havelock Market & Aquatic Club Pickup
            Triple(6.8992, 79.8682, 2f) to ("05:18 PM" to 72),
            // Evening neighborhood walk/drive home
            Triple(6.9038, 79.8672, 26f) to ("05:34 PM" to 71),
            Triple(6.9078, 79.8654, 22f) to ("05:39 PM" to 70),
            Triple(6.9106, 79.8638, 4f) to ("05:44 PM" to 70),
            Triple(6.9114, 79.8632, 0f) to ("05:47 PM" to 69)
        )

        val baseTime = 1_766_889_000_000L
        val points = rawWaypoints.mapIndexed { idx, (coord, meta) ->
            val nextCoord = rawWaypoints.getOrNull(idx + 1)?.first ?: coord
            val brg = if (idx < rawWaypoints.lastIndex) {
                computeBearing(coord.first, coord.second, nextCoord.first, nextCoord.second)
            } else 0f
            RoutePoint(
                id = "pt_${isoDate}_$idx",
                lat = coord.first,
                lng = coord.second,
                speedKmh = coord.third,
                bearingDegrees = brg,
                batteryPercent = meta.second,
                timestampEpochMs = baseTime + idx * 600_000L,
                timeLabel = meta.first
            )
        }

        val segments = listOf(
            TimelineSegment(
                id = "seg_1",
                type = TimelineSegmentType.STOP,
                title = "Home · Cinnamon Gardens",
                timeRangeLabel = "Until 07:45 AM",
                subtitle = "Battery 96% · Wi-Fi connected",
                durationLabel = "Morning start",
                startPointIndex = 0,
                endPointIndex = 1
            ),
            TimelineSegment(
                id = "seg_2",
                type = TimelineSegmentType.TRIP,
                title = "Morning Drive to Hillcrest",
                timeRangeLabel = "07:46 AM – 08:15 AM",
                subtitle = "Via Baseline Corridor",
                distanceKm = 5.4f,
                maxSpeedKmh = 64,
                durationLabel = "29 min",
                startPointIndex = 1,
                endPointIndex = 9
            ),
            TimelineSegment(
                id = "seg_3",
                type = TimelineSegmentType.STOP,
                title = "Hillcrest Academy Gate",
                timeRangeLabel = "08:15 AM – 08:25 AM",
                subtitle = "School drop-off stop",
                durationLabel = "10 min",
                startPointIndex = 9,
                endPointIndex = 10
            ),
            TimelineSegment(
                id = "seg_4",
                type = TimelineSegmentType.TRIP,
                title = "Express Run to Galle Face",
                timeRangeLabel = "08:25 AM – 08:47 AM",
                subtitle = "Via Lakefront & Marine Drive",
                distanceKm = 6.1f,
                maxSpeedKmh = 78,
                durationLabel = "22 min",
                startPointIndex = 10,
                endPointIndex = 16
            ),
            TimelineSegment(
                id = "seg_5",
                type = TimelineSegmentType.STOP,
                title = "Galle Face Studio",
                timeRangeLabel = "08:47 AM – 04:32 PM",
                subtitle = "Stationary · Low-power update interval",
                durationLabel = "7 hr 45 min",
                startPointIndex = 15,
                endPointIndex = 17
            ),
            TimelineSegment(
                id = "seg_6",
                type = TimelineSegmentType.TRIP,
                title = "Evening Pickup & Return Home",
                timeRangeLabel = "04:35 PM – 05:47 PM",
                subtitle = "Via Havelock Aquatic Club",
                distanceKm = 5.3f,
                maxSpeedKmh = 44,
                durationLabel = "48 min driving",
                startPointIndex = 17,
                endPointIndex = 26
            )
        )

        return DayRouteHistory(
            memberUid = memberUid,
            isoDate = isoDate,
            points = points,
            segments = segments,
            totalDistanceKm = 16.8f,
            movingDurationLabel = "1 hr 39 min",
            maxSpeedKmh = 78,
            stopsCount = 4
        )
    }
}
