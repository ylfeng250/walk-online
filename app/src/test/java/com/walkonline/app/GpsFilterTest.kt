package com.walkonline.app

import com.walkonline.app.geo.FilterDecision
import com.walkonline.app.geo.GpsAntiDriftEngine
import com.walkonline.app.geo.GpsFilter
import com.walkonline.app.geo.RawGpsFix
import com.walkonline.app.geo.TrackingProfile
import org.junit.Assert.assertTrue
import org.junit.Test

class GpsFilterTest {

    @Test
    fun acceptsFirstValidFix() {
        val fix = RawGpsFix(39.9042, 116.4074, 45.0, 8f, 1.2f, 90f, 1_000_000L, "gps")
        val decision = GpsFilter.evaluate(null, fix, TrackingProfile.BALANCED)
        assertTrue(decision is FilterDecision.Accept)
    }

    @Test
    fun rejectsPoorAccuracy() {
        val fix = RawGpsFix(39.9042, 116.4074, 45.0, 45f, 0f, 0f, 1_000_000L, "gps")
        val decision = GpsFilter.evaluate(null, fix, TrackingProfile.BALANCED)
        assertTrue(decision is FilterDecision.Reject)
    }

    @Test
    fun rejectsIndoorMovementUnder15Meters() {
        val prev = RawGpsFix(39.904200, 116.407400, 45.0, 8f, 0f, 0f, 1_000_000L, "gps")
        // ~11 meters away (walking inside room) -> must be rejected under 15m BALANCED threshold
        val next = RawGpsFix(39.904300, 116.407400, 45.0, 8f, 0.5f, 0f, 1_008_000L, "gps")
        val decision = GpsFilter.evaluate(prev, next, TrackingProfile.BALANCED)
        assertTrue(decision is FilterDecision.Reject)
    }

    @Test
    fun rejectsSingleIndoorGlitchSpikeWithTwoStepConfirmation() {
        val engine = GpsAntiDriftEngine()
        val base = 1_000_000L
        // Initial room anchor
        assertTrue(
            engine.process(
                RawGpsFix(39.904200, 116.407400, 45.0, 10f, 0f, 0f, base, "gps"),
                TrackingProfile.BALANCED
            ) is FilterDecision.Accept
        )
        // Random single glitch 22m north while sitting in room -> held for confirmation, NOT recorded!
        assertTrue(
            engine.process(
                RawGpsFix(39.904400, 116.407400, 45.0, 12f, 0f, 0f, base + 5_000L, "gps"),
                TrackingProfile.BALANCED
            ) is FilterDecision.Reject
        )
        // Next fix bounces back to room (3m from anchor) -> clears pending spike, still NOT recorded!
        assertTrue(
            engine.process(
                RawGpsFix(39.904220, 116.407410, 45.0, 10f, 0f, 0f, base + 10_000L, "gps"),
                TrackingProfile.BALANCED
            ) is FilterDecision.Reject
        )
        // Network provider indoor bounce 40m away -> rejected!
        assertTrue(
            engine.process(
                RawGpsFix(39.904560, 116.407400, 45.0, 22f, 0f, 0f, base + 15_000L, "network"),
                TrackingProfile.BALANCED
            ) is FilterDecision.Reject
        )
    }

    @Test
    fun acceptsRealOutdoorDepartureOver15Meters() {
        val engine = GpsAntiDriftEngine()
        val base = 1_000_000L
        // Start anchor
        assertTrue(
            engine.process(
                RawGpsFix(39.904200, 116.407400, 45.0, 6f, 0f, 0f, base, "gps"),
                TrackingProfile.BALANCED
            ) is FilterDecision.Accept
        )
        // Step 1: 18m north (low speed -> pending confirmation)
        assertTrue(
            engine.process(
                RawGpsFix(39.904365, 116.407400, 45.0, 6f, 1.0f, 0f, base + 10_000L, "gps"),
                TrackingProfile.BALANCED
            ) is FilterDecision.Reject
        )
        // Step 2: 34m north (confirmed real movement!) -> accepted!
        val accepted = engine.process(
            RawGpsFix(39.904510, 116.407400, 45.0, 6f, 1.3f, 0f, base + 20_000L, "gps"),
            TrackingProfile.BALANCED
        )
        assertTrue(accepted is FilterDecision.Accept)
        val dist = (accepted as FilterDecision.Accept).segmentDistanceMeters
        assertTrue(dist >= 15.0)
    }

    @Test
    fun rejectsTeleportSpike() {
        val prev = RawGpsFix(39.904200, 116.407400, 45.0, 6f, 1.0f, 0f, 1_000_000L, "gps")
        // 11 km jump in 2 seconds -> impossible
        val next = RawGpsFix(40.004200, 116.407400, 45.0, 10f, 0f, 0f, 1_002_000L, "gps")
        val decision = GpsFilter.evaluate(prev, next, TrackingProfile.BALANCED)
        assertTrue(decision is FilterDecision.Reject)
    }
}
