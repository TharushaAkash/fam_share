package com.example.familytracker.domain.model

import androidx.compose.runtime.Immutable

enum class FamilyRole(val label: String) {
    ADMIN("Admin"),
    MEMBER("Member")
}

enum class MemberStatus(
    val shortLabel: String,
    val detailLabel: String
) {
    LIVE("Live", "Sharing live location"),
    STALE("Delayed", "Signal delayed"),
    PAUSED("Paused", "Location sharing paused"),
    LOCATION_OFF("GPS off", "Location services turned off"),
    OFFLINE("Offline", "Device offline")
}

enum class AppThemeMode(val label: String) {
    SYSTEM("System default"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class MapStyleMode(val label: String) {
    AUTO("Auto"),
    LIBERTY("Streets"),
    POSITRON("Minimal"),
    DARK("Dark")
}

/**
 * Allows inspecting every required quality-bar state across all screens during Phase 1 testing.
 */
enum class ScreenPreviewState(val label: String) {
    LIVE("Live"),
    LOADING("Loading"),
    EMPTY("Empty"),
    ERROR("Error"),
    OFFLINE("Offline")
}

@Immutable
data class FamilyMember(
    val uid: String,
    val name: String,
    val initials: String,
    val avatarColorHex: Long,
    val role: FamilyRole,
    val isChild: Boolean = false,
    val photoUrl: String? = null,
    val sharing: Boolean = true,
    val historyVisible: Boolean = true,
    val lat: Double,
    val lng: Double,
    val speedKmh: Float,
    val bearingDegrees: Float,
    val batteryPercent: Int,
    val isCharging: Boolean = false,
    val lastUpdatedEpochMs: Long,
    val lastUpdatedLabel: String,
    val placeLabel: String,
    val status: MemberStatus,
    val isCurrentUser: Boolean = false
) {
    val isMoving: Boolean
        get() = status == MemberStatus.LIVE && speedKmh >= 3f
}

@Immutable
data class InviteCode(
    val code: String,
    val familyId: String,
    val familyName: String,
    val expiresAtEpochMs: Long,
    val remainingSeconds: Int
) {
    val qrPayload: String
        get() = "famshare://join?family=$familyId&code=$code"

    val formattedCountdown: String
        get() {
            val mins = (remainingSeconds.coerceAtLeast(0)) / 60
            val secs = (remainingSeconds.coerceAtLeast(0)) % 60
            return "%02d:%02d".format(mins, secs)
        }
}

enum class PermissionStepId {
    FINE_LOCATION,
    BACKGROUND_LOCATION,
    NOTIFICATIONS,
    BATTERY_OPTIMIZATION
}

enum class PermissionGrantStatus(val label: String) {
    GRANTED("Granted"),
    NEEDED("Action needed"),
    LOCATION_DISABLED("System GPS off")
}

@Immutable
data class PermissionStepItem(
    val id: PermissionStepId,
    val stepNumber: Int,
    val title: String,
    val explanation: String,
    val privacyNote: String,
    val actionLabel: String,
    val status: PermissionGrantStatus
)

@Immutable
data class RoutePoint(
    val id: String,
    val lat: Double,
    val lng: Double,
    val speedKmh: Float,
    val bearingDegrees: Float,
    val batteryPercent: Int,
    val timestampEpochMs: Long,
    val timeLabel: String
)

enum class TimelineSegmentType {
    STOP,
    TRIP
}

@Immutable
data class TimelineSegment(
    val id: String,
    val type: TimelineSegmentType,
    val title: String,
    val timeRangeLabel: String,
    val subtitle: String,
    val distanceKm: Float? = null,
    val maxSpeedKmh: Int? = null,
    val durationLabel: String,
    val startPointIndex: Int,
    val endPointIndex: Int
)

@Immutable
data class DateStripDay(
    val isoDate: String,
    val weekdayShort: String,
    val dayNumber: String,
    val monthShort: String,
    val hasRecordedRoute: Boolean,
    val totalDistanceKm: Float
)

@Immutable
data class DayRouteHistory(
    val memberUid: String,
    val isoDate: String,
    val points: List<RoutePoint>,
    val segments: List<TimelineSegment>,
    val totalDistanceKm: Float,
    val movingDurationLabel: String,
    val maxSpeedKmh: Int,
    val stopsCount: Int
)

@Immutable
data class UserSessionState(
    val hasCompletedOnboarding: Boolean = false,
    val isSignedIn: Boolean = false,
    val isChildSession: Boolean = false,
    val hasJoinedFamily: Boolean = false,
    val hasCompletedPermissions: Boolean = false,
    val currentUserUid: String = "uid_nadia",
    val currentUserRole: FamilyRole = FamilyRole.ADMIN,
    val familyId: String = "fam_silva_01",
    val familyName: String = "Silva Family",
    val isSharingPaused: Boolean = false,
    val isHistoryVisible: Boolean = true,
    val themeMode: AppThemeMode = AppThemeMode.SYSTEM,
    val mapStyleMode: MapStyleMode = MapStyleMode.AUTO,
    val previewState: ScreenPreviewState = ScreenPreviewState.LIVE,
    val showFloatingStatePill: Boolean = true,
    val queuedOfflinePoints: Int = 14,
    val homeLat: Double? = null,
    val homeLng: Double? = null,
    val homeLabel: String? = null
)
