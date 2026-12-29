package com.example.familytracker.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.familytracker.domain.model.FamilyMember
import com.example.familytracker.domain.model.MapStyleMode
import com.example.familytracker.domain.model.MemberStatus
import com.example.familytracker.domain.model.RoutePoint
import com.example.familytracker.ui.theme.DarkExtendedColors
import com.example.familytracker.ui.theme.FamMotion
import com.example.familytracker.ui.theme.LightExtendedColors
import com.example.familytracker.ui.theme.rememberReducedMotion
import com.example.familytracker.ui.theme.tabular
import org.maplibre.android.MapLibre
import org.maplibre.android.camera.CameraPosition
import org.maplibre.android.camera.CameraUpdateFactory
import org.maplibre.android.geometry.LatLng
import org.maplibre.android.geometry.LatLngBounds
import org.maplibre.android.maps.MapLibreMap
import org.maplibre.android.maps.MapView
import org.maplibre.android.maps.Style
import kotlin.math.roundToInt

sealed interface MapCameraCommand {
    data class CenterOn(
        val lat: Double,
        val lng: Double,
        val zoom: Double = 15.0,
        val token: Int = 0
    ) : MapCameraCommand

    data class FitPoints(
        val points: List<Pair<Double, Double>>,
        val bottomPaddingDp: Int = 220,
        val token: Int = 0
    ) : MapCameraCommand
}

private const val OPENFREEMAP_LIBERTY_STYLE = "https://tiles.openfreemap.org/styles/liberty"
private const val OPENFREEMAP_POSITRON_STYLE = "https://tiles.openfreemap.org/styles/positron"
private const val OPENFREEMAP_DARK_STYLE = "https://tiles.openfreemap.org/styles/dark"

/**
 * Production MapLibre Native Android map backed by free OpenFreeMap vector tiles:
 * - Liberty (rich full-color streets, parks, buildings & water)
 * - Positron (minimal clean light cartography)
 * - Dark Matter (sleek midnight slate cartography)
 * Falls back to SimulatedMapCanvas in Compose @Preview.
 */
@Composable
fun FamilyMapView(
    members: List<FamilyMember>,
    modifier: Modifier = Modifier,
    isDarkMap: Boolean = false,
    mapStyleMode: MapStyleMode = MapStyleMode.AUTO,
    is3dEnabled: Boolean = false,
    cameraCommand: MapCameraCommand = MapCameraCommand.CenterOn(6.9147, 79.8612, 13.5),
    selectedMemberUid: String? = null,
    onMemberClick: ((FamilyMember) -> Unit)? = null,
    routePoints: List<RoutePoint> = emptyList(),
    highlightedRouteRange: IntRange? = null,
    replayPoint: RoutePoint? = null,
    replayMember: FamilyMember? = null
) {
    val effectiveDark = when (mapStyleMode) {
        MapStyleMode.DARK -> true
        MapStyleMode.LIBERTY, MapStyleMode.POSITRON -> false
        MapStyleMode.AUTO -> isDarkMap
    }

    if (LocalInspectionMode.current) {
        val fallbackLat = when (cameraCommand) {
            is MapCameraCommand.CenterOn -> cameraCommand.lat
            is MapCameraCommand.FitPoints -> cameraCommand.points.firstOrNull()?.first ?: 6.9147
        }
        val fallbackLng = when (cameraCommand) {
            is MapCameraCommand.CenterOn -> cameraCommand.lng
            is MapCameraCommand.FitPoints -> cameraCommand.points.firstOrNull()?.second ?: 79.8612
        }
        SimulatedMapCanvas(
            members = members,
            isDarkMap = effectiveDark,
            centerLat = fallbackLat,
            centerLng = fallbackLng,
            selectedMemberUid = selectedMemberUid,
            onMemberClick = onMemberClick,
            routePoints = routePoints,
            highlightedRouteRange = highlightedRouteRange,
            replayPoint = replayPoint,
            replayMember = replayMember,
            modifier = modifier
        )
        return
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val reduceMotion = rememberReducedMotion()
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val palette = if (effectiveDark) DarkExtendedColors else LightExtendedColors

    val mapView = remember(context) {
        MapLibre.getInstance(context.applicationContext)
        MapView(context).apply { onCreate(null) }
    }

    var mapLibreMap by remember { mutableStateOf<MapLibreMap?>(null) }
    var loadedStyleUri by remember { mutableStateOf<String?>(null) }
    var cameraFrameTick by remember { mutableIntStateOf(0) }

    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> mapView.onStart()
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                Lifecycle.Event.ON_STOP -> mapView.onStop()
                Lifecycle.Event.ON_DESTROY -> mapView.onDestroy()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            runCatching {
                mapView.onPause()
                mapView.onStop()
                mapView.onDestroy()
            }
        }
    }

    val targetStyleUri = when (mapStyleMode) {
        MapStyleMode.LIBERTY -> OPENFREEMAP_LIBERTY_STYLE
        MapStyleMode.POSITRON -> OPENFREEMAP_POSITRON_STYLE
        MapStyleMode.DARK -> OPENFREEMAP_DARK_STYLE
        MapStyleMode.AUTO -> if (isDarkMap) OPENFREEMAP_DARK_STYLE else OPENFREEMAP_LIBERTY_STYLE
    }

    LaunchedEffect(mapLibreMap, targetStyleUri) {
        val map = mapLibreMap ?: return@LaunchedEffect
        if (loadedStyleUri != targetStyleUri) {
            loadedStyleUri = targetStyleUri
            map.setStyle(Style.Builder().fromUri(targetStyleUri)) {
                cameraFrameTick++
            }
        }
    }

    LaunchedEffect(mapLibreMap, is3dEnabled) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val current = map.cameraPosition
        val targetTilt = if (is3dEnabled) 55.0 else 0.0
        val targetZoom = if (is3dEnabled && current.zoom < 15.8) 16.2 else current.zoom
        val update = CameraUpdateFactory.newCameraPosition(
            CameraPosition.Builder(current)
                .tilt(targetTilt)
                .zoom(targetZoom)
                .build()
        )
        val animMs = if (reduceMotion) 0 else 450
        if (animMs == 0) map.moveCamera(update) else map.animateCamera(update, animMs)
    }

    LaunchedEffect(mapLibreMap, cameraCommand) {
        val map = mapLibreMap ?: return@LaunchedEffect
        val animMs = if (reduceMotion) 0 else FamMotion.EmphasizedMs
        val targetTilt = if (is3dEnabled) 55.0 else 0.0

        when (cameraCommand) {
            is MapCameraCommand.CenterOn -> {
                if (cameraCommand.lat == 0.0 && cameraCommand.lng == 0.0) return@LaunchedEffect
                val targetZoom = if (is3dEnabled && cameraCommand.zoom < 15.8) 16.2 else cameraCommand.zoom
                val update = CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(LatLng(cameraCommand.lat, cameraCommand.lng))
                        .zoom(targetZoom)
                        .tilt(targetTilt)
                        .build()
                )
                if (animMs == 0) map.moveCamera(update) else map.animateCamera(update, animMs)
            }

            is MapCameraCommand.FitPoints -> {
                val valid = cameraCommand.points.filter { it.first != 0.0 || it.second != 0.0 }
                if (valid.isEmpty()) return@LaunchedEffect
                if (valid.size == 1) {
                    val only = valid.first()
                    val update = CameraUpdateFactory.newLatLngZoom(LatLng(only.first, only.second), 15.2)
                    if (animMs == 0) map.moveCamera(update) else map.animateCamera(update, animMs)
                } else {
                    val boundsBuilder = LatLngBounds.Builder()
                    valid.forEach { boundsBuilder.include(LatLng(it.first, it.second)) }
                    val sidePad = with(density) { 64.dp.roundToPx() }
                    val topPad = with(density) { 120.dp.roundToPx() }
                    val bottomPad = with(density) { cameraCommand.bottomPaddingDp.dp.roundToPx() }
                    val update = CameraUpdateFactory.newLatLngBounds(
                        boundsBuilder.build(),
                        sidePad,
                        topPad,
                        sidePad,
                        bottomPad
                    )
                    if (animMs == 0) map.moveCamera(update) else map.animateCamera(update, animMs)
                }
            }
        }
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. Native MapLibre GL Surface
        AndroidView(
            factory = {
                mapView.getMapAsync { map ->
                    map.uiSettings.apply {
                        isCompassEnabled = false
                        isLogoEnabled = false
                        isAttributionEnabled = false
                        isRotateGesturesEnabled = true
                        isTiltGesturesEnabled = true
                    }
                    map.addOnCameraMoveListener { cameraFrameTick++ }
                    map.addOnCameraIdleListener { cameraFrameTick++ }
                    mapLibreMap = map
                }
                mapView
            },
            modifier = Modifier.fillMaxSize()
        )

        val map = mapLibreMap
        val frameTick = cameraFrameTick

        if (map != null && frameTick >= 0) {
            fun project(lat: Double, lng: Double): Offset? {
                if (lat == 0.0 && lng == 0.0) return null
                val pt = runCatching {
                    map.projection.toScreenLocation(LatLng(lat, lng))
                }.getOrNull() ?: return null
                return Offset(pt.x, pt.y)
            }

            // 2. Speed-Colored Route History Polyline Overlay
            if (routePoints.size >= 2) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    for (i in 0 until routePoints.lastIndex) {
                        val a = routePoints[i]
                        val b = routePoints[i + 1]
                        val ptA = project(a.lat, a.lng) ?: continue
                        val ptB = project(b.lat, b.lng) ?: continue

                        val avgSpeed = (a.speedKmh + b.speedKmh) / 2f
                        val segColor = when {
                            avgSpeed < 5f -> palette.speedSlow
                            avgSpeed < 40f -> palette.speedCity
                            avgSpeed < 70f -> palette.speedArterial
                            else -> palette.speedHighway
                        }

                        val inHighlight = highlightedRouteRange == null ||
                            (i in highlightedRouteRange && (i + 1) in highlightedRouteRange)

                        drawLine(
                            color = if (effectiveDark) Color(0xD90B0F19) else Color(0xF0FFFFFF),
                            start = ptA,
                            end = ptB,
                            strokeWidth = if (inHighlight) 9.5.dp.toPx() else 5.dp.toPx(),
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

                val first = routePoints.first()
                val last = routePoints.last()
                project(first.lat, first.lng)?.let {
                    MapLibreTerminalPin(offset = it, label = "Start · ${first.timeLabel}", isEnd = false)
                }
                project(last.lat, last.lng)?.let {
                    MapLibreTerminalPin(offset = it, label = "End · ${last.timeLabel}", isEnd = true)
                }
            }

            // 3. Replay Scrubber Live Marker (History screen)
            if (replayPoint != null && replayMember != null) {
                project(replayPoint.lat, replayPoint.lng)?.let { pos ->
                    MapLibreMemberMarker(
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
            }

            // 4. Gliding Family Member Avatar Markers with Full-Double Precision & Pixel-Accurate Pin Tip
            members.forEach { member ->
                if (member.lat == 0.0 && member.lng == 0.0) return@forEach
                key(member.uid) {
                    var startLat by remember { mutableDoubleStateOf(member.lat) }
                    var startLng by remember { mutableDoubleStateOf(member.lng) }
                    var endLat by remember { mutableDoubleStateOf(member.lat) }
                    var endLng by remember { mutableDoubleStateOf(member.lng) }
                    val glideProgress = remember { Animatable(1f) }

                    LaunchedEffect(member.lat, member.lng) {
                        val currentLat = startLat + (endLat - startLat) * glideProgress.value.toDouble()
                        val currentLng = startLng + (endLng - startLng) * glideProgress.value.toDouble()
                        startLat = currentLat
                        startLng = currentLng
                        endLat = member.lat
                        endLng = member.lng

                        if (reduceMotion) {
                            glideProgress.snapTo(1f)
                        } else {
                            val durationMs = if (member.speedKmh >= 10f) 2600 else if (member.isMoving) 1600 else 650
                            glideProgress.snapTo(0f)
                            glideProgress.animateTo(
                                targetValue = 1f,
                                animationSpec = tween(
                                    durationMillis = durationMs,
                                    easing = LinearOutSlowInEasing
                                )
                            )
                        }
                    }

                    val displayLat = startLat + (endLat - startLat) * glideProgress.value.toDouble()
                    val displayLng = startLng + (endLng - startLng) * glideProgress.value.toDouble()
                    val pos = project(displayLat, displayLng)
                    if (pos != null) {
                        MapLibreMemberMarker(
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
            }
        }

        // Subtle top gradient scrim so floating top bar & status bar read crisply over bright map tiles
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp)
                .align(Alignment.TopCenter)
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            if (effectiveDark) Color(0x880B0F19) else Color(0x55F8FAFC),
                            Color.Transparent
                        )
                    )
                )
        )

        // OpenFreeMap / OpenStreetMap Attribution Pill
        Box(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 12.dp, bottom = 12.dp)
                .clip(RoundedCornerShape(16.dp))
                .background(palette.glassSurface.copy(alpha = 0.88f))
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

@Composable
private fun MapLibreMemberMarker(
    member: FamilyMember,
    screenOffset: Offset,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val density = LocalDensity.current
    val fallbackWidthPx = with(density) { 128.dp.roundToPx() }
    val fallbackHeightPx = with(density) { 92.dp.roundToPx() }
    var measuredSize by remember { mutableStateOf(IntSize(fallbackWidthPx, fallbackHeightPx)) }
    val pointerColor = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface

    Column(
        modifier = Modifier
            .onSizeChanged { if (it.width > 0 && it.height > 0) measuredSize = it }
            .offset {
                // Anchor exact bottom-center tip of the pin triangle to the GPS street coordinate
                IntOffset(
                    x = (screenOffset.x - measuredSize.width / 2f).roundToInt(),
                    y = (screenOffset.y - measuredSize.height.toFloat()).roundToInt()
                )
            }
            .defaultMinSize(minWidth = 96.dp)
            .clickable(onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        MemberAvatar(
            initials = member.initials,
            avatarColorHex = member.avatarColorHex,
            status = member.status,
            photoUrl = member.photoUrl,
            size = if (isSelected) 54.dp else 46.dp,
            isMoving = member.isMoving,
            bearingDegrees = member.bearingDegrees,
            enableLivePulse = member.status == MemberStatus.LIVE,
            contentDescriptionText = "${member.name} on map, ${member.status.shortLabel}"
        )

        Spacer(modifier = Modifier.height(2.dp))

        val pillShape = RoundedCornerShape(16.dp)
        Row(
            modifier = Modifier
                .shadow(5.dp, pillShape)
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
                else MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
            )
            if (member.isMoving) {
                Text(
                    text = "· ${member.speedKmh.roundToInt()} km/h",
                    style = MaterialTheme.typography.labelSmall.tabular(),
                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary.copy(alpha = 0.9f)
                    else MaterialTheme.colorScheme.primary,
                    maxLines = 1,
                    softWrap = false
                )
            }
        }

        // Crisp downward pin anchor triangle pointing to exact street coordinate
        Canvas(modifier = Modifier.size(width = 12.dp, height = 7.dp)) {
            val path = Path().apply {
                moveTo(0f, 0f)
                lineTo(size.width, 0f)
                lineTo(size.width / 2f, size.height)
                close()
            }
            drawPath(path = path, color = pointerColor)
        }
    }
}

@Composable
private fun MapLibreTerminalPin(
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
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                softWrap = false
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
