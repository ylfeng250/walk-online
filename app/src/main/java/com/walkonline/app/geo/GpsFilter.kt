package com.walkonline.app.geo

import kotlin.math.max

/**
 * Tracking accuracy & anti-drift profiles.
 * Default BALANCED profile requires >= 15m confirmed displacement so indoor jitter
 * and walking around a room are never recorded as false movement.
 */
enum class TrackingProfile(
    val displayName: String,
    val description: String,
    val minTimeMs: Long,
    val minDistanceMeters: Float,
    val maxAccuracyMeters: Float,
    val minMoveThresholdMeters: Double
) {
    HIGH_ACCURACY(
        displayName = "高精度步行",
        description = "每 3 秒 / 10 米采点，适合室外跑步与精细散步",
        minTimeMs = 3_000L,
        minDistanceMeters = 8f,
        maxAccuracyMeters = 25f,
        minMoveThresholdMeters = 10.0
    ),
    BALANCED(
        displayName = "日常均衡（推荐）",
        description = "移动超过 15 米才记录，强力过滤室内漂移，兼顾电量与精准",
        minTimeMs = 5_000L,
        minDistanceMeters = 10f,
        maxAccuracyMeters = 30f,
        minMoveThresholdMeters = 15.0
    ),
    BATTERY_SAVER(
        displayName = "省电全天",
        description = "移动超过 25 米才记录，适合 24 小时超低耗电后台常驻",
        minTimeMs = 15_000L,
        minDistanceMeters = 18f,
        maxAccuracyMeters = 35f,
        minMoveThresholdMeters = 25.0
    );

    companion object {
        fun fromName(name: String?): TrackingProfile {
            return entries.firstOrNull { it.name == name } ?: BALANCED
        }
    }
}

data class RawGpsFix(
    val latitude: Double,
    val longitude: Double,
    val altitude: Double,
    val accuracy: Float,
    val speed: Float,
    val bearing: Float,
    val timestamp: Long,
    val provider: String
)

sealed class FilterDecision {
    data class Accept(
        val segmentDistanceMeters: Double,
        val computedSpeedMps: Float,
        val smoothedFix: RawGpsFix
    ) : FilterDecision()

    data class Reject(val reason: String) : FilterDecision()
}

/**
 * Stateless single-step evaluator (kept for simple checks and unit tests).
 */
object GpsFilter {

    // 150 m/s ~= 540 km/h (allows high-speed rail / highway, rejects cell-tower glitches)
    internal const val MAX_PLAUSIBLE_SPEED_MPS = 150.0

    fun evaluate(
        previous: RawGpsFix?,
        candidate: RawGpsFix,
        profile: TrackingProfile
    ): FilterDecision {
        if (!candidate.latitude.isFinite() || !candidate.longitude.isFinite()) {
            return FilterDecision.Reject("invalid_coordinates")
        }
        if (candidate.latitude == 0.0 && candidate.longitude == 0.0) {
            return FilterDecision.Reject("null_island")
        }
        if (candidate.accuracy > 0f && candidate.accuracy > profile.maxAccuracyMeters) {
            return FilterDecision.Reject("poor_accuracy:${candidate.accuracy}")
        }

        if (previous == null) {
            return FilterDecision.Accept(
                segmentDistanceMeters = 0.0,
                computedSpeedMps = candidate.speed.coerceAtLeast(0f),
                smoothedFix = candidate
            )
        }

        val dtMs = candidate.timestamp - previous.timestamp
        if (dtMs <= 0L) {
            return FilterDecision.Reject("non_monotonic_timestamp")
        }

        val distance = CoordinateTransform.distanceMeters(
            previous.latitude, previous.longitude,
            candidate.latitude, candidate.longitude
        )

        // Accuracy-aware displacement gate: ignore movement smaller than profile threshold
        // OR smaller than the GPS uncertainty radius itself (prevents indoor spider-webs).
        val effectiveThreshold = max(
            profile.minMoveThresholdMeters,
            candidate.accuracy.toDouble() * 0.85
        )
        if (distance < effectiveThreshold) {
            return FilterDecision.Reject(
                "within_drift_radius:${"%.1f".format(distance)}m<${"%.1f".format(effectiveThreshold)}m"
            )
        }

        val dtSeconds = dtMs / 1000.0
        val derivedSpeed = if (dtSeconds > 0.0) distance / dtSeconds else 0.0
        if (distance > 50.0 && derivedSpeed > MAX_PLAUSIBLE_SPEED_MPS) {
            return FilterDecision.Reject("teleport_spike:${"%.1f".format(derivedSpeed)}m/s")
        }

        val finalSpeed = if (candidate.speed > 0f) candidate.speed else derivedSpeed.toFloat()
        return FilterDecision.Accept(
            segmentDistanceMeters = distance,
            computedSpeedMps = finalSpeed,
            smoothedFix = candidate
        )
    }
}

/**
 * Production anti-drift GPS tracker combining:
 * 1. Strict GPS accuracy gating + indoor network-provider bounce rejection
 * 2. Accuracy-aware minimum displacement (>= 15m in BALANCED mode)
 * 3. Two-step stationary departure confirmation (eliminates indoor single-fix spikes)
 * 4. Lightweight 1D Kalman coordinate smoothing during real movement
 */
class GpsAntiDriftEngine {

    private var lastAccepted: RawGpsFix? = null
    private var pendingDeparture: RawGpsFix? = null
    private var isMoving: Boolean = false

    // Lightweight 2D Kalman filter state (latitude / longitude variance in meters^2)
    private var kalmanLat: Double = 0.0
    private var kalmanLng: Double = 0.0
    private var kalmanVariance: Double = -1.0
    private var kalmanTimestampMs: Long = 0L

    fun reset(seedPoint: RawGpsFix? = null) {
        lastAccepted = seedPoint
        pendingDeparture = null
        isMoving = false
        if (seedPoint != null) {
            kalmanLat = seedPoint.latitude
            kalmanLng = seedPoint.longitude
            val acc = seedPoint.accuracy.coerceAtLeast(5f).toDouble()
            kalmanVariance = acc * acc
            kalmanTimestampMs = seedPoint.timestamp
        } else {
            kalmanVariance = -1.0
            kalmanTimestampMs = 0L
        }
    }

    fun process(raw: RawGpsFix, profile: TrackingProfile): FilterDecision {
        if (!raw.latitude.isFinite() || !raw.longitude.isFinite()) {
            return FilterDecision.Reject("invalid_coordinates")
        }
        if (raw.latitude == 0.0 && raw.longitude == 0.0) {
            return FilterDecision.Reject("null_island")
        }

        // Network/Wi-Fi fixes indoors jump 20-60m randomly; only allow network fixes
        // for the very first anchor (if decent accuracy <= 35m) or huge macro moves (> 120m).
        val isNetwork = raw.provider.equals("network", ignoreCase = true)
        val anchor = lastAccepted
        if (isNetwork) {
            if (raw.accuracy > 35f) {
                return FilterDecision.Reject("indoor_network_low_accuracy:${raw.accuracy}")
            }
            if (anchor != null) {
                val netDist = CoordinateTransform.distanceMeters(
                    anchor.latitude, anchor.longitude, raw.latitude, raw.longitude
                )
                if (netDist < 120.0) {
                    return FilterDecision.Reject("indoor_network_bounce:${"%.1f".format(netDist)}m")
                }
            }
        } else {
            // Strict satellite accuracy gate
            if (raw.accuracy > 0f && raw.accuracy > profile.maxAccuracyMeters) {
                return FilterDecision.Reject("poor_gps_accuracy:${raw.accuracy}")
            }
        }

        // First fix of the session
        if (anchor == null) {
            val initialized = applyKalman(raw)
            lastAccepted = initialized
            isMoving = false
            pendingDeparture = null
            return FilterDecision.Accept(
                segmentDistanceMeters = 0.0,
                computedSpeedMps = initialized.speed.coerceAtLeast(0f),
                smoothedFix = initialized
            )
        }

        val dtMs = raw.timestamp - anchor.timestamp
        if (dtMs <= 0L) {
            return FilterDecision.Reject("non_monotonic_timestamp")
        }

        // If user hasn't moved cleanly for 45 seconds, re-engage stationary anti-drift lock
        if (isMoving && dtMs > STATIONARY_TIMEOUT_MS) {
            isMoving = false
            pendingDeparture = null
        }

        val rawDistFromAnchor = CoordinateTransform.distanceMeters(
            anchor.latitude, anchor.longitude, raw.latitude, raw.longitude
        )

        // Reject impossible teleport jump before smoothing so it doesn't corrupt Kalman state
        val dtSec = dtMs / 1000.0
        val rawSpeed = if (dtSec > 0.0) rawDistFromAnchor / dtSec else 0.0
        if (rawDistFromAnchor > 50.0 && rawSpeed > GpsFilter.MAX_PLAUSIBLE_SPEED_MPS) {
            return FilterDecision.Reject("teleport_spike:${"%.1f".format(rawSpeed)}m/s")
        }

        val effectiveThreshold = max(
            profile.minMoveThresholdMeters,
            raw.accuracy.toDouble() * 0.85
        )

        // Still inside stationary/drift radius around anchor -> drop & clear any false pending spike
        if (rawDistFromAnchor < effectiveThreshold) {
            pendingDeparture = null
            return FilterDecision.Reject(
                "stationary_filtered:${"%.1f".format(rawDistFromAnchor)}m<${"%.1f".format(effectiveThreshold)}m"
            )
        }

        // Two-step departure confirmation when currently stationary:
        // Prevents a single indoor GPS glitch from drawing a false spike outside the house.
        if (!isMoving) {
            val pending = pendingDeparture
            if (pending == null) {
                // Fast-path: if GPS reports confident continuous speed >= 1.5 m/s (~5.4 km/h)
                // with high accuracy (<= 12m) and >= 20m displacement, accept immediately
                val highConfidenceMotion = raw.speed >= 1.5f &&
                    raw.accuracy in 0.1f..12f &&
                    rawDistFromAnchor >= max(20.0, profile.minMoveThresholdMeters)
                if (!highConfidenceMotion) {
                    pendingDeparture = raw
                    return FilterDecision.Reject(
                        "confirming_departure:${"%.1f".format(rawDistFromAnchor)}m"
                    )
                }
            } else {
                // Verify the second fix is consistent with leaving (not oscillating randomly)
                val jumpFromPending = CoordinateTransform.distanceMeters(
                    pending.latitude, pending.longitude, raw.latitude, raw.longitude
                )
                val stepDtSec = ((raw.timestamp - pending.timestamp) / 1000.0).coerceAtLeast(0.5)
                if (jumpFromPending > 50.0 && (jumpFromPending / stepDtSec) > GpsFilter.MAX_PLAUSIBLE_SPEED_MPS) {
                    pendingDeparture = null
                    return FilterDecision.Reject("erratic_pending_spike")
                }
            }
            // Confirmed real departure!
            isMoving = true
            pendingDeparture = null
        }

        val smoothed = applyKalman(raw)
        val smoothedDist = CoordinateTransform.distanceMeters(
            anchor.latitude, anchor.longitude, smoothed.latitude, smoothed.longitude
        )

        // Re-check smoothed displacement against the minimum move threshold (>= 15m)
        if (smoothedDist < profile.minMoveThresholdMeters) {
            return FilterDecision.Reject(
                "smoothed_under_threshold:${"%.1f".format(smoothedDist)}m"
            )
        }

        val derivedSpeed = if (dtSec > 0.0) smoothedDist / dtSec else 0.0
        val finalSpeed = if (raw.speed > 0f) raw.speed else derivedSpeed.toFloat()
        lastAccepted = smoothed
        return FilterDecision.Accept(
            segmentDistanceMeters = smoothedDist,
            computedSpeedMps = finalSpeed,
            smoothedFix = smoothed
        )
    }

    private fun applyKalman(raw: RawGpsFix): RawGpsFix {
        val accMeters = raw.accuracy.coerceIn(3f, 50f).toDouble()
        val measurementVariance = accMeters * accMeters

        if (kalmanVariance < 0.0) {
            kalmanLat = raw.latitude
            kalmanLng = raw.longitude
            kalmanVariance = measurementVariance
            kalmanTimestampMs = raw.timestamp
            return raw
        }

        val dtSec = ((raw.timestamp - kalmanTimestampMs) / 1000.0).coerceIn(0.0, 120.0)
        // Process noise Q grows with elapsed time & motion (~3 m/s typical variance)
        val qSpeedMps = max(raw.speed.toDouble(), 3.0)
        kalmanVariance += dtSec * qSpeedMps * qSpeedMps
        kalmanTimestampMs = raw.timestamp

        val kGain = kalmanVariance / (kalmanVariance + measurementVariance)
        kalmanLat += kGain * (raw.latitude - kalmanLat)
        kalmanLng += kGain * (raw.longitude - kalmanLng)
        kalmanVariance *= (1.0 - kGain)

        return raw.copy(latitude = kalmanLat, longitude = kalmanLng)
    }

    companion object {
        private const val STATIONARY_TIMEOUT_MS = 45_000L
    }
}
