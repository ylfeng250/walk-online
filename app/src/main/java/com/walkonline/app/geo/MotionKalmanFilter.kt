package com.walkonline.app.geo

import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

internal data class MotionPrediction(
    val latitude: Double,
    val longitude: Double,
    /** Per-axis position variance in meters^2 */
    val positionVariance: Double
)

/**
 * Constant-velocity Kalman filter on the local tangent plane.
 *
 * Unlike a position-only filter it carries velocity forward, so it does not lag behind
 * fast movement (metro / high-speed rail) and can predict where the next fix should be.
 * Position is stored as WGS-84 and velocity as east/north m/s, so there is no fixed
 * projection origin to drift away from on long journeys. Measurement noise is isotropic,
 * which lets both axes share a single 2x2 covariance.
 */
internal class MotionKalmanFilter(
    /** Acceleration noise spectral density in m^2/s^3 */
    private val accelerationNoise: Double = DEFAULT_ACCELERATION_NOISE
) {
    var latitude: Double = 0.0
        private set
    var longitude: Double = 0.0
        private set
    var timestampMs: Long = 0L
        private set

    private var velocityEast: Double = 0.0
    private var velocityNorth: Double = 0.0

    private var varPos: Double = -1.0
    private var covPosVel: Double = 0.0
    private var varVel: Double = 0.0

    val isInitialized: Boolean
        get() = varPos >= 0.0

    val speedMps: Double
        get() = hypot(velocityEast, velocityNorth)

    fun clear() {
        varPos = -1.0
    }

    /**
     * Hard re-initialization at [fix]. Velocity comes from Doppler when available, otherwise
     * from [previous] (a fix the caller already trusts), otherwise it is left unknown.
     */
    fun reset(fix: RawGpsFix, measurementSigma: Double, previous: RawGpsFix? = null): RawGpsFix {
        latitude = fix.latitude
        longitude = fix.longitude
        timestampMs = fix.timestamp
        varPos = measurementSigma * measurementSigma
        covPosVel = 0.0

        val doppler = dopplerVelocity(fix)
        val derived = previous?.let { derivedVelocity(it, fix, measurementSigma) }
        when {
            doppler != null -> {
                velocityEast = doppler.east
                velocityNorth = doppler.north
                varVel = dopplerVariance(fix.speed)
            }
            derived != null -> {
                velocityEast = derived.east
                velocityNorth = derived.north
                varVel = derived.variance
            }
            else -> {
                velocityEast = 0.0
                velocityNorth = 0.0
                varVel = UNKNOWN_VELOCITY_VARIANCE
            }
        }
        return fix
    }

    fun predict(atMs: Long): MotionPrediction {
        val dt = ((atMs - timestampMs) / 1000.0).coerceAtLeast(0.0)
        val (lat, lng) = shifted(latitude, longitude, velocityEast * dt, velocityNorth * dt)
        val variance = varPos + 2.0 * dt * covPosVel + dt * dt * varVel +
            accelerationNoise * dt * dt * dt / 3.0
        return MotionPrediction(lat, lng, variance)
    }

    fun update(fix: RawGpsFix, measurementSigma: Double): RawGpsFix {
        val dtMs = fix.timestamp - timestampMs
        if (!isInitialized || dtMs > MAX_PREDICTION_GAP_MS) {
            return reset(fix, measurementSigma)
        }
        propagate((dtMs / 1000.0).coerceAtLeast(0.0))
        timestampMs = maxOf(timestampMs, fix.timestamp)

        // Position measurement
        val (dEast, dNorth) = offsetMeters(latitude, longitude, fix.latitude, fix.longitude)
        val r = measurementSigma * measurementSigma
        val s = varPos + r
        val kPos = varPos / s
        val kVel = covPosVel / s
        applyCorrection(kPos * dEast, kPos * dNorth, kVel * dEast, kVel * dNorth)
        val newVarVel = varVel - kVel * covPosVel
        covPosVel *= (1.0 - kPos)
        varPos *= (1.0 - kPos)
        varVel = newVarVel

        // Doppler velocity measurement
        dopplerVelocity(fix)?.let { measured ->
            val yEast = measured.east - velocityEast
            val yNorth = measured.north - velocityNorth
            val sv = varVel + dopplerVariance(fix.speed)
            val k0 = covPosVel / sv
            val k1 = varVel / sv
            applyCorrection(k0 * yEast, k0 * yNorth, k1 * yEast, k1 * yNorth)
            varPos -= k0 * covPosVel
            covPosVel *= (1.0 - k1)
            varVel *= (1.0 - k1)
        }

        return fix.copy(latitude = latitude, longitude = longitude)
    }

    private fun propagate(dt: Double) {
        if (dt <= 0.0) return
        val (lat, lng) = shifted(latitude, longitude, velocityEast * dt, velocityNorth * dt)
        latitude = lat
        longitude = lng
        val q = accelerationNoise
        varPos += 2.0 * dt * covPosVel + dt * dt * varVel + q * dt * dt * dt / 3.0
        covPosVel += dt * varVel + q * dt * dt / 2.0
        varVel += q * dt
    }

    private fun applyCorrection(posEast: Double, posNorth: Double, velEast: Double, velNorth: Double) {
        val (lat, lng) = shifted(latitude, longitude, posEast, posNorth)
        latitude = lat
        longitude = lng
        velocityEast += velEast
        velocityNorth += velNorth
    }

    private data class Velocity(val east: Double, val north: Double, val variance: Double = 0.0)

    private fun dopplerVelocity(fix: RawGpsFix): Velocity? {
        if (!fix.hasSpeed || fix.provider.equals("network", ignoreCase = true)) return null
        val speed = fix.speed.toDouble()
        if (speed < STILL_SPEED_MPS) return Velocity(0.0, 0.0)
        if (!fix.hasBearing) return null
        val rad = Math.toRadians(fix.bearing.toDouble())
        return Velocity(speed * sin(rad), speed * cos(rad))
    }

    private fun derivedVelocity(from: RawGpsFix, to: RawGpsFix, sigma: Double): Velocity? {
        val dt = (to.timestamp - from.timestamp) / 1000.0
        if (dt < 1.0 || dt * 1000.0 > MAX_PREDICTION_GAP_MS) return null
        val (dEast, dNorth) = offsetMeters(from.latitude, from.longitude, to.latitude, to.longitude)
        val spread = 2.0 * sigma / dt
        return Velocity(dEast / dt, dNorth / dt, spread * spread + 1.0)
    }

    private fun dopplerVariance(speed: Float): Double {
        val sigma = 0.5 + 0.05 * speed
        return sigma * sigma
    }

    companion object {
        private const val EARTH_RADIUS_METERS = 6371008.8
        private const val DEFAULT_ACCELERATION_NOISE = 1.5
        private const val UNKNOWN_VELOCITY_VARIANCE = 15.0 * 15.0
        private const val STILL_SPEED_MPS = 0.5
        private const val MAX_PREDICTION_GAP_MS = 60_000L

        /** East / north offset in meters from (lat1, lng1) to (lat2, lng2). */
        fun offsetMeters(lat1: Double, lng1: Double, lat2: Double, lng2: Double): Pair<Double, Double> {
            var dLng = lng2 - lng1
            if (dLng > 180.0) dLng -= 360.0
            if (dLng < -180.0) dLng += 360.0
            val north = Math.toRadians(lat2 - lat1) * EARTH_RADIUS_METERS
            val east = Math.toRadians(dLng) * EARTH_RADIUS_METERS * cos(Math.toRadians(lat1))
            return east to north
        }

        fun shifted(lat: Double, lng: Double, east: Double, north: Double): Pair<Double, Double> {
            val newLat = lat + Math.toDegrees(north / EARTH_RADIUS_METERS)
            val cosLat = cos(Math.toRadians(lat)).coerceAtLeast(1e-6)
            var newLng = lng + Math.toDegrees(east / (EARTH_RADIUS_METERS * cosLat))
            if (newLng > 180.0) newLng -= 360.0
            if (newLng < -180.0) newLng += 360.0
            return newLat to newLng
        }
    }
}
