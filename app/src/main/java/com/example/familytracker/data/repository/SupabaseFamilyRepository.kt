package com.example.familytracker.data.repository

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.example.familytracker.BuildConfig
import com.example.familytracker.data.device.ConnectivityMonitor
import com.example.familytracker.data.device.DeviceStatusMonitor
import com.example.familytracker.data.device.PlaceNameResolver
import com.example.familytracker.data.local.dao.LocationDao
import com.example.familytracker.data.local.entity.CachedHistoryPointEntity
import com.example.familytracker.data.remote.InviteQrParser
import com.example.familytracker.data.remote.SupabaseClientHolder
import com.example.familytracker.data.remote.dto.CreateFamilyRpcResponse
import com.example.familytracker.data.remote.dto.FamilyMemberRowDto
import com.example.familytracker.data.remote.dto.FamilyRowDto
import com.example.familytracker.data.remote.dto.JoinFamilyRpcResponse
import com.example.familytracker.data.remote.dto.LiveLocationRowDto
import com.example.familytracker.data.remote.dto.LocationHistoryRowDto
import com.example.familytracker.data.remote.dto.RegenerateInviteRpcResponse
import com.example.familytracker.domain.RouteTimelineBuilder
import com.example.familytracker.domain.model.AppThemeMode
import com.example.familytracker.domain.model.DateStripDay
import com.example.familytracker.domain.model.DayRouteHistory
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.InviteCode
import com.example.familytracker.domain.model.MapStyleMode
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.PermissionStepId
import com.example.familytracker.domain.model.PermissionStepItem
import com.example.familytracker.domain.model.RoutePoint
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.UserSessionState
import dagger.hilt.android.qualifiers.ApplicationContext
import io.github.jan.supabase.SupabaseClient
import io.github.jan.supabase.auth.auth
import io.github.jan.supabase.auth.providers.Google
import io.github.jan.supabase.auth.providers.builtin.IDToken
import io.github.jan.supabase.auth.status.SessionStatus
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.realtime.PostgresAction
import io.github.jan.supabase.realtime.RealtimeChannel
import io.github.jan.supabase.realtime.channel
import io.github.jan.supabase.realtime.postgresChangeFlow
import io.github.jan.supabase.realtime.realtime
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.TextStyle
import java.util.Locale
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.abs

private val Context.supabasePrefsStore: DataStore<Preferences> by preferencesDataStore(name = "famshare_supabase_prefs")

@Singleton
class SupabaseFamilyRepository @Inject constructor(
    @ApplicationContext private val context: Context,
    private val deviceStatusMonitor: DeviceStatusMonitor,
    private val connectivityMonitor: ConnectivityMonitor,
    private val placeNameResolver: PlaceNameResolver,
    private val locationDao: LocationDao,
    private val supabaseHolder: SupabaseClientHolder
) : FamilyRepository {

    override val isLiveCloudBackend: Boolean = true

    private val repoScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val supabase: SupabaseClient
        get() = supabaseHolder.client

    private object Keys {
        val ONBOARDING_DONE = booleanPreferencesKey("onboarding_done")
        val SIGNED_IN = booleanPreferencesKey("signed_in")
        val HAS_JOINED_FAMILY = booleanPreferencesKey("has_joined_family")
        val FAMILY_ID = stringPreferencesKey("family_id")
        val FAMILY_NAME = stringPreferencesKey("family_name")
        val USER_ROLE = stringPreferencesKey("user_role")
        val CURRENT_UID = stringPreferencesKey("current_uid")
        val PERMISSIONS_DONE = booleanPreferencesKey("permissions_done")
        val SHARING_PAUSED = booleanPreferencesKey("sharing_paused")
        val HISTORY_VISIBLE = booleanPreferencesKey("history_visible")
        val DISPLAY_NAME = stringPreferencesKey("display_name")
        val PHOTO_URL = stringPreferencesKey("photo_url")
        val IS_CHILD = booleanPreferencesKey("is_child")
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val MAP_STYLE_MODE = stringPreferencesKey("map_style_mode")
        val SHOW_STATE_PILL = booleanPreferencesKey("show_state_pill")
        val HOME_LAT = doublePreferencesKey("home_lat")
        val HOME_LNG = doublePreferencesKey("home_lng")
        val HOME_LABEL = stringPreferencesKey("home_label")
    }

    private val _isSessionHydrated = MutableStateFlow(false)
    override val isSessionHydrated: StateFlow<Boolean> = _isSessionHydrated.asStateFlow()

    private val _sessionState = MutableStateFlow(UserSessionState(showFloatingStatePill = false))
    override val sessionState: StateFlow<UserSessionState> = _sessionState.asStateFlow()

    private val _members = MutableStateFlow<List<FamilyMember>>(emptyList())
    override val members: StateFlow<List<FamilyMember>> = _members.asStateFlow()

    private val _permissionSteps = MutableStateFlow(deviceStatusMonitor.buildRealPermissionSteps())
    override val permissionSteps: StateFlow<List<PermissionStepItem>> = _permissionSteps.asStateFlow()

    private val _activeInvite = MutableStateFlow(
        InviteCode(
            code = "------",
            familyId = "",
            familyName = "",
            expiresAtEpochMs = 0L,
            remainingSeconds = 0
        )
    )
    override val activeInvite: StateFlow<InviteCode> = _activeInvite.asStateFlow()

    private var cachedDisplayName: String = "Family Member"
    private var cachedPhotoUrl: String? = null
    private var cachedIsChild: Boolean = false

    private var activeChannel: RealtimeChannel? = null
    private var realtimeJob: Job? = null
    private var activeFamilyObserved: String? = null

    private val avatarPalette = listOf(
        0xFF2563EB, 0xFF4F46E5, 0xFF7C3AED, 0xFFD97706, 0xFFE11D48, 0xFF0284C7
    )

    init {
        // Hydrate full persisted session snapshot from DataStore immediately on cold start
        repoScope.launch {
            context.supabasePrefsStore.data.collect { prefs ->
                cachedDisplayName = prefs[Keys.DISPLAY_NAME] ?: cachedDisplayName
                cachedPhotoUrl = prefs[Keys.PHOTO_URL]
                cachedIsChild = prefs[Keys.IS_CHILD] ?: false

                val theme = prefs[Keys.THEME_MODE]?.let {
                    runCatching { AppThemeMode.valueOf(it) }.getOrNull()
                } ?: AppThemeMode.SYSTEM
                val mapStyle = prefs[Keys.MAP_STYLE_MODE]?.let {
                    runCatching { MapStyleMode.valueOf(it) }.getOrNull()
                } ?: MapStyleMode.AUTO
                val savedRole = prefs[Keys.USER_ROLE]?.let {
                    runCatching { FamilyRole.valueOf(it) }.getOrNull()
                } ?: FamilyRole.MEMBER

                val persistedSignedIn = prefs[Keys.SIGNED_IN] ?: false
                val persistedJoined = prefs[Keys.HAS_JOINED_FAMILY] ?: false
                val persistedFamId = prefs[Keys.FAMILY_ID].orEmpty()
                val persistedFamName = prefs[Keys.FAMILY_NAME].orEmpty()
                val persistedUid = prefs[Keys.CURRENT_UID].orEmpty()

                _sessionState.update { current ->
                    current.copy(
                        hasCompletedOnboarding = prefs[Keys.ONBOARDING_DONE] ?: current.hasCompletedOnboarding,
                        isSignedIn = if (_isSessionHydrated.value) current.isSignedIn else persistedSignedIn,
                        hasJoinedFamily = if (_isSessionHydrated.value) current.hasJoinedFamily else persistedJoined,
                        familyId = if (_isSessionHydrated.value) current.familyId else persistedFamId,
                        familyName = if (_isSessionHydrated.value) current.familyName else persistedFamName,
                        currentUserUid = if (_isSessionHydrated.value) current.currentUserUid else persistedUid,
                        currentUserRole = if (_isSessionHydrated.value) current.currentUserRole else savedRole,
                        hasCompletedPermissions = prefs[Keys.PERMISSIONS_DONE] ?: current.hasCompletedPermissions,
                        isSharingPaused = prefs[Keys.SHARING_PAUSED] ?: current.isSharingPaused,
                        isHistoryVisible = prefs[Keys.HISTORY_VISIBLE] ?: current.isHistoryVisible,
                        isChildSession = cachedIsChild,
                        themeMode = theme,
                        mapStyleMode = mapStyle,
                        showFloatingStatePill = prefs[Keys.SHOW_STATE_PILL] ?: false,
                        homeLat = prefs[Keys.HOME_LAT],
                        homeLng = prefs[Keys.HOME_LNG],
                        homeLabel = prefs[Keys.HOME_LABEL]
                    )
                }
                _isSessionHydrated.value = true
            }
        }

        // Observe Supabase Auth session status without wiping cached session during offline/initializing states
        repoScope.launch {
            if (BuildConfig.SUPABASE_URL.isBlank() || BuildConfig.SUPABASE_ANON_KEY.isBlank()) return@launch
            supabase.auth.sessionStatus.collect { status ->
                when (status) {
                    is SessionStatus.Authenticated -> {
                        val uid = status.session.user?.id ?: return@collect
                        hydrateAuthenticatedUser(uid)
                    }
                    is SessionStatus.NotAuthenticated -> {
                        if (status.isSignOut) {
                            detachRealtime()
                            _members.value = emptyList()
                            clearPersistedAuthAndFamily()
                            _sessionState.update {
                                it.copy(
                                    isSignedIn = false,
                                    hasJoinedFamily = false,
                                    familyId = "",
                                    familyName = ""
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }

        // Live 1-second countdown ticker for short-lived invite QR
        repoScope.launch {
            while (true) {
                delay(1000L)
                _activeInvite.update { invite ->
                    if (invite.expiresAtEpochMs <= 0L) invite
                    else {
                        val rem = ((invite.expiresAtEpochMs - System.currentTimeMillis()) / 1000L)
                            .toInt()
                            .coerceAtLeast(0)
                        invite.copy(remainingSeconds = rem)
                    }
                }
            }
        }
    }

    private suspend fun persistSessionSnapshot(
        signedIn: Boolean,
        joinedFamily: Boolean,
        familyId: String,
        familyName: String,
        role: FamilyRole,
        uid: String,
        isChild: Boolean
    ) {
        context.supabasePrefsStore.edit {
            it[Keys.SIGNED_IN] = signedIn
            it[Keys.HAS_JOINED_FAMILY] = joinedFamily
            it[Keys.FAMILY_ID] = familyId
            it[Keys.FAMILY_NAME] = familyName
            it[Keys.USER_ROLE] = role.name
            it[Keys.CURRENT_UID] = uid
            it[Keys.IS_CHILD] = isChild
        }
    }

    private suspend fun clearPersistedAuthAndFamily() {
        context.supabasePrefsStore.edit {
            it[Keys.SIGNED_IN] = false
            it[Keys.HAS_JOINED_FAMILY] = false
            it[Keys.FAMILY_ID] = ""
            it[Keys.FAMILY_NAME] = ""
            it[Keys.CURRENT_UID] = ""
        }
    }

    private suspend fun hydrateAuthenticatedUser(uid: String) {
        _sessionState.update {
            it.copy(
                isSignedIn = true,
                currentUserUid = uid
            )
        }
        context.supabasePrefsStore.edit {
            it[Keys.SIGNED_IN] = true
            it[Keys.CURRENT_UID] = uid
        }

        // If offline on cold start, keep persisted family membership intact instead of resetting to FamilySetup
        if (!connectivityMonitor.isOnlineNow()) return

        val myMembershipsResult = runCatching {
            supabase.postgrest.from("family_members")
                .select {
                    filter { eq("user_id", uid) }
                }
                .decodeList<FamilyMemberRowDto>()
        }

        // If network request failed transiently, preserve cached session
        val myMemberships = myMembershipsResult.getOrNull() ?: return

        val membership = myMemberships.firstOrNull()
        if (membership != null) {
            val famRow = runCatching {
                supabase.postgrest.from("families")
                    .select {
                        filter { eq("id", membership.familyId) }
                    }
                    .decodeSingle<FamilyRowDto>()
            }.getOrNull()

            val famName = famRow?.name ?: _sessionState.value.familyName.ifBlank { "My Family" }
            val role = if (membership.role.equals("admin", ignoreCase = true)) {
                FamilyRole.ADMIN
            } else {
                FamilyRole.MEMBER
            }

            _sessionState.update {
                it.copy(
                    hasJoinedFamily = true,
                    familyId = membership.familyId,
                    familyName = famName,
                    currentUserRole = role,
                    isChildSession = membership.isChild,
                    isSharingPaused = !membership.sharing,
                    isHistoryVisible = membership.historyVisible
                )
            }
            persistSessionSnapshot(
                signedIn = true,
                joinedFamily = true,
                familyId = membership.familyId,
                familyName = famName,
                role = role,
                uid = uid,
                isChild = membership.isChild
            )

            refreshFamilyRosterAndLocations(membership.familyId)
            attachRealtime(membership.familyId)

            if (role == FamilyRole.ADMIN && _activeInvite.value.remainingSeconds <= 0) {
                regenerateInviteCode()
            }
        } else {
            detachRealtime()
            _members.value = emptyList()
            persistSessionSnapshot(
                signedIn = true,
                joinedFamily = false,
                familyId = "",
                familyName = "",
                role = FamilyRole.MEMBER,
                uid = uid,
                isChild = cachedIsChild
            )
            _sessionState.update {
                it.copy(
                    hasJoinedFamily = false,
                    familyId = "",
                    familyName = ""
                )
            }
        }
    }

    private suspend fun refreshFamilyRosterAndLocations(familyId: String) {
        val uid = supabase.auth.currentUserOrNull()?.id
        val memberRows = runCatching {
            supabase.postgrest.from("family_members")
                .select {
                    filter { eq("family_id", familyId) }
                }
                .decodeList<FamilyMemberRowDto>()
        }.getOrElse { return }

        // If current user was removed by Admin, reset cleanly
        val myRow = if (uid != null) memberRows.find { it.userId == uid } else null
        if (uid != null && myRow == null) {
            detachRealtime()
            _members.value = emptyList()
            _sessionState.update {
                it.copy(hasJoinedFamily = false, familyId = "", familyName = "")
            }
            return
        }

        if (myRow != null) {
            _sessionState.update {
                it.copy(
                    currentUserRole = if (myRow.role.equals("admin", true)) FamilyRole.ADMIN else FamilyRole.MEMBER,
                    isChildSession = myRow.isChild,
                    isSharingPaused = !myRow.sharing,
                    isHistoryVisible = myRow.historyVisible
                )
            }
        }

        val liveRows = runCatching {
            supabase.postgrest.from("live_locations")
                .select {
                    filter { eq("family_id", familyId) }
                }
                .decodeList<LiveLocationRowDto>()
        }.getOrDefault(emptyList())

        val liveByUid = liveRows.associateBy { it.userId }
        val now = System.currentTimeMillis()

        val mapped = memberRows.map { row ->
            val live = liveByUid[row.userId]
            val recordedMs = live?.recordedAt?.let {
                runCatching { Instant.parse(it).toEpochMilli() }.getOrDefault(0L)
            } ?: 0L
            val ageMs = if (recordedMs > 0L) (now - recordedMs).coerceAtLeast(0L) else Long.MAX_VALUE

            val status = when {
                !row.sharing -> MemberStatus.PAUSED
                live == null || recordedMs <= 0L -> MemberStatus.OFFLINE
                live.status.equals("location_off", true) -> MemberStatus.LOCATION_OFF
                live.status.equals("paused", true) -> MemberStatus.PAUSED
                ageMs > TimeUnit.MINUTES.toMillis(30) -> MemberStatus.OFFLINE
                ageMs > TimeUnit.MINUTES.toMillis(3) -> MemberStatus.STALE
                else -> MemberStatus.LIVE
            }

            val updatedLabel = when {
                !row.sharing -> "Paused"
                live == null || recordedMs <= 0L -> "Waiting for GPS"
                ageMs < 30_000L -> "Just now"
                ageMs < 60_000L -> "${ageMs / 1000L}s ago"
                ageMs < 3_600_000L -> "${ageMs / 60_000L}m ago"
                else -> "${ageMs / 3_600_000L}h ago"
            }

            val placeText = when {
                !row.sharing -> "Location sharing paused"
                live == null || recordedMs <= 0L -> "Joined · Waiting for GPS fix"
                else -> placeNameResolver.getCachedPlaceName(live.lat, live.lng)
                    ?: "%.4f° N, %.4f° E".format(live.lat, live.lng)
            }

            FamilyMember(
                uid = row.userId,
                name = row.name.ifBlank { "Family Member" },
                initials = computeInitials(row.name),
                avatarColorHex = avatarPalette[abs(row.userId.hashCode()) % avatarPalette.size],
                role = if (row.role.equals("admin", true)) FamilyRole.ADMIN else FamilyRole.MEMBER,
                isChild = row.isChild,
                photoUrl = row.photoUrl,
                sharing = row.sharing,
                historyVisible = row.historyVisible,
                lat = live?.lat ?: 6.9147,
                lng = live?.lng ?: 79.8612,
                speedKmh = (live?.speed ?: 0.0).toFloat(),
                bearingDegrees = (live?.bearing ?: 0.0).toFloat(),
                batteryPercent = live?.battery ?: 100,
                isCharging = false,
                lastUpdatedEpochMs = recordedMs,
                lastUpdatedLabel = updatedLabel,
                placeLabel = placeText,
                status = status,
                isCurrentUser = row.userId == uid
            )
        }.sortedWith(compareByDescending<FamilyMember> { it.isCurrentUser }.thenBy { it.name })

        _members.value = mapped

        // Resolve uncached street names asynchronously so live map markers never wait on Geocoder
        repoScope.launch {
            var changed = false
            val updated = _members.value.map { member ->
                if (!member.sharing || member.lastUpdatedEpochMs <= 0L) return@map member
                if (placeNameResolver.getCachedPlaceName(member.lat, member.lng) != null) return@map member
                val resolved = placeNameResolver.resolvePlaceName(member.lat, member.lng)
                if (!resolved.isNullOrBlank() && resolved != member.placeLabel) {
                    changed = true
                    member.copy(placeLabel = resolved)
                } else {
                    member
                }
            }
            if (changed) _members.value = updated
        }
    }

    private suspend fun refreshLiveLocationsOnly(familyId: String) {
        val currentMembers = _members.value
        if (currentMembers.isEmpty()) {
            refreshFamilyRosterAndLocations(familyId)
            return
        }

        val liveRows = runCatching {
            supabase.postgrest.from("live_locations")
                .select {
                    filter { eq("family_id", familyId) }
                }
                .decodeList<LiveLocationRowDto>()
        }.getOrElse { return }

        val liveByUid = liveRows.associateBy { it.userId }
        val now = System.currentTimeMillis()

        val updated = currentMembers.map { member ->
            val live = liveByUid[member.uid] ?: return@map member
            val recordedMs = live.recordedAt?.let {
                runCatching { Instant.parse(it).toEpochMilli() }.getOrDefault(0L)
            } ?: 0L
            val ageMs = if (recordedMs > 0L) (now - recordedMs).coerceAtLeast(0L) else Long.MAX_VALUE

            val status = when {
                !member.sharing -> MemberStatus.PAUSED
                recordedMs <= 0L -> MemberStatus.OFFLINE
                live.status.equals("location_off", true) -> MemberStatus.LOCATION_OFF
                live.status.equals("paused", true) -> MemberStatus.PAUSED
                ageMs > TimeUnit.MINUTES.toMillis(30) -> MemberStatus.OFFLINE
                ageMs > TimeUnit.MINUTES.toMillis(3) -> MemberStatus.STALE
                else -> MemberStatus.LIVE
            }

            val updatedLabel = when {
                !member.sharing -> "Paused"
                recordedMs <= 0L -> "Waiting for GPS"
                ageMs < 30_000L -> "Just now"
                ageMs < 60_000L -> "${ageMs / 1000L}s ago"
                ageMs < 3_600_000L -> "${ageMs / 60_000L}m ago"
                else -> "${ageMs / 3_600_000L}h ago"
            }

            val cachedPlace = placeNameResolver.getCachedPlaceName(live.lat, live.lng)
            val placeText = when {
                !member.sharing -> "Location sharing paused"
                recordedMs <= 0L -> "Joined · Waiting for GPS fix"
                cachedPlace != null -> cachedPlace
                else -> member.placeLabel.ifBlank { "%.4f° N, %.4f° E".format(live.lat, live.lng) }
            }

            member.copy(
                lat = live.lat,
                lng = live.lng,
                speedKmh = live.speed.toFloat(),
                bearingDegrees = live.bearing.toFloat(),
                batteryPercent = live.battery,
                lastUpdatedEpochMs = recordedMs,
                lastUpdatedLabel = updatedLabel,
                placeLabel = placeText,
                status = status
            )
        }

        _members.value = updated

        // Background geocode if moved to a new ~110m grid cell
        repoScope.launch {
            var changed = false
            val geocoded = _members.value.map { member ->
                if (!member.sharing || member.lastUpdatedEpochMs <= 0L) return@map member
                if (placeNameResolver.getCachedPlaceName(member.lat, member.lng) != null) return@map member
                val resolved = placeNameResolver.resolvePlaceName(member.lat, member.lng)
                if (!resolved.isNullOrBlank() && resolved != member.placeLabel) {
                    changed = true
                    member.copy(placeLabel = resolved)
                } else {
                    member
                }
            }
            if (changed) _members.value = geocoded
        }
    }

    private fun attachRealtime(familyId: String) {
        if (activeFamilyObserved == familyId) return
        detachRealtime()
        activeFamilyObserved = familyId

        realtimeJob = repoScope.launch {
            // Lightweight fallback poller so live vehicle movement & GPS recovery never stall on cellular handoffs
            launch {
                while (true) {
                    delay(10_000L)
                    if (connectivityMonitor.isOnlineNow()) {
                        refreshLiveLocationsOnly(familyId)
                    }
                }
            }

            runCatching {
                val channel = supabase.realtime.channel("famshare-$familyId")
                activeChannel = channel

                val memberChanges = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "family_members"
                }
                val liveChanges = channel.postgresChangeFlow<PostgresAction>(schema = "public") {
                    table = "live_locations"
                }

                channel.subscribe()

                launch {
                    memberChanges.collect {
                        refreshFamilyRosterAndLocations(familyId)
                    }
                }
                launch {
                    liveChanges.collect {
                        refreshLiveLocationsOnly(familyId)
                    }
                }
            }
        }
    }

    private fun detachRealtime() {
        realtimeJob?.cancel()
        realtimeJob = null
        val ch = activeChannel
        activeChannel = null
        activeFamilyObserved = null
        if (ch != null) {
            repoScope.launch {
                runCatching { ch.unsubscribe() }
            }
        }
    }

    override suspend fun completeOnboarding() {
        _sessionState.update { it.copy(hasCompletedOnboarding = true) }
        context.supabasePrefsStore.edit { it[Keys.ONBOARDING_DONE] = true }
    }

    override suspend fun signInWithGoogle(
        idToken: String?,
        rawNonce: String?,
        displayName: String?,
        photoUrl: String?
    ): Result<Unit> {
        if (idToken.isNullOrBlank()) {
            return Result.failure(IllegalArgumentException("Missing Google ID token."))
        }
        return runCatching {
            supabase.auth.signInWith(IDToken) {
                this.idToken = idToken
                provider = Google
                if (!rawNonce.isNullOrBlank()) {
                    this.nonce = rawNonce
                }
            }
            val cleanedName = displayName?.trim()?.takeIf { it.isNotBlank() } ?: "Family Member"
            cachedDisplayName = cleanedName
            cachedPhotoUrl = photoUrl
            cachedIsChild = false
            context.supabasePrefsStore.edit {
                it[Keys.DISPLAY_NAME] = cleanedName
                if (photoUrl != null) it[Keys.PHOTO_URL] = photoUrl
                it[Keys.IS_CHILD] = false
            }
            val uid = supabase.auth.currentUserOrNull()?.id ?: error("Supabase user missing after sign-in.")
            hydrateAuthenticatedUser(uid)
        }
    }

    override suspend fun signInAsAdultAnonymous(adultName: String): Result<Unit> {
        val cleaned = adultName.trim().ifEmpty { "Parent" }
        return runCatching {
            supabase.auth.signInAnonymously()
            cachedDisplayName = cleaned
            cachedIsChild = false
            context.supabasePrefsStore.edit {
                it[Keys.DISPLAY_NAME] = cleaned
                it[Keys.IS_CHILD] = false
            }
            val uid = supabase.auth.currentUserOrNull()?.id ?: error("Anonymous sign-in returned no user.")
            hydrateAuthenticatedUser(uid)
        }
    }

    override suspend fun signInAsChild(childName: String): Result<Unit> {
        val cleaned = childName.trim().ifEmpty { "Child" }
        return runCatching {
            supabase.auth.signInAnonymously()
            cachedDisplayName = cleaned
            cachedIsChild = true
            context.supabasePrefsStore.edit {
                it[Keys.DISPLAY_NAME] = cleaned
                it[Keys.IS_CHILD] = true
            }
            val uid = supabase.auth.currentUserOrNull()?.id ?: error("Anonymous sign-in returned no user.")
            hydrateAuthenticatedUser(uid)
        }
    }

    override suspend fun createFamily(familyName: String): Result<Unit> {
        val cleaned = familyName.trim().ifEmpty { "My Family" }
        return runCatching {
            val response = supabase.postgrest.rpc(
                function = "create_family_group",
                parameters = buildJsonObject {
                    put("p_family_name", cleaned)
                    put("p_admin_name", cachedDisplayName)
                    if (cachedPhotoUrl != null) put("p_photo_url", cachedPhotoUrl)
                }
            ).decodeAs<CreateFamilyRpcResponse>()

            val remSec = ((response.expiresAtMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
            _activeInvite.value = InviteCode(
                code = InviteQrParser.formatDisplayCode(response.inviteCode),
                familyId = response.familyId,
                familyName = response.familyName,
                expiresAtEpochMs = response.expiresAtMs,
                remainingSeconds = remSec
            )

            _sessionState.update {
                it.copy(
                    hasJoinedFamily = true,
                    familyId = response.familyId,
                    familyName = response.familyName,
                    currentUserRole = FamilyRole.ADMIN,
                    isChildSession = false
                )
            }
            persistSessionSnapshot(
                signedIn = true,
                joinedFamily = true,
                familyId = response.familyId,
                familyName = response.familyName,
                role = FamilyRole.ADMIN,
                uid = supabase.auth.currentUserOrNull()?.id.orEmpty(),
                isChild = false
            )

            refreshFamilyRosterAndLocations(response.familyId)
            attachRealtime(response.familyId)
        }
    }

    override suspend fun joinFamilyWithCode(inviteCode: String, memberName: String?): Result<Unit> {
        val codeKey = InviteQrParser.extractCodeKey(inviteCode)
            ?: return Result.failure(IllegalArgumentException("Invalid QR or invite code format."))

        val effectiveName = memberName?.trim()?.takeIf { it.isNotBlank() } ?: cachedDisplayName
        val isChild = _sessionState.value.isChildSession || cachedIsChild

        return runCatching {
            val response = supabase.postgrest.rpc(
                function = "join_family_with_invite",
                parameters = buildJsonObject {
                    put("p_code", codeKey)
                    put("p_member_name", effectiveName)
                    if (cachedPhotoUrl != null) put("p_photo_url", cachedPhotoUrl)
                    put("p_is_child", isChild)
                }
            ).decodeAs<JoinFamilyRpcResponse>()

            _sessionState.update {
                it.copy(
                    hasJoinedFamily = true,
                    familyId = response.familyId,
                    familyName = response.familyName,
                    currentUserRole = FamilyRole.MEMBER,
                    isChildSession = isChild
                )
            }
            persistSessionSnapshot(
                signedIn = true,
                joinedFamily = true,
                familyId = response.familyId,
                familyName = response.familyName,
                role = FamilyRole.MEMBER,
                uid = supabase.auth.currentUserOrNull()?.id.orEmpty(),
                isChild = isChild
            )

            refreshFamilyRosterAndLocations(response.familyId)
            attachRealtime(response.familyId)
        }
    }

    override suspend fun grantPermission(stepId: PermissionStepId) {
        _permissionSteps.value = deviceStatusMonitor.buildRealPermissionSteps()
    }

    override suspend fun completePermissionsSetup() {
        _sessionState.update { it.copy(hasCompletedPermissions = true) }
        context.supabasePrefsStore.edit { it[Keys.PERMISSIONS_DONE] = true }
    }

    override suspend fun setSharingPaused(paused: Boolean) {
        if (_sessionState.value.isChildSession) return
        val uid = supabase.auth.currentUserOrNull()?.id ?: return
        val famId = _sessionState.value.familyId.takeIf { it.isNotBlank() } ?: return
        _sessionState.update { it.copy(isSharingPaused = paused) }
        runCatching {
            supabase.postgrest.from("family_members").update(
                buildJsonObject { put("sharing", !paused) }
            ) {
                filter {
                    eq("family_id", famId)
                    eq("user_id", uid)
                }
            }
            refreshFamilyRosterAndLocations(famId)
        }
    }

    override suspend fun setHistoryVisible(visible: Boolean) {
        if (_sessionState.value.isChildSession) return
        val uid = supabase.auth.currentUserOrNull()?.id ?: return
        val famId = _sessionState.value.familyId.takeIf { it.isNotBlank() } ?: return
        _sessionState.update { it.copy(isHistoryVisible = visible) }
        runCatching {
            supabase.postgrest.from("family_members").update(
                buildJsonObject { put("history_visible", visible) }
            ) {
                filter {
                    eq("family_id", famId)
                    eq("user_id", uid)
                }
            }
            refreshFamilyRosterAndLocations(famId)
        }
    }

    override suspend fun updateProfilePhoto(photoDataUri: String): Result<Unit> {
        cachedPhotoUrl = photoDataUri
        context.supabasePrefsStore.edit { it[Keys.PHOTO_URL] = photoDataUri }
        _members.update { list ->
            list.map { if (it.isCurrentUser) it.copy(photoUrl = photoDataUri) else it }
        }
        val uid = supabase.auth.currentUserOrNull()?.id ?: return Result.success(Unit)
        val famId = _sessionState.value.familyId.takeIf { it.isNotBlank() } ?: return Result.success(Unit)
        return runCatching {
            supabase.postgrest.from("family_members").update(
                buildJsonObject { put("photo_url", photoDataUri) }
            ) {
                filter {
                    eq("family_id", famId)
                    eq("user_id", uid)
                }
            }
            refreshFamilyRosterAndLocations(famId)
        }
    }

    override suspend fun setHomeLocation(lat: Double, lng: Double, label: String?) {
        val cleanLabel = label?.trim()?.takeIf { it.isNotBlank() }
            ?: placeNameResolver.resolvePlaceName(lat, lng)
            ?: "%.4f° N, %.4f° E".format(lat, lng)
        _sessionState.update {
            it.copy(homeLat = lat, homeLng = lng, homeLabel = cleanLabel)
        }
        context.supabasePrefsStore.edit {
            it[Keys.HOME_LAT] = lat
            it[Keys.HOME_LNG] = lng
            it[Keys.HOME_LABEL] = cleanLabel
        }
    }

    override suspend fun clearHomeLocation() {
        _sessionState.update {
            it.copy(homeLat = null, homeLng = null, homeLabel = null)
        }
        context.supabasePrefsStore.edit {
            it.remove(Keys.HOME_LAT)
            it.remove(Keys.HOME_LNG)
            it.remove(Keys.HOME_LABEL)
        }
    }

    override suspend fun clearMyRouteHistory(): Result<Unit> {
        val uid = supabase.auth.currentUserOrNull()?.id ?: _sessionState.value.currentUserUid
        if (uid.isBlank()) return Result.failure(IllegalStateException("Not signed in."))
        return runCatching {
            if (connectivityMonitor.isOnlineNow()) {
                supabase.postgrest.from("location_history").delete {
                    filter { eq("user_id", uid) }
                }
            }
            locationDao.deleteCachedHistoryForUser(uid)
        }
    }

    override suspend fun setThemeMode(mode: AppThemeMode) {
        _sessionState.update { it.copy(themeMode = mode) }
        context.supabasePrefsStore.edit { it[Keys.THEME_MODE] = mode.name }
    }

    override suspend fun setMapStyleMode(mode: MapStyleMode) {
        _sessionState.update { it.copy(mapStyleMode = mode) }
        context.supabasePrefsStore.edit { it[Keys.MAP_STYLE_MODE] = mode.name }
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
        val famId = _sessionState.value.familyId.takeIf { it.isNotBlank() } ?: return
        if (_sessionState.value.currentUserRole != FamilyRole.ADMIN) return
        runCatching {
            val res = supabase.postgrest.rpc(
                function = "regenerate_invite_code",
                parameters = buildJsonObject { put("p_family_id", famId) }
            ).decodeAs<RegenerateInviteRpcResponse>()

            val remSec = ((res.expiresAtMs - System.currentTimeMillis()) / 1000L).toInt().coerceAtLeast(0)
            _activeInvite.value = InviteCode(
                code = InviteQrParser.formatDisplayCode(res.code),
                familyId = res.familyId,
                familyName = res.familyName,
                expiresAtEpochMs = res.expiresAtMs,
                remainingSeconds = remSec
            )
        }
    }

    override suspend fun removeMember(uid: String) {
        val famId = _sessionState.value.familyId.takeIf { it.isNotBlank() } ?: return
        if (_sessionState.value.currentUserRole != FamilyRole.ADMIN) return
        if (uid == supabase.auth.currentUserOrNull()?.id) return

        runCatching {
            supabase.postgrest.from("family_members").delete {
                filter {
                    eq("family_id", famId)
                    eq("user_id", uid)
                }
            }
            refreshFamilyRosterAndLocations(famId)
        }
    }

    override suspend fun restoreDefaultMembers() = Unit

    override suspend fun setPreviewState(state: ScreenPreviewState) {
        _sessionState.update { it.copy(previewState = state) }
    }

    override suspend fun setShowFloatingStatePill(visible: Boolean) {
        _sessionState.update { it.copy(showFloatingStatePill = visible) }
        context.supabasePrefsStore.edit { it[Keys.SHOW_STATE_PILL] = visible }
    }

    override suspend fun setCurrentUserRoleForDemo(role: FamilyRole, isChild: Boolean) = Unit

    override suspend fun signOut() {
        detachRealtime()
        runCatching { supabase.auth.signOut() }
        com.example.familytracker.data.auth.GoogleSignInHelper.clearCredentialState(context)
        clearPersistedAuthAndFamily()
        _members.value = emptyList()
        _sessionState.update {
            it.copy(
                isSignedIn = false,
                hasJoinedFamily = false,
                familyId = "",
                familyName = "",
                isChildSession = false,
                previewState = ScreenPreviewState.LIVE
            )
        }
    }

    override suspend fun leaveFamily() {
        val uid = supabase.auth.currentUserOrNull()?.id
        val famId = _sessionState.value.familyId
        detachRealtime()
        if (uid != null && famId.isNotBlank()) {
            runCatching {
                supabase.postgrest.from("live_locations").delete {
                    filter {
                        eq("family_id", famId)
                        eq("user_id", uid)
                    }
                }
                supabase.postgrest.from("family_members").delete {
                    filter {
                        eq("family_id", famId)
                        eq("user_id", uid)
                    }
                }
            }
        }
        context.supabasePrefsStore.edit {
            it[Keys.HAS_JOINED_FAMILY] = false
            it[Keys.FAMILY_ID] = ""
            it[Keys.FAMILY_NAME] = ""
        }
        _members.value = emptyList()
        _sessionState.update {
            it.copy(
                hasJoinedFamily = false,
                familyId = "",
                familyName = "",
                previewState = ScreenPreviewState.LIVE
            )
        }
    }

    override suspend fun deleteFamily(): Result<Unit> {
        val famId = _sessionState.value.familyId.takeIf { it.isNotBlank() }
            ?: return Result.failure(IllegalStateException("No active family group to delete."))
        if (_sessionState.value.currentUserRole != FamilyRole.ADMIN) {
            return Result.failure(IllegalStateException("Only the family Admin can delete the family group."))
        }

        return runCatching {
            val rpcResult = runCatching {
                supabase.postgrest.rpc(
                    function = "delete_family_group",
                    parameters = buildJsonObject { put("p_family_id", famId) }
                )
            }
            if (rpcResult.isFailure) {
                supabase.postgrest.from("families").delete {
                    filter { eq("id", famId) }
                }
            }

            detachRealtime()
            context.supabasePrefsStore.edit {
                it[Keys.HAS_JOINED_FAMILY] = false
                it[Keys.FAMILY_ID] = ""
                it[Keys.FAMILY_NAME] = ""
            }
            _members.value = emptyList()
            _sessionState.update {
                it.copy(
                    hasJoinedFamily = false,
                    familyId = "",
                    familyName = "",
                    previewState = ScreenPreviewState.LIVE
                )
            }
        }
    }

    override suspend fun resetToOnboarding() {
        signOut()
        _sessionState.update {
            it.copy(hasCompletedOnboarding = false, hasCompletedPermissions = false)
        }
        context.supabasePrefsStore.edit {
            it[Keys.ONBOARDING_DONE] = false
            it[Keys.PERMISSIONS_DONE] = false
        }
    }

    override fun getDateStrip(memberUid: String): List<DateStripDay> {
        val today = LocalDate.now()
        return (29 downTo 0).map { daysAgo ->
            val date = today.minusDays(daysAgo.toLong())
            DateStripDay(
                isoDate = date.toString(),
                weekdayShort = date.dayOfWeek.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                dayNumber = date.dayOfMonth.toString(),
                monthShort = date.month.getDisplayName(TextStyle.SHORT, Locale.getDefault()),
                hasRecordedRoute = false,
                totalDistanceKm = 0f
            )
        }
    }

    override fun getRouteHistory(memberUid: String, isoDate: String): Flow<DayRouteHistory?> {
        val member = _members.value.find { it.uid == memberUid }
        if (member != null && !member.historyVisible && !member.isCurrentUser) {
            return flowOf(null)
        }
        val familyId = _sessionState.value.familyId.takeIf { it.isNotBlank() } ?: return flowOf(null)
        val timeFmt = DateTimeFormatter.ofPattern("hh:mm a", Locale.getDefault())
            .withZone(ZoneId.systemDefault())

        // Trigger background Supabase fetch into Room cache when online (always refresh Today, or cache-miss past days)
        repoScope.launch {
            if (!connectivityMonitor.isOnlineNow()) return@launch
            val isToday = isoDate == LocalDate.now().toString()
            val cached = locationDao.observeCachedHistoryForDay(familyId, memberUid, isoDate).first()
            if (isToday || cached.isEmpty()) {
                runCatching {
                    val rows = supabase.postgrest.from("location_history")
                        .select {
                            filter {
                                eq("family_id", familyId)
                                eq("user_id", memberUid)
                                eq("date_iso", isoDate)
                            }
                        }
                        .decodeList<LocationHistoryRowDto>()

                    if (rows.isNotEmpty()) {
                        val entities = rows.map { r ->
                            val epochMs = runCatching { Instant.parse(r.recordedAt).toEpochMilli() }
                                .getOrDefault(System.currentTimeMillis())
                            CachedHistoryPointEntity(
                                id = r.id.ifBlank { "${r.userId}_${epochMs}" },
                                familyId = familyId,
                                uid = memberUid,
                                dateIso = isoDate,
                                lat = r.lat,
                                lng = r.lng,
                                speedKmh = r.speed.toFloat(),
                                bearingDegrees = r.bearing.toFloat(),
                                batteryPercent = r.battery,
                                timestampEpochMs = epochMs
                            )
                        }
                        locationDao.upsertCachedHistory(entities)
                    }
                }
            }
        }

        return locationDao.observeCachedHistoryForDay(familyId, memberUid, isoDate).map { cachedRows ->
            val routePoints = cachedRows.map { entity ->
                RoutePoint(
                    id = entity.id,
                    lat = entity.lat,
                    lng = entity.lng,
                    speedKmh = entity.speedKmh,
                    bearingDegrees = entity.bearingDegrees,
                    batteryPercent = entity.batteryPercent,
                    timestampEpochMs = entity.timestampEpochMs,
                    timeLabel = timeFmt.format(Instant.ofEpochMilli(entity.timestampEpochMs))
                )
            }
            val sess = _sessionState.value
            val isMyHistory = memberUid == sess.currentUserUid
            RouteTimelineBuilder.build(
                memberUid = memberUid,
                isoDate = isoDate,
                rawPoints = routePoints,
                homeLat = if (isMyHistory) sess.homeLat else null,
                homeLng = if (isMyHistory) sess.homeLng else null
            )
        }
    }

    private fun computeInitials(name: String): String {
        val parts = name.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.size >= 2 -> "${parts[0].first()}${parts[1].first()}".uppercase()
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "FM"
        }
    }
}
