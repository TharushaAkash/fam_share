package com.example.familytracker.data.repository

import com.example.familytracker.domain.model.AppThemeMode
import com.example.familytracker.domain.model.DateStripDay
import com.example.familytracker.domain.model.DayRouteHistory
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.InviteCode
import com.example.familytracker.domain.model.MapStyleMode
import com.example.familytracker.domain.model.PermissionStepId
import com.example.familytracker.domain.model.PermissionStepItem
import com.example.familytracker.domain.model.ScreenPreviewState
import com.example.familytracker.domain.model.UserSessionState
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

interface FamilyRepository {
    val isLiveCloudBackend: Boolean
    val isSessionHydrated: StateFlow<Boolean>
    val sessionState: StateFlow<UserSessionState>
    val members: StateFlow<List<FamilyMember>>
    val permissionSteps: StateFlow<List<PermissionStepItem>>
    val activeInvite: StateFlow<InviteCode>

    suspend fun completeOnboarding()
    suspend fun signInWithGoogle(
        idToken: String? = null,
        rawNonce: String? = null,
        displayName: String? = null,
        photoUrl: String? = null
    ): Result<Unit>
    suspend fun signInAsAdultAnonymous(adultName: String): Result<Unit>
    suspend fun signInAsChild(childName: String = "Child"): Result<Unit>
    suspend fun createFamily(familyName: String): Result<Unit>
    suspend fun joinFamilyWithCode(inviteCode: String, memberName: String? = null): Result<Unit>
    suspend fun grantPermission(stepId: PermissionStepId)
    suspend fun completePermissionsSetup()

    suspend fun setSharingPaused(paused: Boolean)
    suspend fun setHistoryVisible(visible: Boolean)
    suspend fun setHomeLocation(lat: Double, lng: Double, label: String?)
    suspend fun clearHomeLocation()
    suspend fun clearMyRouteHistory(): Result<Unit>
    suspend fun updateProfilePhoto(photoDataUri: String): Result<Unit>
    suspend fun setThemeMode(mode: AppThemeMode)
    suspend fun setMapStyleMode(mode: MapStyleMode)
    suspend fun cycleMapStyle()

    suspend fun regenerateInviteCode()
    suspend fun removeMember(uid: String)
    suspend fun restoreDefaultMembers()

    suspend fun setPreviewState(state: ScreenPreviewState)
    suspend fun setShowFloatingStatePill(visible: Boolean)
    suspend fun setCurrentUserRoleForDemo(role: FamilyRole, isChild: Boolean)
    suspend fun signOut()
    suspend fun leaveFamily()
    suspend fun deleteFamily(): Result<Unit>
    suspend fun resetToOnboarding()

    fun getDateStrip(memberUid: String): List<DateStripDay>
    fun getRouteHistory(memberUid: String, isoDate: String): Flow<DayRouteHistory?>
}
