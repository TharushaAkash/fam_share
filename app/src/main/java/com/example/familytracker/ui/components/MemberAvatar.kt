package com.example.familytracker.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AccessTime
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.LocationDisabled
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.familytracker.data.device.ProfilePhotoProcessor
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.ui.theme.FamMotion
import com.example.familytracker.ui.theme.FamTheme
import com.example.familytracker.ui.theme.rememberReducedMotion

@Composable
fun MemberAvatar(
    initials: String,
    avatarColorHex: Long,
    status: MemberStatus,
    modifier: Modifier = Modifier,
    photoUrl: String? = null,
    size: Dp = 52.dp,
    isMoving: Boolean = false,
    bearingDegrees: Float = 0f,
    enableLivePulse: Boolean = false,
    contentDescriptionText: String? = null
) {
    val photoBitmap by produceState<ImageBitmap?>(initialValue = null, key1 = photoUrl) {
        value = ProfilePhotoProcessor.decodeToImageBitmap(photoUrl)
    }
    val reduceMotion = rememberReducedMotion()
    val ext = FamTheme.colors

    val ringColor = when (status) {
        MemberStatus.LIVE -> ext.live
        MemberStatus.STALE -> ext.stale
        MemberStatus.PAUSED -> ext.offline
        MemberStatus.LOCATION_OFF -> MaterialTheme.colorScheme.error
        MemberStatus.OFFLINE -> ext.offline
    }

    val statusIcon: ImageVector = when (status) {
        MemberStatus.LIVE -> Icons.Rounded.MyLocation
        MemberStatus.STALE -> Icons.Rounded.AccessTime
        MemberStatus.PAUSED -> Icons.Rounded.Pause
        MemberStatus.LOCATION_OFF -> Icons.Rounded.LocationDisabled
        MemberStatus.OFFLINE -> Icons.Rounded.CloudOff
    }

    val pulseProgress = if (enableLivePulse && status == MemberStatus.LIVE && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "avatarLivePulse")
        val anim by transition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 2200, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulseRadius"
        )
        anim
    } else {
        0f
    }

    // Unwrap bearing across 359° <-> 0° so the direction arrow takes the shortest smooth turn
    var continuousBearing by remember { mutableFloatStateOf(bearingDegrees) }
    LaunchedEffect(bearingDegrees) {
        val currentMod = ((continuousBearing % 360f) + 360f) % 360f
        var delta = bearingDegrees - currentMod
        if (delta > 180f) delta -= 360f
        if (delta < -180f) delta += 360f
        continuousBearing += delta
    }
    val animatedBearing by animateFloatAsState(
        targetValue = continuousBearing,
        animationSpec = FamMotion.glideSpec(reduceMotion, FamMotion.EmphasizedMs),
        label = "avatarBearing"
    )

    val badgeSize = (size * 0.36f).coerceIn(16.dp, 24.dp)
    val outerBoxSize = if (enableLivePulse) size + 12.dp else size + 4.dp
    val baseTint = Color(avatarColorHex)

    Box(
        modifier = modifier
            .size(outerBoxSize)
            .semantics {
                if (contentDescriptionText != null) {
                    contentDescription = contentDescriptionText
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val centerOffset = center
            val baseRadius = (size.toPx() / 2f)

            if (enableLivePulse && status == MemberStatus.LIVE && !reduceMotion) {
                val pulseRadius = baseRadius + (8.dp.toPx() * pulseProgress)
                drawCircle(
                    color = ringColor.copy(alpha = (1f - pulseProgress) * 0.32f),
                    radius = pulseRadius,
                    center = centerOffset
                )
            }

            val strokeWidth = 2.75.dp.toPx()
            val dashEffect = when (status) {
                MemberStatus.STALE, MemberStatus.OFFLINE -> PathEffect.dashPathEffect(
                    floatArrayOf(12f, 8f),
                    0f
                )
                else -> null
            }

            drawCircle(
                color = ringColor,
                radius = baseRadius - strokeWidth / 2f,
                center = centerOffset,
                style = Stroke(width = strokeWidth, pathEffect = dashEffect)
            )
        }

        // Inner circular portrait badge (real photo if set, otherwise bold initials)
        Box(
            modifier = Modifier
                .size(size - 9.dp)
                .clip(CircleShape)
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            baseTint,
                            baseTint.copy(
                                red = (baseTint.red * 0.78f).coerceIn(0f, 1f),
                                green = (baseTint.green * 0.78f).coerceIn(0f, 1f),
                                blue = (baseTint.blue * 0.78f).coerceIn(0f, 1f)
                            )
                        )
                    )
                ),
            contentAlignment = Alignment.Center
        ) {
            val bmp = photoBitmap
            if (bmp != null) {
                Image(
                    bitmap = bmp,
                    contentDescription = contentDescriptionText,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Text(
                    text = initials.take(2).uppercase(),
                    style = MaterialTheme.typography.titleMedium.copy(
                        fontWeight = FontWeight.Bold,
                        fontSize = (size.value * 0.30f).sp
                    ),
                    color = Color.White
                )
            }
        }

        // Direction arrow badge at top-right when moving
        if (isMoving && status == MemberStatus.LIVE) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .offset(x = 1.dp, y = (-1).dp)
                    .size(badgeSize)
                    .clip(CircleShape)
                    .background(FamTheme.colors.brandPrimary)
                    .border(1.5.dp, MaterialTheme.colorScheme.surface, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Rounded.Navigation,
                    contentDescription = "Moving heading ${bearingDegrees.toInt()} degrees",
                    tint = Color.White,
                    modifier = Modifier
                        .size(badgeSize * 0.62f)
                        .rotate(animatedBearing)
                )
            }
        }

        // Status icon badge at bottom-right (never rely on color alone)
        Box(
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .size(badgeSize)
                .clip(CircleShape)
                .background(ringColor)
                .border(1.75.dp, MaterialTheme.colorScheme.surface, CircleShape)
                .padding(2.dp),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = statusIcon,
                contentDescription = status.shortLabel,
                tint = if (status == MemberStatus.STALE) Color(0xFF1F1300) else Color.White,
                modifier = Modifier.fillMaxSize()
            )
        }
    }
}
