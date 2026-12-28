package com.example.familytracker.ui.navigation

import kotlinx.serialization.Serializable

@Serializable
data object OnboardingDest

@Serializable
data object SignInDest

@Serializable
data object FamilySetupDest

@Serializable
data object PermissionsDest

@Serializable
data object HomeDest

@Serializable
data class MemberDetailDest(val memberUid: String)

@Serializable
data class HistoryDest(val memberUid: String)

@Serializable
data object FamilyDest

@Serializable
data object SettingsDest
