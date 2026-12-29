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
 * a clean DayRouteHistory:
 * - Filters out indoor GPS drift and walking around inside/near home (<150m excursion).
 * - Only counts real outdoor trips in totalDistanceKm and movingDurationLabel.
 * - Produces a connected timeline of Stops and real outdoor Trips.
 */
object RouteTimelineBuilder {

    private const val MOVING_SPEED_KMH = 4.0f
    private const val MIN_STOP_DURATION_MS = 180_000L // 3 minutes
    private const val STOP_RADIUS_METERS = 120.0
    private const val MIN_REAL_TRIP_EXCURSION_METERS = 150.0
    private const val MAX_PLAUSIBLE_SPEED_KMH = 220.0

    fun build(
        memberUid: String,
        isoDate: String,
        rawPoints: List<RoutePoint>,
        homeLat: Double? = null,
        homeLng: Double? = null
    ): DayRouteHistory {
        val sorted = rawPoints.sortedBy { it.timestampEpochMs }
        if (sorted.isEmpty()) {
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

        // Step 1: Reject impossible GPS teleport spikes (>25 km or >220 km/h instantaneous jump)
        val cleaned = mutableListOf(sorted.first())
        for (i in 1 until sorted.size) {
            val prev = cleaned.last()
            val curr = sorted[i]
            val distM = haversineMeters(prev.lat, prev.lng, curr.lat, curr.lng)
            val dtSec = ((curr.timestampEpochMs - prev.timestampEpochMs).coerceAtLeast(1000L)) / 1000.0
            val impliedKmh = (distM / dtSec) * 3.6
            if (distM < 25_000.0 && impliedKmh <= MAX_PLAUSIBLE_SPEED_KMH) {
                cleaned.add(curr)
            }
        }

        if (cleaned.size == 1) {
            val only = cleaned.first()
            val atHome = isNearHome(only.lat, only.lng, homeLat, homeLng)
            return DayRouteHistory(
                memberUid = memberUid,
                isoDate = isoDate,
                points = cleaned,
                segments = listOf(
                    TimelineSegment(
                        id = "stop_0",
                        type = TimelineSegmentType.STOP,
                        title = if (atHome) "Home" else "Stayed at location",
                        timeRangeLabel = only.timeLabel,
                        subtitle = if (atHome) "At Home · Battery ${only.batteryPercent}%" else "No trips outside this area · Battery ${only.batteryPercent}%",
                        durationLabel = "Single fix",
                        startPointIndex = 0,
                        endPointIndex = 0
                    )
                ),
                totalDistanceKm = 0f,
                movingDurationLabel = "0m",
                maxSpeedKmh = 0,
                stopsCount = 1
            )
        }

        // Step 2: Check if the entire day stayed within Home or a single stay zone (<150m max excursion)
        val origin = cleaned.first()
        val stayedAtHomeAllDay = homeLat != null && homeLng != null &&
            cleaned.all { haversineMeters(homeLat, homeLng, it.lat, it.lng) < MIN_REAL_TRIP_EXCURSION_METERS }
        val maxDayExcursion = cleaned.maxOf { haversineMeters(origin.lat, origin.lng, it.lat, it.lng) }
        if (stayedAtHomeAllDay || maxDayExcursion < MIN_REAL_TRIP_EXCURSION_METERS) {
            val medianLat = if (stayedAtHomeAllDay && homeLat != null) homeLat else cleaned.map { it.lat }.sorted()[cleaned.size / 2]
            val medianLng = if (stayedAtHomeAllDay && homeLng != null) homeLng else cleaned.map { it.lng }.sorted()[cleaned.size / 2]
            val last = cleaned.last()
            val atHome = stayedAtHomeAllDay || isNearHome(medianLat, medianLng, homeLat, homeLng)
            val anchorPoint = last.copy(
                lat = medianLat,
                lng = medianLng,
                speedKmh = 0f
            )
            val stayDurationMs = (last.timestampEpochMs - origin.timestampEpochMs).coerceAtLeast(60_000L)
            return DayRouteHistory(
                memberUid = memberUid,
                isoDate = isoDate,
                points = listOf(anchorPoint),
                segments = listOf(
                    TimelineSegment(
                        id = "stop_home",
                        type = TimelineSegmentType.STOP,
                        title = if (atHome) "Home" else "Stayed at location",
                        timeRangeLabel = "${origin.timeLabel} – ${last.timeLabel}",
                        subtitle = if (atHome) "Stayed at Home · No trips outside · Battery ${last.batteryPercent}%" else "No trips outside this area · Battery ${last.batteryPercent}%",
                        durationLabel = formatDuration(stayDurationMs),
                        startPointIndex = 0,
                        endPointIndex = 0
                    )
                ),
                totalDistanceKm = 0f,
                movingDurationLabel = "0m",
                maxSpeedKmh = 0,
                stopsCount = 1
            )
        }

        // Step 3: Segment into Stops and real outdoor Trips (filtering sub-150m indoor drift trips)
        val rawSegments = segmentTimeline(cleaned, homeLat, homeLng)
        val mergedSegments = mergeFakeMicroTrips(cleaned, rawSegments, homeLat, homeLng)

        // Step 4: Compute distance, moving time & top speed ONLY from real outdoor Trips
        var totalTripDistanceMeters = 0.0
        var totalTripMovingMs = 0L
        var maxTripSpeed = 0f

        mergedSegments.filter { it.type == TimelineSegmentType.TRIP }.forEach { seg ->
            val startIdx = seg.startPointIndex.coerceIn(0, cleaned.lastIndex)
            val endIdx = seg.endPointIndex.coerceIn(startIdx, cleaned.lastIndex)
            val legStart = (startIdx - 1).coerceAtLeast(0)
            for (i in legStart until endIdx) {
                val a = cleaned[i]
                val b = cleaned[i + 1]
                val stepDist = haversineMeters(a.lat, a.lng, b.lat, b.lng)
                if (stepDist < 25_000.0) {
                    totalTripDistanceMeters += stepDist
                }
                if (a.speedKmh > maxTripSpeed) maxTripSpeed = a.speedKmh
                if (b.speedKmh > maxTripSpeed) maxTripSpeed = b.speedKmh
            }
            totalTripMovingMs += (cleaned[endIdx].timestampEpochMs - cleaned[startIdx].timestampEpochMs)
                .coerceAtLeast(0L)
        }

        val stopsCount = mergedSegments.count { it.type == TimelineSegmentType.STOP }

        return DayRouteHistory(
            memberUid = memberUid,
            isoDate = isoDate,
            points = cleaned,
            segments = mergedSegments,
            totalDistanceKm = ((totalTripDistanceMeters / 100.0).roundToInt() / 10f),
            movingDurationLabel = if (totalTripMovingMs > 0L) formatDuration(totalTripMovingMs) else "0m",
            maxSpeedKmh = maxTripSpeed.roundToInt(),
            stopsCount = stopsCount
        )
    }

    private fun isNearHome(lat: Double, lng: Double, homeLat: Double?, homeLng: Double?): Boolean {
        if (homeLat == null || homeLng == null) return false
        return haversineMeters(lat, lng, homeLat, homeLng) <= 160.0
    }

    private fun segmentTimeline(
        points: List<RoutePoint>,
        homeLat: Double?,
        homeLng: Double?
    ): List<TimelineSegment> {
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
                    if (distFromAnchor <= STOP_RADIUS_METERS && next.speedKmh < 12f) {
                        endIdx++
                    } else {
                        break
                    }
                }

                val durationMs = (points[endIdx].timestampEpochMs - startPt.timestampEpochMs).coerceAtLeast(0L)
                if (durationMs >= MIN_STOP_DURATION_MS || (idx == 0 && endIdx == points.lastIndex)) {
                    val endPt = points[endIdx]
                    val atHome = isNearHome(startPt.lat, startPt.lng, homeLat, homeLng)
                    result.add(
                        TimelineSegment(
                            id = "seg_${segmentCounter++}",
                            type = TimelineSegmentType.STOP,
                            title = when {
                                atHome -> "Home"
                                idx == 0 -> "Start location"
                                else -> "Stop #${result.count { it.type == TimelineSegmentType.STOP } + 1}"
                            },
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
                        if (d <= STOP_RADIUS_METERS && candidate.speedKmh < 12f) {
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
                    title = if (tripMaxSpeed >= 20f) "Drive" else "Outdoor Walk / Trip",
                    timeRangeLabel = "${start.timeLabel} – ${end.timeLabel}",
                    subtitle = "Recorded route segment",
                    distanceKm = distKm,
                    maxSpeedKmh = tripMaxSpeed.roundToInt(),
                    durationLabel = formatDuration(durMs),
                    startPointIndex = tripStartIdx,
                    endPointIndex = tripEndIdx
                )
            )

            idx = tripEndIdx + 1
        }

        return result
    }

    /**
     * Converts any sub-150m excursion "trip" (indoor drift / walking around the yard) into a Stop,
     * and merges consecutive Stops so the timeline stays crisp and honest.
     */
    private fun mergeFakeMicroTrips(
        points: List<RoutePoint>,
        segments: List<TimelineSegment>,
        homeLat: Double?,
        homeLng: Double?
    ): List<TimelineSegment> {
        val normalized = segments.map { seg ->
            if (seg.type != TimelineSegmentType.TRIP) return@map seg
            val start = points[seg.startPointIndex.coerceIn(0, points.lastIndex)]
            val end = points[seg.endPointIndex.coerceIn(0, points.lastIndex)]
            var maxExcursion = 0.0
            for (i in seg.startPointIndex..seg.endPointIndex) {
                val d = haversineMeters(start.lat, start.lng, points[i].lat, points[i].lng)
                if (d > maxExcursion) maxExcursion = d
            }
            if (maxExcursion < MIN_REAL_TRIP_EXCURSION_METERS) {
                val atHome = isNearHome(start.lat, start.lng, homeLat, homeLng)
                seg.copy(
                    type = TimelineSegmentType.STOP,
                    title = if (atHome) "Home" else "Stayed at location",
                    subtitle = "%.4f° N, %.4f° E · Battery %d%%".format(start.lat, start.lng, end.batteryPercent),
                    distanceKm = 0f,
                    maxSpeedKmh = 0
                )
            } else {
                seg
            }
        }

        val merged = mutableListOf<TimelineSegment>()
        for (seg in normalized) {
            val prev = merged.lastOrNull()
            if (prev != null && prev.type == TimelineSegmentType.STOP && seg.type == TimelineSegmentType.STOP) {
                val startPt = points[prev.startPointIndex]
                val endPt = points[seg.endPointIndex]
                val durMs = (endPt.timestampEpochMs - startPt.timestampEpochMs).coerceAtLeast(60_000L)
                merged[merged.lastIndex] = prev.copy(
                    timeRangeLabel = "${startPt.timeLabel} – ${endPt.timeLabel}",
                    durationLabel = formatDuration(durMs),
                    endPointIndex = seg.endPointIndex
                )
            } else {
                merged.add(seg)
            }
        }
        return merged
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
