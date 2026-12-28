package com.example.familytracker

import com.example.familytracker.domain.RouteTimelineBuilder
import com.example.familytracker.domain.model.RoutePoint
import com.example.familytracker.domain.model.TimelineSegmentType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RouteTimelineBuilderTest {

    @Test
    fun build_handlesEmptyPoints() {
        val history = RouteTimelineBuilder.build("u1", "2026-12-28", emptyList())
        assertEquals(0f, history.totalDistanceKm, 0.01f)
        assertTrue(history.segments.isEmpty())
        assertEquals(0, history.maxSpeedKmh)
    }

    @Test
    fun build_segmentsStopThenTripThenStop() {
        val t0 = 1_700_000_000_000L
        val pts = listOf(
            // 5-minute stationary stop at origin
            RoutePoint("1", 6.9114, 79.8632, 0f, 0f, 95, t0, "08:00 AM"),
            RoutePoint("2", 6.91145, 79.86325, 0.5f, 0f, 95, t0 + 300_000L, "08:05 AM"),
            // 10-minute moving drive (~2.2 km)
            RoutePoint("3", 6.9180, 79.8680, 42f, 35f, 94, t0 + 600_000L, "08:10 AM"),
            RoutePoint("4", 6.9260, 79.8740, 58f, 35f, 93, t0 + 900_000L, "08:15 AM"),
            // 6-minute stop at destination
            RoutePoint("5", 6.9261, 79.8741, 0f, 0f, 92, t0 + 960_000L, "08:16 AM"),
            RoutePoint("6", 6.9261, 79.8741, 0f, 0f, 92, t0 + 1_320_000L, "08:22 AM")
        )

        val history = RouteTimelineBuilder.build("u1", "2026-12-28", pts)

        assertTrue("Expected distance > 1.5 km", history.totalDistanceKm > 1.5f)
        assertEquals(58, history.maxSpeedKmh)
        assertEquals(3, history.segments.size)
        assertEquals(TimelineSegmentType.STOP, history.segments[0].type)
        assertEquals(TimelineSegmentType.TRIP, history.segments[1].type)
        assertEquals(TimelineSegmentType.STOP, history.segments[2].type)
    }

    @Test
    fun haversineMeters_approximatesKnownDistance() {
        // ~1 degree latitude is ~111.19 km
        val meters = RouteTimelineBuilder.haversineMeters(6.0, 79.8, 7.0, 79.8)
        assertTrue(meters in 110_000.0..112_500.0)
    }
}
