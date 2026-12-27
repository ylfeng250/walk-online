package com.walkonline.app

import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.geo.CoordinateTransform
import com.walkonline.app.geo.FilterDecision
import com.walkonline.app.geo.FootprintAnalytics
import com.walkonline.app.geo.GpsAntiDriftEngine
import com.walkonline.app.geo.RawGpsFix
import com.walkonline.app.geo.SpeedBand
import com.walkonline.app.geo.TrackingProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.cos

class GpsHighSpeedTrackingTest {

    private val profile = TrackingProfile.BALANCED
    private val base = 1_000_000L

    @Test
    fun metroExitIsRecordedAtTrueStationNotBlendedTowardEntrance() {
        val engine = GpsAntiDriftEngine()
        assertAccepted(engine.process(fixAt(0.0, 0.0, base, speed = 0f, hasSpeed = true), profile))
        // Train pulls away east at 15 m/s with clean Doppler
        for (i in 1..4) {
            assertAccepted(engine.process(fixAt(75.0 * i, 0.0, base + 5_000L * i, speed = 15f, bearing = 90f), profile))
        }

        // 10 minutes underground, then the receiver re-acquires at the exit ~6 km away
        val exitT = base + 20_000L + 600_000L
        val exitEast = 4_000.0
        val exitNorth = 4_500.0
        assertRejected(engine.process(fixAt(exitEast, exitNorth, exitT, speed = 1.2f, bearing = 0f), profile))
        val raw = fixAt(exitEast, exitNorth + 12.0, exitT + 10_000L, speed = 1.2f, bearing = 0f)
        val accepted = assertAccepted(engine.process(raw, profile))

        assertTrue(distance(accepted.smoothedFix, raw) < 1.0)
        // Segment speed reflects the ride (~10 m/s), not the walking speed at the exit
        assertTrue(accepted.computedSpeedMps > 5f)
    }

    @Test
    fun holdsSingleMidRideJumpAndKeepsTrackOnLine() {
        val engine = GpsAntiDriftEngine()
        val t = rideEast(engine, speed = 20f, fixes = 6)
        val lastEast = 100.0 * 5

        // Moving-AP / multipath glitch 400m off the line
        val spike = engine.process(fixAt(lastEast + 100.0, 400.0, t + 5_000L, speed = 20f, bearing = 90f), profile)
        assertRejected(spike)
        assertTrue((spike as FilterDecision.Reject).reason.startsWith("suspected_jump"))

        val back = fixAt(lastEast + 200.0, 0.0, t + 10_000L, speed = 20f, bearing = 90f)
        val accepted = assertAccepted(engine.process(back, profile))
        assertTrue(distance(accepted.smoothedFix, back) < 10.0)
    }

    @Test
    fun confirmsGenuineJumpWithSecondConsistentFix() {
        val engine = GpsAntiDriftEngine()
        val t = rideEast(engine, speed = 20f, fixes = 6)
        val lastEast = 100.0 * 5

        assertRejected(engine.process(fixAt(lastEast + 100.0, 300.0, t + 5_000L, speed = 20f, bearing = 90f), profile))
        val confirm = fixAt(lastEast + 200.0, 300.0, t + 10_000L, speed = 20f, bearing = 90f)
        val accepted = assertAccepted(engine.process(confirm, profile))
        assertTrue(distance(accepted.smoothedFix, confirm) < 1.0)
    }

    @Test
    fun rejectsNetworkFixFasterThanAnyMetro() {
        val engine = GpsAntiDriftEngine()
        assertAccepted(engine.process(fixAt(0.0, 0.0, base), profile))
        // 3 km in 60 s = 50 m/s from a Wi-Fi/cell fix
        val decision = engine.process(fixAt(3_000.0, 0.0, base + 60_000L, acc = 30f, provider = "network"), profile)
        assertRejected(decision)
        assertTrue((decision as FilterDecision.Reject).reason.startsWith("teleport_spike"))
    }

    @Test
    fun highSpeedRailTrackHasNoSmoothingLag() {
        val engine = GpsAntiDriftEngine()
        assertAccepted(engine.process(fixAt(0.0, 0.0, base, acc = 20f), profile))
        assertRejected(engine.process(fixAt(400.0, 0.0, base + 5_000L, acc = 20f, speed = 80f, bearing = 90f), profile))
        for (i in 2..12) {
            // In-carriage receivers report 30-50m accuracy once at speed
            val acc = if (i < 4) 20f else 45f
            val raw = fixAt(400.0 * i, 0.0, base + 5_000L * i, acc = acc, speed = 80f, bearing = 90f)
            val accepted = assertAccepted(engine.process(raw, profile))
            assertTrue("fix $i lagged ${distance(accepted.smoothedFix, raw)}m", distance(accepted.smoothedFix, raw) < 5.0)
        }
    }

    @Test
    fun departureSpikeIsReplacedInsteadOfRecorded() {
        val engine = GpsAntiDriftEngine()
        assertAccepted(engine.process(fixAt(0.0, 0.0, base), profile))
        assertRejected(engine.process(fixAt(300.0, 0.0, base + 5_000L), profile))
        val outAndBack = engine.process(fixAt(0.0, 30.0, base + 10_000L), profile)
        assertRejected(outAndBack)
        assertEquals("departure_out_and_back_spike", (outAndBack as FilterDecision.Reject).reason)

        val real = fixAt(0.0, 45.0, base + 15_000L)
        val accepted = assertAccepted(engine.process(real, profile))
        assertTrue(distance(accepted.smoothedFix, real) < 1.0)
    }

    @Test
    fun metroGapSegmentUsesAverageSpeedNotExitWalkingSpeed() {
        val pts = listOf(
            point(1, 39.9000, 116.4000, 0L, speed = 1.2f),
            // ~6 km in 10 minutes, reported Doppler is walking pace out of the station
            point(2, 39.9540, 116.4000, 600_000L, speed = 1.2f)
        )
        val segments = FootprintAnalytics.segmentBySpeedBand(pts)
        assertEquals(1, segments.size)
        assertEquals(SpeedBand.FROM_35_TO_120, segments[0].band)
    }

    /** Starts from rest and rides east at [speed]; returns timestamp of the last fix. */
    private fun rideEast(engine: GpsAntiDriftEngine, speed: Float, fixes: Int): Long {
        assertAccepted(engine.process(fixAt(0.0, 0.0, base, speed = 0f, hasSpeed = true), profile))
        var t = base
        for (i in 1 until fixes) {
            t = base + 5_000L * i
            assertAccepted(engine.process(fixAt(speed * 5.0 * i, 0.0, t, speed = speed, bearing = 90f), profile))
        }
        return t
    }

    private fun assertAccepted(decision: FilterDecision): FilterDecision.Accept {
        assertTrue("expected accept but got $decision", decision is FilterDecision.Accept)
        return decision as FilterDecision.Accept
    }

    private fun assertRejected(decision: FilterDecision) {
        assertTrue("expected reject but got $decision", decision is FilterDecision.Reject)
    }

    private fun distance(a: RawGpsFix, b: RawGpsFix): Double =
        CoordinateTransform.distanceMeters(a.latitude, a.longitude, b.latitude, b.longitude)

    private fun fixAt(
        eastMeters: Double,
        northMeters: Double,
        timestamp: Long,
        acc: Float = 8f,
        speed: Float = 0f,
        bearing: Float = 0f,
        provider: String = "gps",
        hasSpeed: Boolean = speed > 0f
    ): RawGpsFix {
        val lat = ORIGIN_LAT + Math.toDegrees(northMeters / EARTH_RADIUS)
        val lng = ORIGIN_LNG + Math.toDegrees(eastMeters / (EARTH_RADIUS * cos(Math.toRadians(ORIGIN_LAT))))
        return RawGpsFix(
            latitude = lat,
            longitude = lng,
            altitude = 45.0,
            accuracy = acc,
            speed = speed,
            bearing = bearing,
            timestamp = timestamp,
            provider = provider,
            hasSpeed = hasSpeed,
            hasBearing = hasSpeed && speed > 0f
        )
    }

    private fun point(id: Long, lat: Double, lng: Double, ts: Long, speed: Float) = TrackPointEntity(
        id = id,
        sessionId = 1L,
        dateKey = "2026-12-25",
        latitude = lat,
        longitude = lng,
        speed = speed,
        timestamp = ts
    )

    companion object {
        private const val ORIGIN_LAT = 39.9042
        private const val ORIGIN_LNG = 116.4074
        private const val EARTH_RADIUS = 6371008.8
    }
}
