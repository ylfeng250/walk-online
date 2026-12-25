package com.walkonline.app

import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.data.TrackSessionEntity
import com.walkonline.app.geo.TrackBackupCodec
import com.walkonline.app.geo.TrackExporter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackBackupCodecTest {

    @Test
    fun roundTripsFullBackupJsonLosslessly() {
        val session = TrackSessionEntity(
            id = 10L,
            title = "2026-12-25 晨跑 \"公园\"",
            dateKey = "2026-12-25",
            startTime = 1_766_649_600_000L,
            endTime = 1_766_649_660_000L,
            isActive = false,
            totalDistanceMeters = 1280.45,
            activeDurationMs = 60_000L,
            pointCount = 2,
            maxSpeedMps = 4.5f
        )
        val points = listOf(
            TrackPointEntity(
                id = 1,
                sessionId = 10L,
                dateKey = "2026-12-25",
                latitude = 39.9065,
                longitude = 116.4040,
                altitude = 45.2,
                accuracy = 5.0f,
                speed = 1.4f,
                bearing = 90.0f,
                timestamp = 1_766_649_600_000L,
                provider = "gps"
            ),
            TrackPointEntity(
                id = 2,
                sessionId = 10L,
                dateKey = "2026-12-25",
                latitude = 39.9082,
                longitude = 116.4071,
                altitude = 46.5,
                accuracy = 6.5f,
                speed = 2.1f,
                bearing = 45.0f,
                timestamp = 1_766_649_660_000L,
                provider = "gps"
            )
        )

        val json = TrackBackupCodec.encodeBackupJson(listOf(session to points))
        val decoded = TrackBackupCodec.decodeImport(json)

        assertEquals(1, decoded.size)
        val restored = decoded.first()
        assertEquals(session.title, restored.title)
        assertEquals(session.dateKey, restored.dateKey)
        assertEquals(session.startTime, restored.startTime)
        assertEquals(session.endTime, restored.endTime)
        assertEquals(session.totalDistanceMeters, restored.totalDistanceMeters, 0.01)
        assertEquals(2, restored.points.size)
        assertEquals(39.9065, restored.points[0].latitude, 1e-6)
        assertEquals(116.4071, restored.points[1].longitude, 1e-6)
        assertEquals("gps", restored.points[0].provider)
    }

    @Test
    fun importsStandardGpxFile() {
        val points = listOf(
            TrackPointEntity(
                id = 1,
                sessionId = 1,
                dateKey = "2026-12-25",
                latitude = 39.9042,
                longitude = 116.4074,
                altitude = 45.0,
                timestamp = 1_766_649_600_000L
            ),
            TrackPointEntity(
                id = 2,
                sessionId = 1,
                dateKey = "2026-12-25",
                latitude = 39.9062,
                longitude = 116.4074,
                altitude = 46.0,
                timestamp = 1_766_649_660_000L
            )
        )
        val gpx = TrackExporter.toGpx("王府井步行", points)
        val decoded = TrackBackupCodec.decodeImport(gpx)

        assertEquals(1, decoded.size)
        assertEquals("王府井步行", decoded[0].title)
        assertEquals(2, decoded[0].points.size)
        assertTrue(decoded[0].totalDistanceMeters in 200.0..250.0)
    }
}
