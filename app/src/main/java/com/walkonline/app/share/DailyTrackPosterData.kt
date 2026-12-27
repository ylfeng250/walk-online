package com.walkonline.app.share

import com.walkonline.app.data.TrackPointEntity
import com.walkonline.app.geo.ColoredSegment
import com.walkonline.app.geo.CoordinateTransform
import com.walkonline.app.geo.DetectedStayPoint
import com.walkonline.app.geo.FootprintAnalytics
import com.walkonline.app.geo.GpsFilter
import com.walkonline.app.geo.SpeedBand
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.tan

enum class PosterTheme(val displayName: String) {
    DARK("夜幕流光"),
    LIGHT("素雅卡片")
}

data class SpeedBandShare(
    val band: SpeedBand,
    val distanceMeters: Double,
    val fraction: Float,
    val percentInt: Int
)

data class DailyPosterModel(
    val dateKey: String,
    val dayText: String,
    val yearMonthEn: String,
    val yearMonthNumeric: String,
    val weekdayZh: String,
    val weekdayShortZh: String,
    val totalDistanceMeters: Double,
    val totalDurationMs: Long,
    val exploredAreaKm2: Double,
    val sessionCount: Int,
    val timeRangeText: String,
    val speedBandShares: List<SpeedBandShare>,
    val segments: List<ColoredSegment>,
    val startPoint: TrackPointEntity,
    val endPoint: TrackPointEntity,
    val stayPoints: List<DetectedStayPoint>,
    val allPoints: List<TrackPointEntity>
)

/**
 * Web Mercator viewport in normalized [0.0, 1.0] world coordinates mapped onto a pixel stage.
 */
data class PosterViewport(
    val minX: Double,
    val maxX: Double,
    val minY: Double,
    val maxY: Double,
    val stageWidthPx: Float,
    val stageHeightPx: Float,
    val centerLat: Double,
    val metersPerPixel: Double,
    val suggestedTileZoom: Int
)

data class ScaleBarSpec(
    val label: String,
    val pixelWidth: Float
)

data class StagePoint(
    val x: Float,
    val y: Float
)

/**
 * Pure Kotlin model builder, Web Mercator projection & scale-bar math for daily track posters.
 * Kept Android-free so every calculation is deterministically unit tested on the JVM.
 */
object DailyPosterMath {

    private const val EARTH_CIRCUMFERENCE_METERS = 40_075_016.686
    private const val MAX_MERCATOR_LAT = 85.05112878
    private const val MIN_SPAN_METERS = 320.0

    private val MONTH_ABBR = arrayOf(
        "JAN", "FEB", "MAR", "APR", "MAY", "JUN",
        "JUL", "AUG", "SEP", "OCT", "NOV", "DEC"
    )

    private val NICE_SCALE_METERS = doubleArrayOf(
        20.0, 50.0, 100.0, 200.0, 500.0,
        1_000.0, 2_000.0, 5_000.0, 10_000.0, 20_000.0,
        50_000.0, 100_000.0, 200_000.0, 500_000.0, 1_000_000.0
    )

    fun buildModel(
        dateKey: String,
        points: List<TrackPointEntity>,
        zoneId: ZoneId = ZoneId.systemDefault()
    ): DailyPosterModel? {
        if (points.isEmpty()) return null

        val sortedAll = points.sortedBy { it.timestamp }
        val bySession = sortedAll.groupBy { it.sessionId }

        var totalDistance = 0.0
        var totalDuration = 0L
        val bandDistances = SpeedBand.entries.associateWith { 0.0 }.toMutableMap()
        val allSegments = mutableListOf<ColoredSegment>()

        val orderedSessions = bySession.values.sortedBy { it.first().timestamp }
        for (sessionPts in orderedSessions) {
            if (sessionPts.size >= 2) {
                totalDuration += (sessionPts.last().timestamp - sessionPts.first().timestamp)
                    .coerceAtLeast(0L)
                for (i in 1 until sessionPts.size) {
                    val prev = sessionPts[i - 1]
                    val curr = sessionPts[i]
                    val dist = CoordinateTransform.distanceMeters(
                        prev.latitude, prev.longitude, curr.latitude, curr.longitude
                    )
                    val speedMps = GpsFilter.segmentSpeedMps(
                        dist,
                        curr.timestamp - prev.timestamp,
                        curr.speed
                    )
                    val band = SpeedBand.fromSpeedMps(speedMps)
                    totalDistance += dist
                    bandDistances[band] = (bandDistances[band] ?: 0.0) + dist
                }
                val simplified = FootprintAnalytics.simplifyPoints(
                    sessionPts,
                    maxOutputPoints = 1_500,
                    toleranceDegrees = 0.00004
                )
                allSegments.addAll(FootprintAnalytics.segmentBySpeedBand(simplified))
            }
        }

        val shares = computeSpeedBandShares(bandDistances, totalDistance)
        val exploredAreaKm2 = FootprintAnalytics.calculateExploredAreaKm2(sortedAll)
        val stayPoints = FootprintAnalytics.detectStayPoints(sortedAll)

        val date = runCatching { LocalDate.parse(dateKey) }.getOrElse {
            Instant.ofEpochMilli(sortedAll.first().timestamp).atZone(zoneId).toLocalDate()
        }
        val dayText = String.format(Locale.US, "%02d", date.dayOfMonth)
        val yearMonthEn = "${date.year} · ${MONTH_ABBR[(date.monthValue - 1).coerceIn(0, 11)]}"
        val yearMonthNumeric = String.format(Locale.US, "%d.%02d", date.year, date.monthValue)
        val (weekdayZh, weekdayShortZh) = weekdayLabels(date.dayOfWeek)

        val timeFormatter = DateTimeFormatter.ofPattern("HH:mm").withZone(zoneId)
        val startClock = timeFormatter.format(Instant.ofEpochMilli(sortedAll.first().timestamp))
        val endClock = timeFormatter.format(Instant.ofEpochMilli(sortedAll.last().timestamp))
        val timeRangeText = if (startClock == endClock) startClock else "$startClock – $endClock"

        return DailyPosterModel(
            dateKey = dateKey,
            dayText = dayText,
            yearMonthEn = yearMonthEn,
            yearMonthNumeric = yearMonthNumeric,
            weekdayZh = weekdayZh,
            weekdayShortZh = weekdayShortZh,
            totalDistanceMeters = totalDistance,
            totalDurationMs = totalDuration,
            exploredAreaKm2 = exploredAreaKm2,
            sessionCount = orderedSessions.size,
            timeRangeText = timeRangeText,
            speedBandShares = shares,
            segments = allSegments,
            startPoint = sortedAll.first(),
            endPoint = sortedAll.last(),
            stayPoints = stayPoints,
            allPoints = sortedAll
        )
    }

    internal fun computeSpeedBandShares(
        bandDistances: Map<SpeedBand, Double>,
        totalDistance: Double
    ): List<SpeedBandShare> {
        if (totalDistance <= 0.0) return emptyList()
        val active = SpeedBand.entries
            .map { band -> band to (bandDistances[band] ?: 0.0) }
            .filter { it.second > 0.0 }
        if (active.isEmpty()) return emptyList()

        // Largest-remainder rounding so displayed integer percentages always sum to 100%
        val rawPercents = active.map { (_, dist) -> (dist / totalDistance) * 100.0 }
        val floors = rawPercents.map { floor(it).toInt() }.toMutableList()
        var remainder = (100 - floors.sum()).coerceAtLeast(0)
        val orderByFrac = rawPercents.indices.sortedByDescending { rawPercents[it] - floors[it] }
        var idx = 0
        while (remainder > 0 && idx < orderByFrac.size) {
            floors[orderByFrac[idx]] += 1
            remainder--
            idx++
        }

        return active.mapIndexed { i, (band, dist) ->
            SpeedBandShare(
                band = band,
                distanceMeters = dist,
                fraction = (dist / totalDistance).toFloat().coerceIn(0f, 1f),
                percentInt = floors[i]
            )
        }
    }

    private fun weekdayLabels(dayOfWeek: DayOfWeek): Pair<String, String> = when (dayOfWeek) {
        DayOfWeek.MONDAY -> "星期一" to "周一"
        DayOfWeek.TUESDAY -> "星期二" to "周二"
        DayOfWeek.WEDNESDAY -> "星期三" to "周三"
        DayOfWeek.THURSDAY -> "星期四" to "周四"
        DayOfWeek.FRIDAY -> "星期五" to "周五"
        DayOfWeek.SATURDAY -> "星期六" to "周六"
        DayOfWeek.SUNDAY -> "星期日" to "周日"
    }

    /** Normalized Web Mercator X in [0.0, 1.0]. */
    fun lngToMercatorX(lng: Double): Double = (lng + 180.0) / 360.0

    /** Normalized Web Mercator Y in [0.0, 1.0] (0 at north pole, 1 at south pole). */
    fun latToMercatorY(lat: Double): Double {
        val clamped = lat.coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
        val rad = Math.toRadians(clamped)
        return (1.0 - ln(tan(rad) + 1.0 / cos(rad)) / PI) / 2.0
    }

    /**
     * Computes an aspect-preserving Mercator viewport with generous asymmetric padding
     * so the route never collides with the top date badge or bottom scale/legend bar.
     */
    fun computeViewport(
        latLngs: List<Pair<Double, Double>>,
        stageWidthPx: Float,
        stageHeightPx: Float,
        padLeftFrac: Float = 0.12f,
        padRightFrac: Float = 0.12f,
        padTopFrac: Float = 0.21f,
        padBottomFrac: Float = 0.16f
    ): PosterViewport {
        require(latLngs.isNotEmpty()) { "latLngs must not be empty" }
        require(stageWidthPx > 0f && stageHeightPx > 0f) { "Stage dimensions must be positive" }

        var rawMinX = Double.POSITIVE_INFINITY
        var rawMaxX = Double.NEGATIVE_INFINITY
        var rawMinY = Double.POSITIVE_INFINITY
        var rawMaxY = Double.NEGATIVE_INFINITY
        var latSum = 0.0

        for ((lat, lng) in latLngs) {
            val mx = lngToMercatorX(lng)
            val my = latToMercatorY(lat)
            if (mx < rawMinX) rawMinX = mx
            if (mx > rawMaxX) rawMaxX = mx
            if (my < rawMinY) rawMinY = my
            if (my > rawMaxY) rawMaxY = my
            latSum += lat
        }

        val centerLat = (latSum / latLngs.size).coerceIn(-MAX_MERCATOR_LAT, MAX_MERCATOR_LAT)
        val metersPerWorldUnit = EARTH_CIRCUMFERENCE_METERS * cos(Math.toRadians(centerLat)).coerceAtLeast(0.1)
        val minWorldSpan = MIN_SPAN_METERS / metersPerWorldUnit

        var spanX = max(rawMaxX - rawMinX, minWorldSpan)
        var spanY = max(rawMaxY - rawMinY, minWorldSpan)

        val usableWFrac = (1f - padLeftFrac - padRightFrac).coerceAtLeast(0.2f).toDouble()
        val usableHFrac = (1f - padTopFrac - padBottomFrac).coerceAtLeast(0.2f).toDouble()

        val usableWPx = stageWidthPx * usableWFrac
        val usableHPx = stageHeightPx * usableHFrac

        // Fit both dimensions into the usable inner rectangle while preserving 1:1 Mercator aspect
        val worldPerPx = max(spanX / usableWPx, spanY / usableHPx)

        val totalWorldW = worldPerPx * stageWidthPx
        val totalWorldH = worldPerPx * stageHeightPx

        val centerX = (rawMinX + rawMaxX) / 2.0
        val centerY = (rawMinY + rawMaxY) / 2.0

        // Place track center at the center of the usable (unpadded) box
        val usableCenterXFrac = padLeftFrac + usableWFrac / 2.0
        val usableCenterYFrac = padTopFrac + usableHFrac / 2.0

        val minX = centerX - totalWorldW * usableCenterXFrac
        val maxX = minX + totalWorldW
        val minY = centerY - totalWorldH * usableCenterYFrac
        val maxY = minY + totalWorldH

        val metersPerPixel = worldPerPx * metersPerWorldUnit

        // Pick a tile zoom where each 256px tile is close to 1:1..1.5x density (capped to <= ~16 tiles)
        val idealTilesAcross = stageWidthPx / 256.0
        val rawZoom = ln(idealTilesAcross / totalWorldW) / ln(2.0)
        val suggestedZoom = floor(rawZoom).toInt().coerceIn(3, 17)

        return PosterViewport(
            minX = minX,
            maxX = maxX,
            minY = minY,
            maxY = maxY,
            stageWidthPx = stageWidthPx,
            stageHeightPx = stageHeightPx,
            centerLat = centerLat,
            metersPerPixel = metersPerPixel,
            suggestedTileZoom = suggestedZoom
        )
    }

    fun projectToStage(lat: Double, lng: Double, viewport: PosterViewport): StagePoint {
        val mx = lngToMercatorX(lng)
        val my = latToMercatorY(lat)
        val x = ((mx - viewport.minX) / (viewport.maxX - viewport.minX) * viewport.stageWidthPx).toFloat()
        val y = ((my - viewport.minY) / (viewport.maxY - viewport.minY) * viewport.stageHeightPx).toFloat()
        return StagePoint(x, y)
    }

    fun computeScaleBar(metersPerPixel: Double, targetWidthPx: Float): ScaleBarSpec {
        if (metersPerPixel <= 0.0 || targetWidthPx <= 0f) {
            return ScaleBarSpec("100 m", targetWidthPx.coerceAtLeast(60f))
        }
        val targetMeters = metersPerPixel * targetWidthPx
        var bestMeters = NICE_SCALE_METERS.first()
        var bestErr = Double.POSITIVE_INFINITY
        for (candidate in NICE_SCALE_METERS) {
            val px = candidate / metersPerPixel
            if (px < targetWidthPx * 0.45 || px > targetWidthPx * 1.75) continue
            val err = abs(px - targetWidthPx)
            if (err < bestErr) {
                bestErr = err
                bestMeters = candidate
            }
        }
        if (bestErr.isInfinite()) {
            bestMeters = NICE_SCALE_METERS.minByOrNull { abs(it - targetMeters) } ?: 1_000.0
        }
        val widthPx = (bestMeters / metersPerPixel).toFloat()
            .coerceIn(targetWidthPx * 0.4f, targetWidthPx * 1.9f)
        val label = formatScaleLabel(bestMeters)
        return ScaleBarSpec(label = label, pixelWidth = widthPx)
    }

    fun formatScaleLabel(meters: Double): String {
        return if (meters >= 1_000.0) {
            val km = meters / 1_000.0
            if (km >= 10.0 || km == floor(km)) {
                String.format(Locale.US, "%.0f km", km)
            } else {
                String.format(Locale.US, "%.1f km", km)
            }
        } else {
            String.format(Locale.US, "%.0f m", meters)
        }
    }

    fun tileCountForZoom(viewport: PosterViewport, zoom: Int): Int {
        val n = 2.0.pow(zoom.toDouble())
        val minTx = floor(viewport.minX * n).toInt()
        val maxTx = floor(viewport.maxX * n).toInt()
        val minTy = floor(viewport.minY * n).toInt()
        val maxTy = floor(viewport.maxY * n).toInt()
        return (maxTx - minTx + 1).coerceAtLeast(1) * (maxTy - minTy + 1).coerceAtLeast(1)
    }
}
