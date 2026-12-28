package com.example.familytracker.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LocationDisabled
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.Schedule
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.FamilyRole
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.ui.theme.FamTheme
import kotlin.math.roundToInt

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MemberCard(
    member: FamilyMember,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false
) {
    val haptics = LocalHapticFeedback.current
    val ext = FamTheme.colors
    val shape = RoundedCornerShape(20.dp)

    val borderColor = if (isSelected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.75f)
    }

    Surface(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 92.dp)
            .shadow(
                elevation = if (isSelected) 6.dp else 2.dp,
                shape = shape,
                ambientColor = ext.softShadow,
                spotColor = ext.softShadow
            )
            .clip(shape)
            .border(width = if (isSelected) 1.75.dp else 1.dp, color = borderColor, shape = shape)
            .clickable {
                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onClick()
            },
        color = ext.elevatedCard,
        shape = shape
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                MemberAvatar(
                    initials = member.initials,
                    avatarColorHex = member.avatarColorHex,
                    status = member.status,
                    photoUrl = member.photoUrl,
                    size = 52.dp,
                    isMoving = member.isMoving,
                    bearingDegrees = member.bearingDegrees,
                    enableLivePulse = member.status == MemberStatus.LIVE,
                    contentDescriptionText = "${member.name}, ${member.status.detailLabel}"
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
                    }

                    Text(
                        text = member.placeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                MemberStatusPill(status = member.status)
            }

            Spacer(modifier = Modifier.height(12.dp))

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val speedText = when {
                    member.status == MemberStatus.PAUSED -> "Paused"
                    member.status == MemberStatus.LOCATION_OFF -> "No GPS"
                    member.speedKmh < 2f -> "0 km/h · Still"
                    else -> "${member.speedKmh.roundToInt()} km/h"
                }
                StatChip(
                    value = speedText,
                    icon = Icons.Rounded.Speed
                )

                BatteryIndicator(
                    percent = member.batteryPercent,
                    isCharging = member.isCharging
                )

                StatChip(
                    value = member.lastUpdatedLabel,
                    icon = Icons.Rounded.Schedule
                )
            }
        }
    }
}

@Composable
fun YouBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.primaryContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    ) {
        Text(
            text = "You",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onPrimaryContainer,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun RoleBadge(
    role: FamilyRole,
    isChild: Boolean,
    modifier: Modifier = Modifier
) {
    val ext = FamTheme.colors
    val label = when {
        isChild -> "Child"
        role == FamilyRole.ADMIN -> "Admin"
        else -> "Member"
    }
    val bg = when {
        role == FamilyRole.ADMIN -> ext.accentContainer
        isChild -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.surfaceContainerHigh
    }
    val fg = when {
        role == FamilyRole.ADMIN -> ext.onAccentContainer
        isChild -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Box(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .padding(horizontal = 9.dp, vertical = 3.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}

@Composable
fun MemberStatusPill(
    status: MemberStatus,
    modifier: Modifier = Modifier
) {
    val ext = FamTheme.colors
    val (bg, fg, icon) = when (status) {
        MemberStatus.LIVE -> Triple(ext.liveContainer, ext.onLiveContainer, Icons.Rounded.MyLocation)
        MemberStatus.STALE -> Triple(ext.staleContainer, ext.onStaleContainer, Icons.Rounded.AccessTime)
        MemberStatus.PAUSED -> Triple(ext.offlineContainer, ext.onOfflineContainer, Icons.Rounded.Pause)
        MemberStatus.LOCATION_OFF -> Triple(
            MaterialTheme.colorScheme.errorContainer,
            MaterialTheme.colorScheme.onErrorContainer,
            Icons.Rounded.LocationDisabled
        )
        MemberStatus.OFFLINE -> Triple(ext.offlineContainer, ext.onOfflineContainer, Icons.Rounded.CloudOff)
    }

    Row(
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .background(bg)
            .border(1.dp, fg.copy(alpha = 0.18f), RoundedCornerShape(16.dp))
            .padding(horizontal = 9.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = fg,
            modifier = Modifier.size(13.dp)
        )
        Text(
            text = status.shortLabel,
            style = MaterialTheme.typography.labelSmall,
            color = fg,
            maxLines = 1,
            softWrap = false
        )
    }
}
