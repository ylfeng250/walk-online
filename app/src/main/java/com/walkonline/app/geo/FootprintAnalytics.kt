package com.walkonline.app.geo

import com.walkonline.app.data.TrackPointEntity
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.hypot

/**
 * Pure speed ranges. Deliberately not mapped to a means of transport: city driving,
 * cycling and a metro between stations all overlap in speed.
 */
enum class SpeedBand(
    val displayName: String,
    val shortLabel: String,
    val colorHex: Int
) {
    UNDER_10("< 10 km/h", "<10", 0xFF10B981.toInt()),
    FROM_10_TO_35("10–35 km/h", "10–35", 0xFF0284C7.toInt()),
    FROM_35_TO_120("35–120 km/h", "35–120", 0xFFF59E0B.toInt()),
    OVER_120("> 120 km/h", ">120", 0xFFA855F7.toInt());

    companion object {
        fun fromSpeedMps(speedMps: Float): SpeedBand {
            val kmh = speedMps * 3.6f
            return when {
                kmh < 10f -> UNDER_10
                kmh < 35f -> FROM_10_TO_35
                kmh < 120f -> FROM_35_TO_120
                else -> OVER_120
            }
        }
    }
}

data class ColoredSegment(
    val band: SpeedBand,
    val points: List<TrackPointEntity>
)

data class DetectedStayPoint(
    val latitude: Double,
    val longitude: Double,
    val startTime: Long,
    val endTime: Long,
    val durationMs: Long,
    val pointCount: Int
)

data class LifeStats(
    val totalDays: Int = 0,
    val totalSessions: Int = 0,
    val totalPoints: Int = 0,
    val totalDistanceMeters: Double = 0.0,
    val totalDurationMs: Long = 0L,
    val exploredAreaKm2: Double = 0.0,
    val earthEquatorPercent: Double = 0.0,
    val distanceBySpeedBand: Map<SpeedBand, Double> = emptyMap(),
    val monthlyDistancesKm: List<Pair<String, Double>> = emptyList()
)

/**
 * Core "人生足迹" spatial & behavioral analytics engine.
 * Pure Kotlin for deterministic unit testing and fast on-device execution.
 */
object FootprintAnalytics {

    private const val EARTH_EQUATOR_METERS = 40_075_017.0

    /**
     * Estimates unique explored surface area in km^2 using ~100m x 100m spatial grid cells
     * (0.01 km^2 per unique visited cell).
     */
    fun calculateExploredAreaKm2(points: List<TrackPointEntity>): Double {
        if (points.isEmpty()) return 0.0
        val visitedCells = HashSet<Long>(points.size)
        // 1 deg lat ~= 111,195m -> 0.0009 deg ~= 100m
        val cellStepLat = 0.0009
        for (p in points) {
            val latIdx = floor(p.latitude / cellStepLat).toLong()
            val latCenter = (latIdx + 0.5) * cellStepLat
            val cosLat = cos(Math.toRadians(latCenter)).coerceAtLeast(0.1)
            val cellStepLng = cellStepLat / cosLat
            val lngIdx = floor(p.longitude / cellStepLng).toLong()
            val key = (latIdx shl 32) xor (lngIdx and 0xFFFFFFFFL)
            visitedCells.add(key)
        }
        return visitedCells.size * 0.01
    }

    /**
     * Splits a single session's points into contiguous speed-colored segments.
     */
    fun segmentBySpeedBand(sessionPoints: List<TrackPointEntity>): List<ColoredSegment> {
        if (sessionPoints.size < 2) return emptyList()
        val result = mutableListOf<ColoredSegment>()
        var currentBand: SpeedBand? = null
        var currentPoints = mutableListOf<TrackPointEntity>()

        for (i in 1 until sessionPoints.size) {
            val prev = sessionPoints[i - 1]
            val curr = sessionPoints[i]
            val dist = CoordinateTransform.distanceMeters(
                prev.latitude, prev.longitude, curr.latitude, curr.longitude
            )
            val speedMps = GpsFilter.segmentSpeedMps(dist, curr.timestamp - prev.timestamp, curr.speed)
            val band = SpeedBand.fromSpeedMps(speedMps)

            if (currentBand == null) {
                currentBand = band
                currentPoints = mutableListOf(prev, curr)
            } else if (currentBand == band) {
                currentPoints.add(curr)
            } else {
                result.add(ColoredSegment(currentBand, currentPoints))
                currentBand = band
                // Share connecting vertex so there is zero visual gap between color segments
                currentPoints = mutableListOf(prev, curr)
            }
        }
        if (currentBand != null && currentPoints.size >= 2) {
            result.add(ColoredSegment(currentBand, currentPoints))
        }
        return result
    }

    /**
     * Douglas-Peucker trajectory simplification so rendering multi-year ("一生") tracks
     * stays smooth even with hundreds of thousands of points.
     */
    fun simplifyPoints(
        points: List<TrackPointEntity>,
        maxOutputPoints: Int = 6_000,
        toleranceDegrees: Double = 0.00012
    ): List<TrackPointEntity> {
        if (points.size <= maxOutputPoints) return points
        var tol = toleranceDegrees
        var simplified = douglasPeucker(points, tol)
        var guard = 0
        while (simplified.size > maxOutputPoints && guard < 6) {
            tol *= 2.0
            simplified = douglasPeucker(simplified, tol)
            guard++
        }
        return simplified
    }

    private fun douglasPeucker(
        points: List<TrackPointEntity>,
        epsilon: Double
    ): List<TrackPointEntity> {
        if (points.size <= 2) return points
        val keep = BooleanArray(points.size)
        keep[0] = true
        keep[points.lastIndex] = true

        val stack = ArrayDeque<Pair<Int, Int>>()
        stack.addLast(0 to points.lastIndex)

        while (stack.isNotEmpty()) {
            val (start, end) = stack.removeLast()
            var maxDist = 0.0
            var index = start
            val a = points[start]
            val b = points[end]
            for (i in (start + 1) until end) {
                val d = perpendicularDistance(points[i], a, b)
                if (d > maxDist) {
                    maxDist = d
                    index = i
                }
            }
            if (maxDist > epsilon && index != start && index != end) {
                keep[index] = true
                stack.addLast(start to index)
                stack.addLast(index to end)
            }
        }

        val out = ArrayList<TrackPointEntity>(points.size / 2)
        for (i in points.indices) {
            if (keep[i]) out.add(points[i])
        }
        return out
    }

    private fun perpendicularDistance(
        p: TrackPointEntity,
        a: TrackPointEntity,
        b: TrackPointEntity
    ): Double {
        val dx = b.longitude - a.longitude
        val dy = b.latitude - a.latitude
        if (dx == 0.0 && dy == 0.0) {
            return hypot(p.longitude - a.longitude, p.latitude - a.latitude)
        }
        val num = kotlin.math.abs(dy * p.longitude - dx * p.latitude + b.longitude * a.latitude - b.latitude * a.longitude)
        return num / hypot(dx, dy)
    }

    /**
     * Automatically detects stay points (dwell locations) where the user remained within
     * [radiusMeters] for at least [minDurationMs] (default 8 minutes / 120m).
     */
    fun detectStayPoints(
        points: List<TrackPointEntity>,
        radiusMeters: Double = 120.0,
        minDurationMs: Long = 8 * 60 * 1000L
    ): List<DetectedStayPoint> {
        if (points.size < 2) return emptyList()
        val sorted = points.sortedBy { it.timestamp }
        val result = mutableListOf<DetectedStayPoint>()
        var i = 0
        while (i < sorted.size) {
            var j = i + 1
            while (j < sorted.size) {
                val dist = CoordinateTransform.distanceMeters(
                    sorted[i].latitude, sorted[i].longitude,
                    sorted[j].latitude, sorted[j].longitude
                )
                if (dist > radiusMeters) {
                    break
                }
                j++
            }
            val endIdx = (j - 1).coerceAtLeast(i)
            val duration = sorted[endIdx].timestamp - sorted[i].timestamp
            if (duration >= minDurationMs && endIdx > i) {
                var latSum = 0.0
                var lngSum = 0.0
                val count = endIdx - i + 1
                for (k in i..endIdx) {
                    latSum += sorted[k].latitude
                    lngSum += sorted[k].longitude
                }
                result.add(
                    DetectedStayPoint(
                        latitude = latSum / count,
                        longitude = lngSum / count,
                        startTime = sorted[i].timestamp,
                        endTime = sorted[endIdx].timestamp,
                        durationMs = duration,
                        pointCount = count
                    )
                )
                i = j
            } else {
                i++
            }
        }
        return result
    }

    /**
     * Computes full "人生足迹" statistics across all recorded points.
     */
    fun computeLifeStats(
        allPoints: List<TrackPointEntity>,
        totalDays: Int,
        totalSessions: Int,
        totalSessionDurationMs: Long
    ): LifeStats {
        if (allPoints.isEmpty()) {
            return LifeStats(
                totalDays = totalDays,
                totalSessions = totalSessions,
                totalDurationMs = totalSessionDurationMs
            )
        }

        val bandDistances = SpeedBand.entries.associateWith { 0.0 }.toMutableMap()
        val monthDistances = LinkedHashMap<String, Double>()
        var totalDistance = 0.0

        val bySession = allPoints.groupBy { it.sessionId }
        for (sessionPts in bySession.values) {
            for (i in 1 until sessionPts.size) {
                val prev = sessionPts[i - 1]
                val curr = sessionPts[i]
                val dist = CoordinateTransform.distanceMeters(
                    prev.latitude, prev.longitude, curr.latitude, curr.longitude
                )
                val speedMps = GpsFilter.segmentSpeedMps(dist, curr.timestamp - prev.timestamp, curr.speed)
                val band = SpeedBand.fromSpeedMps(speedMps)

                totalDistance += dist
                bandDistances[band] = (bandDistances[band] ?: 0.0) + dist

                val monthKey = curr.dateKey.take(7) // yyyy-MM
                monthDistances[monthKey] = (monthDistances[monthKey] ?: 0.0) + (dist / 1000.0)
            }
        }

        val exploredKm2 = calculateExploredAreaKm2(allPoints)
        val equatorPct = (totalDistance / EARTH_EQUATOR_METERS) * 100.0
        val sortedMonths = monthDistances.entries
            .sortedBy { it.key }
            .takeLast(6)
            .map { it.key to it.value }

        return LifeStats(
            totalDays = totalDays,
            totalSessions = totalSessions,
            totalPoints = allPoints.size,
            totalDistanceMeters = totalDistance,
            totalDurationMs = totalSessionDurationMs,
            exploredAreaKm2 = exploredKm2,
            earthEquatorPercent = equatorPct,
            distanceBySpeedBand = bandDistances,
            monthlyDistancesKm = sortedMonths
        )
    }
}
