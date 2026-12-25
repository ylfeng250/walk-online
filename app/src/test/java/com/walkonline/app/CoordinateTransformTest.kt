package com.walkonline.app

import com.walkonline.app.geo.CoordinateTransform
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CoordinateTransformTest {

    @Test
    fun chinaCoordinatesShiftToGcj02() {
        // Beijing Tiananmen WGS-84
        val wgsLat = 39.908722
        val wgsLng = 116.397499
        assertFalse(CoordinateTransform.isOutOfChina(wgsLat, wgsLng))

        val gcj = CoordinateTransform.wgs84ToGcj02(wgsLat, wgsLng)
        // Standard offset in Beijing is roughly +0.0014 lat, +0.0062 lng
        assertTrue(gcj.latitude > wgsLat)
        assertTrue(gcj.longitude > wgsLng)
        assertEquals(39.9101, gcj.latitude, 0.001)
        assertEquals(116.4037, gcj.longitude, 0.001)
    }

    @Test
    fun overseasCoordinatesRemainUnchanged() {
        // San Francisco
        val sfLat = 37.7749
        val sfLng = -122.4194
        assertTrue(CoordinateTransform.isOutOfChina(sfLat, sfLng))

        val result = CoordinateTransform.wgs84ToGcj02(sfLat, sfLng)
        assertEquals(sfLat, result.latitude, 1e-9)
        assertEquals(sfLng, result.longitude, 1e-9)
    }

    @Test
    fun haversineDistanceAccurate() {
        // 1 degree latitude ~= 111.195 km
        val dist = CoordinateTransform.distanceMeters(39.0, 116.0, 40.0, 116.0)
        assertEquals(111195.0, dist, 100.0)
    }
}
