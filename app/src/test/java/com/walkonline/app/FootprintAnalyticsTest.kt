package com.walkonline.app

import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.geo.FootprintAnalytics
import com.walkonline.app.geo.TravelMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class FootprintAnalyticsTest {

    @Test
    fun calculatesExploredAreaWithGridDeduplication() {
        val pts = listOf(
            pt(1, 39.9000, 116.4000, 1000L),
            pt(2, 39.9001, 116.4001, 2000L), // Same ~100m cell
            pt(3, 39.9020, 116.4000, 3000L), // Different cell (~220m north)
            pt(4, 39.9020, 116.4030, 4000L)  // Different cell (~250m east)
        )
        val area = FootprintAnalytics.calculateExploredAreaKm2(pts)
        assertEquals(0.03, area, 0.005)
    }

    @Test
    fun segmentsTrackByTravelModeSpeed() {
        val pts = listOf(
            pt(1, 39.9000, 116.4000, 0L, speed = 1.5f),
            pt(2, 39.9001, 116.4000, 5_000L, speed = 1.5f),   // Walk
            pt(3, 39.9010, 116.4000, 20_000L, speed = 6.0f),  // Bike (~21.6 km/h)
            pt(4, 39.9040, 116.4000, 35_000L, speed = 18.0f)  // Drive (~64.8 km/h)
        )
        val segments = FootprintAnalytics.segmentByTravelMode(pts)
        assertEquals(3, segments.size)
        assertEquals(TravelMode.WALK, segments[0].mode)
        assertEquals(TravelMode.BIKE, segments[1].mode)
        assertEquals(TravelMode.DRIVE, segments[2].mode)
    }

    @Test
    fun detectsStayPointsAutomatically() {
        val base = 1_766_649_600_000L
        val pts = listOf(
            // Stay near (39.9065, 116.4040) for 12 minutes
            pt(1, 39.90650, 116.40400, base),
            pt(2, 39.90652, 116.40402, base + 4 * 60_000L),
            pt(3, 39.90651, 116.40401, base + 12 * 60_000L),
            // Move away 500m
            pt(4, 39.91100, 116.40400, base + 20 * 60_000L)
        )
        val stays = FootprintAnalytics.detectStayPoints(pts, radiusMeters = 120.0, minDurationMs = 8 * 60_000L)
        assertEquals(1, stays.size)
        assertTrue(stays[0].durationMs >= 12 * 60_000L)
    }

    @Test
    fun simplifiesDenseTrajectoryPreservingEndpoints() {
        val pts = (0..500).map { i ->
            pt(i.toLong(), 39.90 + i * 0.0001, 116.40 + (if (i == 250) 0.01 else 0.0), i * 1000L)
        }
        val simplified = FootprintAnalytics.simplifyPoints(pts, maxOutputPoints = 50)
        assertTrue(simplified.size <= 50)
        assertEquals(pts.first().id, simplified.first().id)
        assertEquals(pts.last().id, simplified.last().id)
    }

    private fun pt(
        id: Long,
        lat: Double,
        lng: Double,
        ts: Long,
        speed: Float = 0f
    ) = TrackPointEntity(
        id = id,
        sessionId = 1L,
        dateKey = "2026-12-25",
        latitude = lat,
        longitude = lng,
        speed = speed,
        timestamp = ts
    )
}
