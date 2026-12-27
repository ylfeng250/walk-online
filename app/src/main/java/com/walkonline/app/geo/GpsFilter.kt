package com.walkonline.app.geo

import kotlin.math.max
import kotlin.math.sqrt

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
    val provider: String,
    val hasSpeed: Boolean = speed > 0f,
    val hasBearing: Boolean = hasSpeed && bearing != 0f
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

    // Wi-Fi / cell positioning is only ever a fallback (tunnels, metro), where 45 m/s
    // (~160 km/h) already exceeds any metro line; anything faster is a moving-AP glitch.
    internal const val NETWORK_MAX_SPEED_MPS = 45.0

    // Beyond this gap the instantaneous Doppler speed says nothing about how the
    // segment was travelled (e.g. walking out of a metro station after a 10 min ride).
    internal const val INSTANT_SPEED_MAX_GAP_MS = 30_000L

    /**
     * Speed that best describes the segment ending at a point: Doppler speed for
     * contiguous tracking, average speed across signal gaps.
     */
    fun segmentSpeedMps(distanceMeters: Double, dtMs: Long, reportedSpeedMps: Float): Float {
        val dtSec = (dtMs / 1000.0).coerceAtLeast(0.5)
        val average = (distanceMeters / dtSec).toFloat()
        return if (reportedSpeedMps > 0.1f && dtMs <= INSTANT_SPEED_MAX_GAP_MS) reportedSpeedMps else average
    }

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
 * 1. Strict GPS accuracy gating (relaxed only at confirmed vehicle speed) + indoor
 *    network-provider bounce rejection and a network-specific speed ceiling
 * 2. Accuracy-aware minimum displacement (>= 15m in BALANCED mode)
 * 3. Two-step stationary departure confirmation with out-and-back spike detection
 * 4. Constant-velocity Kalman smoothing: no lag at metro / rail speed, hard reset after
 *    tunnels, and a prediction gate that holds a sudden jump until a second fix confirms it
 */
class GpsAntiDriftEngine {

    private var lastAccepted: RawGpsFix? = null
    private var pendingDeparture: RawGpsFix? = null
    private var suspectedJump: RawGpsFix? = null
    private var isMoving: Boolean = false
    private val kalman = MotionKalmanFilter()

    fun reset(seedPoint: RawGpsFix? = null) {
        lastAccepted = seedPoint
        pendingDeparture = null
        suspectedJump = null
        isMoving = false
        if (seedPoint != null) {
            kalman.reset(seedPoint, measurementSigma(seedPoint))
        } else {
            kalman.clear()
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
            val accuracyLimit = gpsAccuracyLimit(raw, profile)
            if (raw.accuracy > 0f && raw.accuracy > accuracyLimit) {
                return FilterDecision.Reject("poor_gps_accuracy:${raw.accuracy}")
            }
        }

        val sigma = measurementSigma(raw)

        // First fix of the session
        if (anchor == null) {
            val initialized = kalman.reset(raw, sigma)
            lastAccepted = initialized
            isMoving = false
            pendingDeparture = null
            suspectedJump = null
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
            suspectedJump = null
        }

        val rawDistFromAnchor = CoordinateTransform.distanceMeters(
            anchor.latitude, anchor.longitude, raw.latitude, raw.longitude
        )

        // Reject impossible teleport jump before smoothing so it doesn't corrupt Kalman state
        val dtSec = dtMs / 1000.0
        val rawSpeed = rawDistFromAnchor / dtSec
        val speedLimit = if (isNetwork) GpsFilter.NETWORK_MAX_SPEED_MPS else GpsFilter.MAX_PLAUSIBLE_SPEED_MPS
        if (rawDistFromAnchor > 50.0 && rawSpeed > speedLimit) {
            return FilterDecision.Reject("teleport_spike:${"%.1f".format(rawSpeed)}m/s")
        }

        val effectiveThreshold = max(
            profile.minMoveThresholdMeters,
            raw.accuracy.toDouble() * 0.85
        )

        // Still inside stationary/drift radius around anchor -> drop & clear any false pending spike
        if (rawDistFromAnchor < effectiveThreshold) {
            pendingDeparture = null
            if (isMoving) {
                // Slowing down / stopping at a station: keep the motion model in sync so the
                // next departure isn't predicted from a stale cruising velocity.
                suspectedJump = null
                kalman.update(raw, sigma)
            }
            return FilterDecision.Reject(
                "stationary_filtered:${"%.1f".format(rawDistFromAnchor)}m<${"%.1f".format(effectiveThreshold)}m"
            )
        }

        val smoothed: RawGpsFix
        if (!isMoving) {
            // Two-step departure confirmation when currently stationary:
            // Prevents a single indoor GPS glitch from drawing a false spike outside the house.
            val pending = pendingDeparture
            if (pending == null) {
                // Fast-path: if GPS reports confident continuous speed >= 1.5 m/s (~5.4 km/h)
                // with high accuracy (<= 12m) and >= 20m displacement, accept immediately
                val highConfidenceMotion = !isNetwork &&
                    raw.speed >= 1.5f &&
                    raw.accuracy in 0.1f..12f &&
                    rawDistFromAnchor >= max(20.0, profile.minMoveThresholdMeters)
                if (!highConfidenceMotion) {
                    pendingDeparture = raw
                    return FilterDecision.Reject(
                        "confirming_departure:${"%.1f".format(rawDistFromAnchor)}m"
                    )
                }
            } else {
                // Verify the second fix is consistent with leaving (not oscillating randomly).
                // An inconsistent fix becomes the new candidate instead of being discarded,
                // so a genuine departure right after a glitch only costs one extra fix.
                val jumpFromPending = CoordinateTransform.distanceMeters(
                    pending.latitude, pending.longitude, raw.latitude, raw.longitude
                )
                val stepDtSec = ((raw.timestamp - pending.timestamp) / 1000.0).coerceAtLeast(0.5)
                if (jumpFromPending > 50.0 && (jumpFromPending / stepDtSec) > speedLimit) {
                    pendingDeparture = raw
                    return FilterDecision.Reject("erratic_pending_spike")
                }
                if (isOutAndBack(anchor, pending, raw)) {
                    pendingDeparture = raw
                    return FilterDecision.Reject("departure_out_and_back_spike")
                }
            }
            // Confirmed real departure! Start the motion model fresh from here rather than
            // blending with a position that may be minutes (and kilometres) old.
            smoothed = kalman.reset(raw, sigma, previous = pending)
            isMoving = true
            pendingDeparture = null
            suspectedJump = null
        } else {
            val prediction = kalman.predict(raw.timestamp)
            val innovation = CoordinateTransform.distanceMeters(
                prediction.latitude, prediction.longitude, raw.latitude, raw.longitude
            )
            val gate = max(
                JUMP_GATE_MIN_METERS,
                JUMP_GATE_SIGMAS * sqrt(prediction.positionVariance + sigma * sigma)
            )
            if (kalman.isInitialized && innovation > gate) {
                val suspect = suspectedJump
                if (suspect == null || !confirmsJump(suspect, raw, innovation, speedLimit)) {
                    suspectedJump = raw
                    return FilterDecision.Reject(
                        "suspected_jump:${"%.1f".format(innovation)}m>${"%.1f".format(gate)}m"
                    )
                }
                // Two consecutive fixes agree on the new position: the motion model was
                // wrong (e.g. leaving a tunnel on a curve), not the receiver.
                smoothed = kalman.reset(raw, sigma, previous = suspect)
            } else {
                smoothed = kalman.update(raw, sigma)
            }
            suspectedJump = null
        }

        val smoothedDist = CoordinateTransform.distanceMeters(
            anchor.latitude, anchor.longitude, smoothed.latitude, smoothed.longitude
        )

        // Re-check smoothed displacement against the minimum move threshold (>= 15m)
        if (smoothedDist < profile.minMoveThresholdMeters) {
            return FilterDecision.Reject(
                "smoothed_under_threshold:${"%.1f".format(smoothedDist)}m"
            )
        }

        val finalSpeed = GpsFilter.segmentSpeedMps(smoothedDist, dtMs, raw.speed)
        lastAccepted = smoothed
        return FilterDecision.Accept(
            segmentDistanceMeters = smoothedDist,
            computedSpeedMps = finalSpeed,
            smoothedFix = smoothed
        )
    }

    /**
     * Receivers inside trains often report 30-50m accuracy; at vehicle speed that error is
     * small relative to segment length. Indoor drift never carries a sustained 8 m/s Doppler
     * speed, and departure confirmation / the prediction gate still screen outliers.
     */
    private fun gpsAccuracyLimit(raw: RawGpsFix, profile: TrackingProfile): Float {
        val atVehicleSpeed = raw.hasSpeed && raw.speed >= VEHICLE_SPEED_MPS
        return if (atVehicleSpeed) max(profile.maxAccuracyMeters, VEHICLE_MAX_ACCURACY_METERS)
        else profile.maxAccuracyMeters
    }

    private fun measurementSigma(fix: RawGpsFix): Double {
        val acc = if (fix.accuracy > 0f) fix.accuracy.coerceIn(3f, 50f).toDouble() else DEFAULT_SIGMA_METERS
        // Network positions are routinely off by several times their reported accuracy
        return if (fix.provider.equals("network", ignoreCase = true)) acc * 2.0 else acc
    }

    /** True when [middle] sticks out from the anchor -> latest path like a spike. */
    private fun isOutAndBack(anchor: RawGpsFix, middle: RawGpsFix, latest: RawGpsFix): Boolean {
        val out = CoordinateTransform.distanceMeters(
            anchor.latitude, anchor.longitude, middle.latitude, middle.longitude
        )
        val back = CoordinateTransform.distanceMeters(
            middle.latitude, middle.longitude, latest.latitude, latest.longitude
        )
        val direct = CoordinateTransform.distanceMeters(
            anchor.latitude, anchor.longitude, latest.latitude, latest.longitude
        )
        val slack = 2.0 * maxOf(middle.accuracy, latest.accuracy, 10f)
        return out + back > DETOUR_RATIO * direct + slack
    }

    private fun confirmsJump(
        suspect: RawGpsFix,
        latest: RawGpsFix,
        latestInnovation: Double,
        speedLimit: Double
    ): Boolean {
        val step = CoordinateTransform.distanceMeters(
            suspect.latitude, suspect.longitude, latest.latitude, latest.longitude
        )
        val stepDtSec = ((latest.timestamp - suspect.timestamp) / 1000.0).coerceAtLeast(0.5)
        if (step > 50.0 && step / stepDtSec > speedLimit) return false
        // The latest fix must sit closer to the suspected jump than to where we expected it
        return step < latestInnovation
    }

    companion object {
        private const val STATIONARY_TIMEOUT_MS = 45_000L
        private const val DEFAULT_SIGMA_METERS = 25.0
        private const val VEHICLE_SPEED_MPS = 8f
        private const val VEHICLE_MAX_ACCURACY_METERS = 50f
        private const val JUMP_GATE_MIN_METERS = 80.0
        private const val JUMP_GATE_SIGMAS = 4.0
        private const val DETOUR_RATIO = 2.0
    }
}
