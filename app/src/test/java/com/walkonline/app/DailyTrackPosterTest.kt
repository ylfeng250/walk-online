package com.walkonline.app

import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.geo.SpeedBand
import com.walkonline.app.share.DailyPosterMath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.ZoneId
import java.time.ZonedDateTime

class DailyTrackPosterTest {

    private val shanghai = ZoneId.of("Asia/Shanghai")

    @Test
    fun `empty points return null model`() {
        assertNull(DailyPosterMath.buildModel("2026-12-27", emptyList(), shanghai))
    }

    @Test
    fun `multi-session day computes distance duration speed shares and date labels`() {
        val t0 = ZonedDateTime.of(2026, 12, 27, 8, 16, 0, 0, shanghai).toInstant().toEpochMilli()
        // Session 1: slow walk (~5.4 km/h, 1.5 m/s) over 200 seconds
        val s1 = listOf(
            TrackPointEntity(1, 10L, "2026-12-27", 39.9000, 116.4000, speed = 1.5f, timestamp = t0),
            TrackPointEntity(2, 10L, "2026-12-27", 39.9014, 116.4000, speed = 1.5f, timestamp = t0 + 100_000L),
            TrackPointEntity(3, 10L, "2026-12-27", 39.9028, 116.4000, speed = 1.5f, timestamp = t0 + 200_000L)
        )
        // Session 2 later in the evening: faster (~54 km/h, 15 m/s) over 100 seconds
        val t1 = ZonedDateTime.of(2026, 12, 27, 19, 40, 0, 0, shanghai).toInstant().toEpochMilli()
        val s2 = listOf(
            TrackPointEntity(4, 20L, "2026-12-27", 39.9200, 116.4100, speed = 15.0f, timestamp = t1),
            TrackPointEntity(5, 20L, "2026-12-27", 39.9335, 116.4100, speed = 15.0f, timestamp = t1 + 100_000L)
        )

        val model = DailyPosterMath.buildModel("2026-12-27", s1 + s2, shanghai)
        assertNotNull(model)
        model!!

        assertEquals("27", model.dayText)
        assertEquals("2026 · DEC", model.yearMonthEn)
        assertEquals("2026.12", model.yearMonthNumeric)
        assertEquals("星期日", model.weekdayZh)
        assertEquals("周日", model.weekdayShortZh)
        assertEquals(2, model.sessionCount)
        assertEquals("08:16 – 19:41", model.timeRangeText)
        assertEquals(300_000L, model.totalDurationMs)
        // Sessions must NOT connect across the ~2 km gap between session 1 end and session 2 start
        assertTrue("Expected ~1.8 km total, got ${model.totalDistanceMeters}", model.totalDistanceMeters in 1_600.0..2_000.0)
        assertTrue(model.exploredAreaKm2 > 0.0)
        // Percentages must sum cleanly to 100%
        assertEquals(100, model.speedBandShares.sumOf { it.percentInt })
        val bands = model.speedBandShares.map { it.band }.toSet()
        assertTrue(SpeedBand.UNDER_10 in bands)
        assertTrue(SpeedBand.FROM_35_TO_120 in bands)
    }

    @Test
    fun `viewport handles single point without NaN and keeps point inside padded box`() {
        val vp = DailyPosterMath.computeViewport(
            latLngs = listOf(39.9042 to 116.4074),
            stageWidthPx = 1080f,
            stageHeightPx = 876f
        )
        val p = DailyPosterMath.projectToStage(39.9042, 116.4074, vp)
        assertTrue(!p.x.isNaN() && !p.y.isNaN())
        assertTrue("Point x=${p.x} should be centered", p.x in 400f..680f)
        assertTrue("Point y=${p.y} should be inside padded area", p.y in 200f..700f)
        assertTrue(vp.metersPerPixel > 0.0)
        assertTrue(vp.suggestedTileZoom in 3..17)
    }

    @Test
    fun `viewport keeps all route points strictly inside padded stage bounds`() {
        val coords = listOf(
            39.88 to 116.32,
            39.91 to 116.38,
            39.96 to 116.46,
            39.90 to 116.49
        )
        val vp = DailyPosterMath.computeViewport(
            latLngs = coords,
            stageWidthPx = 1000f,
            stageHeightPx = 800f,
            padLeftFrac = 0.12f,
            padRightFrac = 0.12f,
            padTopFrac = 0.20f,
            padBottomFrac = 0.15f
        )
        for ((lat, lng) in coords) {
            val pt = DailyPosterMath.projectToStage(lat, lng, vp)
            assertTrue("x=${pt.x} out of left/right padding", pt.x in 119f..881f)
            assertTrue("y=${pt.y} out of top/bottom padding", pt.y in 159f..681f)
        }
    }

    @Test
    fun `scale bar picks clean cartographic labels across zoom levels`() {
        val cityScale = DailyPosterMath.computeScaleBar(metersPerPixel = 13.0, targetWidthPx = 150f)
        assertEquals("2 km", cityScale.label)
        assertTrue(cityScale.pixelWidth in 60f..285f)

        val walkScale = DailyPosterMath.computeScaleBar(metersPerPixel = 1.4, targetWidthPx = 150f)
        assertEquals("200 m", walkScale.label)
        assertTrue(walkScale.pixelWidth in 60f..285f)

        val highwayScale = DailyPosterMath.computeScaleBar(metersPerPixel = 320.0, targetWidthPx = 150f)
        assertEquals("50 km", highwayScale.label)
        assertTrue(highwayScale.pixelWidth in 60f..285f)
    }
}
