package com.walkonline.app

import com.walkonline.app.geo.CoordinateTransform
import com.walkonline.app.geo.GpxCoordinateSystem
import com.walkonline.app.geo.GpxParser
import com.walkonline.app.geo.TrackBackupCodec
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

class GpxParserTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Test
    fun parsesGarminStyleFileWithNamespacesExtensionsAndMultipleTracks() {
        val gpx = """
            <?xml version="1.0" encoding="UTF-8"?>
            <gpx creator="Garmin Connect" version="1.1"
                 xmlns="http://www.topografix.com/GPX/1/1"
                 xmlns:ns3="http://www.garmin.com/xmlschemas/TrackPointExtension/v1">
              <metadata><name>周末骑行</name><time>2026-12-20T00:00:00Z</time></metadata>
              <trk>
                <name>上午骑行</name>
                <trkseg>
                  <trkpt lat="39.9000000" lon="116.4000000"><ele>50.2</ele><time>2026-12-20T01:00:00.000Z</time>
                    <extensions><ns3:TrackPointExtension><ns3:speed>6.5</ns3:speed></ns3:TrackPointExtension></extensions>
                  </trkpt>
                  <trkpt lat="39.9010000" lon="116.4000000"><ele>51.0</ele><time>2026-12-20T01:00:20.000Z</time>
                    <extensions><ns3:TrackPointExtension><ns3:speed>7.25</ns3:speed></ns3:TrackPointExtension></extensions>
                  </trkpt>
                </trkseg>
                <trkseg>
                  <trkpt lat="39.9020000" lon="116.4000000"><time>2026-12-20T01:00:40.000Z</time></trkpt>
                </trkseg>
              </trk>
              <trk>
                <trkseg>
                  <trkpt lat="39.9500000" lon="116.4500000"><time>2026-12-20T08:00:00Z</time></trkpt>
                  <trkpt lat="39.9510000" lon="116.4500000"><time>2026-12-20T08:01:00Z</time></trkpt>
                </trkseg>
              </trk>
            </gpx>
        """.trimIndent()

        val sessions = GpxParser.parse(gpx, "fallback", zone = shanghai)

        assertEquals(2, sessions.size)
        assertEquals("上午骑行", sessions[0].title)
        assertEquals("周末骑行 (2)", sessions[1].title)
        assertEquals(3, sessions[0].points.size)
        assertEquals(Instant.parse("2026-12-20T01:00:00Z").toEpochMilli(), sessions[0].startTime)
        assertEquals(50.2, sessions[0].points[0].altitude, 1e-6)
        assertEquals(7.25f, sessions[0].maxSpeedMps, 1e-4f)
        assertEquals("2026-12-20", sessions[0].dateKey)
        assertTrue(sessions[0].totalDistanceMeters in 210.0..235.0)
        assertEquals("gpx", sessions[0].points[0].provider)
    }

    @Test
    fun acceptsSingleQuotedAttributesOffsetTimesAndPrefixedTags() {
        val gpx = """
            <gpx:gpx xmlns:gpx="http://www.topografix.com/GPX/1/1" version="1.1">
              <gpx:trk><gpx:name>徒步</gpx:name><gpx:trkseg>
                <gpx:trkpt lat='30.2500' lon='120.1500'><gpx:time>2026-11-01T08:30:00+08:00</gpx:time></gpx:trkpt>
                <gpx:trkpt lat='30.2510' lon='120.1500'><gpx:time>2026-11-01T08:31:00+08:00</gpx:time></gpx:trkpt>
                <gpx:trkpt lat='30.2520' lon='120.1500'/>
              </gpx:trkseg></gpx:trk>
            </gpx:gpx>
        """.trimIndent()

        val session = GpxParser.parse(gpx, "fallback", zone = shanghai).single()

        assertEquals("徒步", session.title)
        // Self-closing point carries no timestamp and is dropped
        assertEquals(2, session.points.size)
        assertEquals(Instant.parse("2026-11-01T00:30:00Z").toEpochMilli(), session.startTime)
        assertEquals(60_000L, session.activeDurationMs)
    }

    @Test
    fun treatsTimesWithoutOffsetAsLocalTime() {
        val gpx = """
            <gpx version="1.0"><name>本地时间</name><trk><trkseg>
              <trkpt lat="31.2000" lon="121.4000"><time>2026-10-01 07:00:00</time></trkpt>
              <trkpt lat="31.2010" lon="121.4000"><time>2026-10-01T07:00:30</time></trkpt>
            </trkseg></trk></gpx>
        """.trimIndent()

        val session = GpxParser.parse(gpx, "fallback", zone = shanghai).single()

        assertEquals("本地时间", session.title)
        assertEquals(Instant.parse("2026-09-30T23:00:00Z").toEpochMilli(), session.startTime)
    }

    @Test
    fun rejectsPlannedRouteWithoutTimestamps() {
        val gpx = """
            <gpx version="1.1"><rte><name>规划路线</name>
              <rtept lat="39.90" lon="116.40"/><rtept lat="39.91" lon="116.41"/>
            </rte></gpx>
        """.trimIndent()
        try {
            GpxParser.parse(gpx, "fallback")
            fail("expected route without timestamps to be rejected")
        } catch (e: IllegalArgumentException) {
            assertTrue(e.message!!.contains("没有时间信息"))
        }
    }

    @Test
    fun convertsGcj02CoordinatesBackToWgs84() {
        val wgsLat = 39.9042
        val wgsLng = 116.4074
        val gcj = CoordinateTransform.wgs84ToGcj02(wgsLat, wgsLng)
        val gpx = """
            <gpx version="1.1"><trk><trkseg>
              <trkpt lat="${gcj.latitude}" lon="${gcj.longitude}"><time>2026-12-01T00:00:00Z</time></trkpt>
            </trkseg></trk></gpx>
        """.trimIndent()

        val point = GpxParser.parse(gpx, "f", GpxCoordinateSystem.GCJ02).single().points.single()
        val errorMeters = CoordinateTransform.distanceMeters(point.latitude, point.longitude, wgsLat, wgsLng)
        assertTrue("GCJ-02 inverse error ${errorMeters}m", errorMeters < 0.5)

        val untouched = GpxParser.parse(gpx, "f", GpxCoordinateSystem.WGS84).single().points.single()
        assertEquals(gcj.latitude, untouched.latitude, 1e-9)
    }

    @Test
    fun detectsGpxWithByteOrderMarkThroughGeneralImport() {
        val gpx = "\uFEFF<?xml version=\"1.0\"?><gpx version=\"1.1\"><trk><trkseg>" +
            "<trkpt lat=\"39.9\" lon=\"116.4\"><time>2026-12-01T00:00:00Z</time></trkpt>" +
            "</trkseg></trk></gpx>"

        assertTrue(TrackBackupCodec.looksLikeGpx(gpx))
        val sessions = TrackBackupCodec.decodeImport(gpx, fallbackTitle = "我的徒步")
        assertEquals("我的徒步", sessions.single().title)
    }
}
