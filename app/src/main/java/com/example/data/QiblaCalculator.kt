package com.example.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

object QiblaCalculator {

    private const val KAABA_LAT = 21.4225
    private const val KAABA_LON = 39.8262
    private const val EARTH_RADIUS_KM = 6371.0

    /**
     * Initial great-circle bearing (0..360 degrees clockwise from North)
     * from the given coordinates to the Kaaba in Makkah.
     */
    fun bearingDegrees(latitude: Double, longitude: Double): Double {
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(KAABA_LAT)
        val dLon = Math.toRadians(KAABA_LON - longitude)

        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        return (Math.toDegrees(atan2(y, x)) + 360.0) % 360.0
    }

    /**
     * Great-circle distance in kilometers from the given coordinates to the Kaaba.
     */
    fun distanceKm(latitude: Double, longitude: Double): Double {
        val lat1 = Math.toRadians(latitude)
        val lat2 = Math.toRadians(KAABA_LAT)
        val dLat = lat2 - lat1
        val dLon = Math.toRadians(KAABA_LON - longitude)

        val a = sin(dLat / 2.0).pow(2.0) +
            cos(lat1) * cos(lat2) * sin(dLon / 2.0).pow(2.0)
        val c = 2.0 * atan2(sqrt(a.coerceIn(0.0, 1.0)), sqrt((1.0 - a).coerceIn(0.0, 1.0)))
        return EARTH_RADIUS_KM * c
    }

    /**
     * Returns signed shortest angle difference in [-180, 180] from [fromDeg] to [toDeg].
     */
    fun shortestAngleDiff(fromDeg: Float, toDeg: Float): Float {
        var diff = (toDeg - fromDeg) % 360f
        if (diff > 180f) diff -= 360f
        if (diff < -180f) diff += 360f
        return diff
    }

    /**
     * Smooths circular angle updates using shortest-arc interpolation.
     */
    fun smoothAngle(currentDeg: Float, targetDeg: Float, alpha: Float = 0.14f): Float {
        val diff = shortestAngleDiff(currentDeg, targetDeg)
        return (currentDeg + diff * alpha + 360f) % 360f
    }

    fun isAlignedToQibla(headingDeg: Float, qiblaBearingDeg: Double, toleranceDeg: Double = 3.0): Boolean {
        val diff = abs(shortestAngleDiff(headingDeg, qiblaBearingDeg.toFloat()))
        return diff <= toleranceDeg.toFloat()
    }
}
