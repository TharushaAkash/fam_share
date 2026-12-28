package com.example.familytracker.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.Place
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.RoutePoint
import com.example.familytracker.ui.theme.DarkExtendedColors
import com.example.familytracker.ui.theme.FamMotion
import com.example.familytracker.ui.theme.LightExtendedColors
import com.example.familytracker.ui.theme.PlusJakartaSans
import com.example.familytracker.ui.theme.rememberReducedMotion
import com.example.familytracker.ui.theme.tabular
import kotlin.math.roundToInt

/**
 * Interactive vector-styled map canvas for Phase 1 fake data (before MapLibre connects in Phase 5).
 * Supports light (Positron) & dark (Dark Matter) cartography, pan/zoom gestures, animated camera focus,
 * smoothly gliding member avatar markers with status rings & direction arrows, and speed-colored route history.
 */
@Composable
fun SimulatedMapCanvas(
    members: List<FamilyMember>,
    modifier: Modifier = Modifier,
    isDarkMap: Boolean = false,
    centerLat: Double = 6.9147,
    centerLng: Double = 79.8612,
    zoomLevel: Float = 1.0f,
    cameraResetToken: Int = 0,
    selectedMemberUid: String? = null,
    onMemberClick: ((FamilyMember) -> Unit)? = null,
    routePoints: List<RoutePoint> = emptyList(),
    highlightedRouteRange: IntRange? = null,
    replayPoint: RoutePoint? = null,
    replayMember: FamilyMember? = null
) {
    val reduceMotion = rememberReducedMotion()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()

    val palette = if (isDarkMap) DarkExtendedColors else LightExtendedColors

    var panOffsetX by remember { mutableFloatStateOf(0f) }
    var panOffsetY by remember { mutableFloatStateOf(0f) }
    var userZoom by remember { mutableFloatStateOf(1f) }

    LaunchedEffect(centerLat, centerLng, zoomLevel, cameraResetToken) {
        panOffsetX = 0f
        panOffsetY = 0f
        userZoom = 1f
    }

    val animatedCenterLat by animateFloatAsState(
        targetValue = centerLat.toFloat(),
        animationSpec = FamMotion.glideSpec(reduceMotion, FamMotion.EmphasizedMs),
        label = "cameraLat"
    )
    val animatedCenterLng by animateFloatAsState(
        targetValue = centerLng.toFloat(),
        animationSpec = FamMotion.glideSpec(reduceMotion, FamMotion.EmphasizedMs),
        label = "cameraLng"
    )
    val animatedZoom by animateFloatAsState(
        targetValue = (zoomLevel * userZoom).coerceIn(0.6f, 2.8f),
        animationSpec = FamMotion.glideSpec(reduceMotion, FamMotion.StandardMs),
        label = "cameraZoom"
    )

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .background(palette.mapLand)
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    panOffsetX = (panOffsetX + pan.x).coerceIn(-900f, 900f)
                    panOffsetY = (panOffsetY + pan.y).coerceIn(-900f, 900f)
                    userZoom = (userZoom * zoom).coerceIn(0.65f, 2.4f)
                }
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        // Base scale: ~0.045 degrees spans screen width at zoom 1.0
        val pxPerDegree = (minOf(widthPx, heightPx) / 0.042f) * animatedZoom

        fun project(lat: Double, lng: Double): Offset {
            val dx = ((lng.toFloat() - animatedCenterLng) * pxPerDegree) + panOffsetX
            val dy = ((animatedCenterLat - lat.toFloat()) * pxPerDegree) + panOffsetY
            return Offset(widthPx / 2f + dx, heightPx / 2f + dy)
        }

        Canvas(modifier = Modifier.fillMaxSize()) {
            // 1. Coastal ocean / river basin along west edge (Colombo coastline aesthetic)
            val coastTop = project(6.955, 79.840)
            val coastBottom = project(6.875, 79.848)
            val waterPath = Path().apply {
                moveTo(0f, 0f)
                lineTo(coastTop.x, 0f)
                cubicTo(
                    coastTop.x + 18.dp.toPx(),
                    size.height * 0.35f,
                    coastBottom.x - 14.dp.toPx(),
                    size.height * 0.68f,
                    coastBottom.x,
                    size.height
                )
                lineTo(0f, size.height)
                close()
            }
            drawPath(path = waterPath, color = palette.mapWater)

            // 2. Inland lake & canal (Beira Lake inspired)
            val lakeCenter = project(6.9285, 79.8545)
            drawRoundRect(
                color = palette.mapWater,
                topLeft = Offset(lakeCenter.x - 62.dp.toPx() * animatedZoom, lakeCenter.y - 34.dp.toPx() * animatedZoom),
                size = Size(124.dp.toPx() * animatedZoom, 64.dp.toPx() * animatedZoom),
                cornerRadius = CornerRadius(28.dp.toPx(), 28.dp.toPx())
            )

            // 3. Urban green parks (Viharamahadevi Park & Independence Square gardens)
            val centralPark = project(6.9135, 79.8618)
            drawRoundRect(
                color = palette.mapPark,
                topLeft = Offset(centralPark.x - 75.dp.toPx() * animatedZoom, centralPark.y - 52.dp.toPx() * animatedZoom),
                size = Size(148.dp.toPx() * animatedZoom, 102.dp.toPx() * animatedZoom),
                cornerRadius = CornerRadius(26.dp.toPx(), 26.dp.toPx())
            )

            val southPark = project(6.9022, 79.8695)
            drawRoundRect(
                color = palette.mapPark,
                topLeft = Offset(southPark.x - 54.dp.toPx() * animatedZoom, southPark.y - 40.dp.toPx() * animatedZoom),
                size = Size(110.dp.toPx() * animatedZoom, 78.dp.toPx() * animatedZoom),
                cornerRadius = CornerRadius(20.dp.toPx(), 20.dp.toPx())
            )

            // 4. Neighborhood blocks grid
            val blockCoords = listOf(
                6.923 to 79.864, 6.921 to 79.873, 6.909 to 79.853,
                6.906 to 79.878, 6.917 to 79.881, 6.896 to 79.859
            )
            blockCoords.forEach { (bLat, bLng) ->
                val pt = project(bLat, bLng)
                drawRoundRect(
                    color = palette.mapBlock,
                    topLeft = Offset(pt.x - 44.dp.toPx() * animatedZoom, pt.y - 30.dp.toPx() * animatedZoom),
                    size = Size(88.dp.toPx() * animatedZoom, 60.dp.toPx() * animatedZoom),
                    cornerRadius = CornerRadius(12.dp.toPx(), 12.dp.toPx())
                )
            }

            // 5. Secondary street grid
            val minorLats = listOf(6.892, 6.899, 6.906, 6.914, 6.921, 6.929, 6.937)
            minorLats.forEach { lat ->
                val start = project(lat, 79.843)
                val end = project(lat, 79.895)
                drawLine(
                    color = palette.mapMinorRoad,
                    start = start,
                    end = end,
                    strokeWidth = (3.5f * animatedZoom).coerceIn(2f, 8f).dp.toPx()
                )
            }

            val minorLngs = listOf(79.851, 79.858, 79.865, 79.872, 79.879, 79.886)
            minorLngs.forEach { lng ->
                val start = project(6.944, lng)
                val end = project(6.885, lng)
                drawLine(
                    color = palette.mapMinorRoad,
                    start = start,
                    end = end,
                    strokeWidth = (3.5f * animatedZoom).coerceIn(2f, 8f).dp.toPx()
                )
            }

            // 6. Major avenues & arterial highway
            val galleRdPath = Path().apply {
                val p1 = project(6.938, 79.845)
                val p2 = project(6.915, 79.849)
                val p3 = project(6.888, 79.854)
                moveTo(p1.x, p1.y)
                quadraticTo(p2.x, p2.y, p3.x, p3.y)
            }
            drawPath(
                path = galleRdPath,
                color = palette.mapMajorRoad,
                style = Stroke(width = (7f * animatedZoom).coerceIn(4f, 14f).dp.toPx(), cap = StrokeCap.Round)
            )

            val baselinePath = Path().apply {
                val p1 = project(6.942, 79.877)
                val p2 = project(6.914, 79.878)
                val p3 = project(6.886, 79.876)
                moveTo(p1.x, p1.y)
                quadraticTo(p2.x, p2.y, p3.x, p3.y)
            }
            drawPath(
                path = baselinePath,
                color = palette.mapHighway,
                style = Stroke(width = (9f * animatedZoom).coerceIn(5f, 16f).dp.toPx(), cap = StrokeCap.Round)
            )

            val crossArterial = Path().apply {
                val p1 = project(6.915, 79.848)
                val p2 = project(6.913, 79.866)
                val p3 = project(6.910, 79.890)
                moveTo(p1.x, p1.y)
                quadraticTo(p2.x, p2.y, p3.x, p3.y)
            }
            drawPath(
                path = crossArterial,
                color = palette.mapMajorRoad,
                style = Stroke(width = (6.5f * animatedZoom).coerceIn(4f, 13f).dp.toPx(), cap = StrokeCap.Round)
            )

            // 7. Crisp vector map labels
            drawMapLabel(
                textMeasurer = textMeasurer,
                text = "CINNAMON GARDENS",
                position = project(6.9138, 79.8618),
                color = palette.mapLabel
            )
            drawMapLabel(
                textMeasurer = textMeasurer,
                text = "GALLE FACE",
                position = project(6.9255, 79.8468),
                color = palette.mapLabel
            )
            drawMapLabel(
                textMeasurer = textMeasurer,
                text = "BASELINE CORRIDOR",
                position = project(6.9225, 79.8775),
                color = palette.mapLabel
            )
            drawMapLabel(
                textMeasurer = textMeasurer,
                text = "HAVELOCK TOWN",
                position = project(6.8985, 79.8675),
                color = palette.mapLabel
            )

            // 8. Optional History Route Polyline colored segment-by-segment by speed
            if (routePoints.size >= 2) {
                for (i in 0 until routePoints.lastIndex) {
                    val a = routePoints[i]
                    val b = routePoints[i + 1]
                    val ptA = project(a.lat, a.lng)
                    val ptB = project(b.lat, b.lng)
                    val avgSpeed = (a.speedKmh + b.speedKmh) / 2f
                    val segColor = when {
                        avgSpeed < 5f -> palette.speedSlow
                        avgSpeed < 40f -> palette.speedCity
                        avgSpeed < 70f -> palette.speedArterial
                        else -> palette.speedHighway
                    }

                    val inHighlight = highlightedRouteRange == null ||
                        (i in highlightedRouteRange && (i + 1) in highlightedRouteRange)

                    // Outer casing for contrast over both light and dark maps
                    drawLine(
                        color = if (isDarkMap) Color(0xB80B0F19) else Color(0xD9FFFFFF),
                        start = ptA,
                        end = ptB,
                        strokeWidth = if (inHighlight) 9.dp.toPx() else 5.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                    drawLine(
                        color = if (inHighlight) segColor else segColor.copy(alpha = 0.28f),
                        start = ptA,
                        end = ptB,
                        strokeWidth = if (inHighlight) 5.5.dp.toPx() else 3.dp.toPx(),
                        cap = StrokeCap.Round
                    )
                }
            }
        }

        // Start & End pins for Route History
        if (routePoints.size >= 2) {
            val first = routePoints.first()
            val last = routePoints.last()
            RouteTerminalPin(
                offset = project(first.lat, first.lng),
                label = "Start · ${first.timeLabel}",
                isEnd = false
            )
            RouteTerminalPin(
                offset = project(last.lat, last.lng),
                label = "End · ${last.timeLabel}",
                isEnd = true
            )
        }

        // Replay scrubber live marker on History screen
        if (replayPoint != null && replayMember != null) {
            val pos = project(replayPoint.lat, replayPoint.lng)
            MapMemberMarker(
                member = replayMember.copy(
                    lat = replayPoint.lat,
                    lng = replayPoint.lng,
                    speedKmh = replayPoint.speedKmh,
                    bearingDegrees = replayPoint.bearingDegrees,
                    batteryPercent = replayPoint.batteryPercent,
                    status = MemberStatus.LIVE
                ),
                screenOffset = pos,
                isSelected = true,
                onClick = {}
            )
        }

        // Live gliding member markers
        members.forEach { member ->
            key(member.uid) {
                val animLat by animateFloatAsState(
                    targetValue = member.lat.toFloat(),
                    animationSpec = FamMotion.glideSpec(reduceMotion, durationMs = 350),
                    label = "markerLat_${member.uid}"
                )
                val animLng by animateFloatAsState(
                    targetValue = member.lng.toFloat(),
                    animationSpec = FamMotion.glideSpec(reduceMotion, durationMs = 350),
                    label = "markerLng_${member.uid}"
                )
                val pos = project(animLat.toDouble(), animLng.toDouble())
                MapMemberMarker(
                    member = member,
                    screenOffset = pos,
                    isSelected = member.uid == selectedMemberUid,
                    onClick = {
                        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        onMemberClick?.invoke(member)
                    }
                )
            }
        }

        // OpenFreeMap / OpenStreetMap attribution pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.glassSurface.copy(alpha = 0.85f))
                .border(1.dp, palette.glassBorder, RoundedCornerShape(16.dp))
                .padding(horizontal = 10.dp, vertical = 4.dp)
        ) {
            Text(
                text = "OpenFreeMap · © OpenStreetMap",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawMapLabel(
    textMeasurer: TextMeasurer,
    text: String,
    position: Offset,
    color: Color
) {
    if (position.x < -120f || position.x > size.width + 120f ||
        position.y < -60f || position.y > size.height + 60f
    ) return

    val measured = textMeasurer.measure(
        text = text,
        style = TextStyle(
            fontFamily = PlusJakartaSans,
            fontWeight = FontWeight.SemiBold,
            fontSize = 10.sp,
            letterSpacing = 1.1.sp,
            color = color.copy(alpha = 0.72f)
        )
    )
    drawText(
        textLayoutResult = measured,
        topLeft = Offset(
            position.x - measured.size.width / 2f,
            position.y - measured.size.height / 2f
        )
    )
}

@Composable
private fun MapMemberMarker(
    member: FamilyMember,
    screenOffset: Offset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val markerWidthPx = with(density) { 128.dp.toPx() }
    val markerHeightPx = with(density) { 86.dp.toPx() }

    Column(
        modifier = Modifier
            .offset {
                IntOffset(
                    x = (screenOffset.x - markerWidthPx / 2f).roundToInt(),
                    y = (screenOffset.y - markerHeightPx * 0.56f).roundToInt()
                )
            }
            .defaultMinSize(minWidth = 128.dp, minHeight = 76.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MemberAvatar(
            initials = member.initials,
            avatarColorHex = member.avatarColorHex,
            status = member.status,
            size = if (isSelected) 54.dp else 46.dp,
            isMoving = member.isMoving,
            bearingDegrees = member.bearingDegrees,
            enableLivePulse = member.status == MemberStatus.LIVE,
            contentDescriptionText = "${member.name} on map, ${member.status.shortLabel}"
        )

        Spacer(modifier = Modifier.height(3.dp))

        val pillShape = RoundedCornerShape(16.dp)
        Row(
            modifier = Modifier
                .shadow(4.dp, pillShape)
                .clip(pillShape)
                .background(
                    if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.surface
                )
                .border(
                    width = 1.dp,
                    color = if (isSelected) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.outlineVariant,
                    shape = pillShape
                )
                .padding(horizontal = 9.dp, vertical = 3.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = member.name.substringBefore(" "),
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) MaterialTheme.colorScheme.onPrimary
                else MaterialTheme.colorScheme.onSurface
            )
            if (member.isMoving) {
                Text(
                    text = "· ${member.speedKmh.roundToInt()} km/h",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    else MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun RouteTerminalPin(
    offset: Offset,
    label: String,
    isEnd: Boolean
) {
    val density = LocalDensity.current
    val wPx = with(density) { 120.dp.toPx() }
    val hPx = with(density) { 48.dp.toPx() }

    Column(
        modifier = Modifier.offset {
            IntOffset(
                x = (offset.x - wPx / 2f).roundToInt(),
                y = (offset.y - hPx).roundToInt()
            )
        },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .shadow(3.dp, RoundedCornerShape(16.dp))
                .clip(RoundedCornerShape(16.dp))
                .background(MaterialTheme.colorScheme.surface)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(16.dp))
                .padding(horizontal = 8.dp, vertical = 3.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall.tabular(),
                color = MaterialTheme.colorScheme.onSurface
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(
                    if (isEnd) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.secondary
                )
                .border(2.dp, Color.White, CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = if (isEnd) Icons.Rounded.Flag else Icons.Rounded.Place,
                contentDescription = label,
                tint = Color.White,
                modifier = Modifier.size(14.dp)
            )
        }
    }
}
