package com.walkonline.app

import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.geo.TrackExporter
import org.junit.Assert.assertTrue
import org.junit.Test

class TrackExporterTest {

    @Test
    fun exportsValidGpxAndGeoJson() {
        val points = listOf(
            TrackPointEntity(
                id = 1,
                sessionId = 1,
                dateKey = "2026-12-25",
                latitude = 39.9042,
                longitude = 116.4074,
                altitude = 45.5,
                timestamp = 1_766_649_600_000L
            ),
            TrackPointEntity(
                id = 2,
                sessionId = 1,
                dateKey = "2026-12-25",
                latitude = 39.9052,
                longitude = 116.4084,
                altitude = 46.0,
                timestamp = 1_766_649_660_000L
            )
        )

        val gpx = TrackExporter.toGpx("晨跑 <测试>", points)
        assertTrue(gpx.contains("<gpx version=\"1.1\""))
        assertTrue(gpx.contains("晨跑 &lt;测试&gt;"))
        assertTrue(gpx.contains("lat=\"39.9042000\" lon=\"116.4074000\""))

        val geoJson = TrackExporter.toGeoJson("晨跑", points)
        assertTrue(geoJson.contains("\"type\": \"LineString\""))
        assertTrue(geoJson.contains("[116.4074000,39.9042000,45.5]"))
    }
}
