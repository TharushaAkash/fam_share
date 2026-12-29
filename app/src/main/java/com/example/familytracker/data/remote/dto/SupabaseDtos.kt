package com.example.familytracker.data.remote.dto

import kotlinx.serialization.EncodeDefault
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class FamilyRowDto(
    val id: String,
    val name: String
)

@Serializable
data class FamilyMemberRowDto(
    @SerialName("family_id") val familyId: String,
    @SerialName("user_id") val userId: String,
    val name: String,
    val role: String = "member",
    @SerialName("is_child") val isChild: Boolean = false,
    @SerialName("photo_url") val photoUrl: String? = null,
    val sharing: Boolean = true,
    @SerialName("history_visible") val historyVisible: Boolean = true
)

@OptIn(ExperimentalSerializationApi::class)
@Serializable
data class LiveLocationRowDto(
    @SerialName("family_id") val familyId: String,
    @SerialName("user_id") val userId: String,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val lat: Double = 0.0,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val lng: Double = 0.0,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val speed: Double = 0.0,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val bearing: Double = 0.0,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val battery: Int = 100,
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) @SerialName("recorded_at") val recordedAt: String = "",
    @EncodeDefault(EncodeDefault.Mode.ALWAYS) val status: String = "live"
)

@Serializable
data class LocationHistoryInsertDto(
    @SerialName("family_id") val familyId: String,
    @SerialName("user_id") val userId: String,
    @SerialName("date_iso") val dateIso: String,
    val lat: Double,
    val lng: Double,
    val speed: Double,
    val bearing: Double,
    val battery: Int,
    @SerialName("recorded_at") val recordedAt: String
)

@Serializable
data class LocationHistoryRowDto(
    val id: String = "",
    @SerialName("family_id") val familyId: String = "",
    @SerialName("user_id") val userId: String = "",
    @SerialName("date_iso") val dateIso: String = "",
    val lat: Double = 0.0,
    val lng: Double = 0.0,
    val speed: Double = 0.0,
    val bearing: Double = 0.0,
    val battery: Int = 100,
    @SerialName("recorded_at") val recordedAt: String = ""
)

@Serializable
data class CreateFamilyRpcResponse(
    @SerialName("family_id") val familyId: String,
    @SerialName("family_name") val familyName: String,
    @SerialName("invite_code") val inviteCode: String,
    @SerialName("expires_at_ms") val expiresAtMs: Long
)

@Serializable
data class RegenerateInviteRpcResponse(
    val code: String,
    @SerialName("family_id") val familyId: String,
    @SerialName("family_name") val familyName: String,
    @SerialName("expires_at_ms") val expiresAtMs: Long
)

@Serializable
data class JoinFamilyRpcResponse(
    @SerialName("family_id") val familyId: String,
    @SerialName("family_name") val familyName: String
)
