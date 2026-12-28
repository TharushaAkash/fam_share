package com.example.familytracker.domain

import com.example.familytracker.domain.model.DayRouteHistory
import com.example.familytracker.domain.model.RoutePoint
import com.example.familytracker.domain.model.TimelineSegment
import com.example.familytracker.domain.model.TimelineSegmentType
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Pure domain engine that transforms raw chronological GPS points for a day into
 * a DayRouteHistory with Haversine distance, active moving duration, top speed,
 * and a connected timeline of Stops and Trips.
 */
object RouteTimelineBuilder {

    private const val MOVING_SPEED_KMH = 3.5f
    private const val MIN_STOP_DURATION_MS = 180_000L // 3 minutes
    private const val STOP_RADIUS_METERS = 65.0

    fun build(
        memberUid: String,
        isoDate: String,
        rawPoints: List<RoutePoint>
    ): DayRouteHistory {
        val points = rawPoints.sortedBy { it.timestampEpochMs }
        if (points.isEmpty()) {
            return DayRouteHistory(
                memberUid = memberUid,
                isoDate = isoDate,
                points = emptyList(),
                segments = emptyList(),
                totalDistanceKm = 0f,
                movingDurationLabel = "0m",
                maxSpeedKmh = 0,
                stopsCount = 0
            )
        }

        if (points.size == 1) {
            val only = points.first()
            return DayRouteHistory(
                memberUid = memberUid,
                isoDate = isoDate,
                points = points,
                segments = listOf(
                    TimelineSegment(
                        id = "stop_0",
                        type = TimelineSegmentType.STOP,
                        title = "Recorded location",
                        timeRangeLabel = only.timeLabel,
                        subtitle = "%.4f° N, %.4f° E · Battery %d%%".format(only.lat, only.lng, only.batteryPercent),
                        durationLabel = "Single fix",
                        startPointIndex = 0,
                        endPointIndex = 0
                    )
                ),
                totalDistanceKm = 0f,
                movingDurationLabel = "0m",
                maxSpeedKmh = only.speedKmh.roundToInt(),
                stopsCount = 1
            )
        }

        var totalDistanceMeters = 0.0
        var totalMovingMs = 0L
        var maxSpeed = 0f

        for (i in 0 until points.lastIndex) {
            val a = points[i]
            val b = points[i + 1]
            val distM = haversineMeters(a.lat, a.lng, b.lat, b.lng)
            val dtMs = (b.timestampEpochMs - a.timestampEpochMs).coerceAtLeast(0L)
            if (distM < 25_000.0) { // ignore impossible GPS teleport spikes
                totalDistanceMeters += distM
            }
            if (a.speedKmh >= MOVING_SPEED_KMH || b.speedKmh >= MOVING_SPEED_KMH) {
                totalMovingMs += dtMs
            }
            if (a.speedKmh > maxSpeed) maxSpeed = a.speedKmh
            if (b.speedKmh > maxSpeed) maxSpeed = b.speedKmh
        }

        val segments = segmentTimeline(points)
        val stopsCount = segments.count { it.type == TimelineSegmentType.STOP }

        return DayRouteHistory(
            memberUid = memberUid,
            isoDate = isoDate,
            points = points,
            segments = segments,
            totalDistanceKm = ((totalDistanceMeters / 100.0).roundToInt() / 10f),
            movingDurationLabel = formatDuration(totalMovingMs),
            maxSpeedKmh = maxSpeed.roundToInt(),
            stopsCount = stopsCount
        )
    }

    private fun segmentTimeline(points: List<RoutePoint>): List<TimelineSegment> {
        val result = mutableListOf<TimelineSegment>()
        var idx = 0
        var segmentCounter = 0

        while (idx < points.size) {
            val startPt = points[idx]
            val isStationaryStart = startPt.speedKmh < MOVING_SPEED_KMH

            if (isStationaryStart) {
                var endIdx = idx
                while (endIdx + 1 < points.size) {
                    val next = points[endIdx + 1]
                    val distFromAnchor = haversineMeters(startPt.lat, startPt.lng, next.lat, next.lng)
                    if (next.speedKmh < MOVING_SPEED_KMH && distFromAnchor <= STOP_RADIUS_METERS) {
                        endIdx++
                    } else {
                        break
                    }
                }

                val durationMs = (points[endIdx].timestampEpochMs - startPt.timestampEpochMs).coerceAtLeast(0L)
                if (durationMs >= MIN_STOP_DURATION_MS || (idx == 0 && endIdx == points.lastIndex)) {
                    val endPt = points[endIdx]
                    result.add(
                        TimelineSegment(
                            id = "seg_${segmentCounter++}",
                            type = TimelineSegmentType.STOP,
                            title = if (idx == 0) "Start location" else "Stop #${result.count { it.type == TimelineSegmentType.STOP } + 1}",
                            timeRangeLabel = "${startPt.timeLabel} – ${endPt.timeLabel}",
                            subtitle = "%.4f° N, %.4f° E · Battery %d%%".format(startPt.lat, startPt.lng, endPt.batteryPercent),
                            durationLabel = formatDuration(durationMs),
                            startPointIndex = idx,
                            endPointIndex = endIdx
                        )
                    )
                    idx = endIdx + 1
                    continue
                }
            }

            // Build moving Trip segment until next qualifying Stop
            val tripStartIdx = idx
            var tripEndIdx = idx
            var tripDistMeters = 0.0
            var tripMaxSpeed = points[idx].speedKmh

            while (tripEndIdx + 1 < points.size) {
                val curr = points[tripEndIdx]
                val next = points[tripEndIdx + 1]

                // Peek ahead to see if a real >=3 min Stop begins at `next`
                if (next.speedKmh < MOVING_SPEED_KMH) {
                    var stopLookahead = tripEndIdx + 1
                    while (stopLookahead + 1 < points.size) {
                        val candidate = points[stopLookahead + 1]
                        val d = haversineMeters(next.lat, next.lng, candidate.lat, candidate.lng)
                        if (candidate.speedKmh < MOVING_SPEED_KMH && d <= STOP_RADIUS_METERS) {
                            stopLookahead++
                        } else {
                            break
                        }
                    }
                    val stopDur = points[stopLookahead].timestampEpochMs - next.timestampEpochMs
                    if (stopDur >= MIN_STOP_DURATION_MS) {
                        break
                    }
                }

                val stepDist = haversineMeters(curr.lat, curr.lng, next.lat, next.lng)
                if (stepDist < 25_000.0) {
                    tripDistMeters += stepDist
                }
                if (next.speedKmh > tripMaxSpeed) tripMaxSpeed = next.speedKmh
                tripEndIdx++
            }

            val start = points[tripStartIdx]
            val end = points[tripEndIdx]
            val durMs = (end.timestampEpochMs - start.timestampEpochMs).coerceAtLeast(0L)
            val distKm = ((tripDistMeters / 100.0).roundToInt() / 10f)

            result.add(
                TimelineSegment(
                    id = "seg_${segmentCounter++}",
                    type = TimelineSegmentType.TRIP,
                    title = if (tripMaxSpeed >= 20f) "Drive" else "Walk / Local Trip",
                    timeRangeLabel = "${start.timeLabel} – ${end.timeLabel}",
                    subtitle = "Recorded route segment",
                    distanceKm = distKm,
                    maxSpeedKmh = tripMaxSpeed.roundToInt(),
                    durationLabel = formatDuration(durMs),
                    startPointIndex = tripStartIdx,
                    endPointIndex = tripEndIdx
                )
            )

            idx = if (tripEndIdx == tripStartIdx) tripEndIdx + 1 else tripEndIdx + 1
        }

        return result
    }

    fun haversineMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Double {
        val r = 6_371_000.0
        val dLat = Math.toRadians(lat2 - lat1)
        val dLng = Math.toRadians(lng2 - lng1)
        val a = sin(dLat / 2).pow(2) +
            cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLng / 2).pow(2)
        val c = 2 * atan2(sqrt(a), sqrt(1 - a))
        return r * c
    }

    private fun formatDuration(ms: Long): String {
        val totalMinutes = (ms / 60_000L).coerceAtLeast(1L)
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return when {
            hours > 0 && mins > 0 -> "$hours hr $mins min"
            hours > 0 -> "$hours hr"
            else -> "$mins min"
        }
    }
}
