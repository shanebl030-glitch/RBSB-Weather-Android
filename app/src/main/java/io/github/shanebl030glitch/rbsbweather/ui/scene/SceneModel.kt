// What the animated sky shows, worked out from a forecast: the kind of weather, daylight and
// twilight from the Sun's real altitude, the place the Sun and Moon are worked out for (their
// real positions, SkyProjection.kt), the Moon's phase, and the wind the clouds drift with. A port of the desktop app's scene.py (conditions part), so both
// apps draw the same sky for the same forecast. Plain Kotlin (unit tested).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui.scene

import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Hour
import io.github.shanebl030glitch.rbsbweather.data.Moon
import io.github.shanebl030glitch.rbsbweather.data.SkyPositions
import java.time.Instant
import java.time.LocalDateTime
import kotlin.math.abs
import kotlin.math.sin

const val FPS = 24

// How long the front cloud layer takes to cross the whole scene, by wind speed (km/h), in scene
// widths, so the big card and a small widget show the same wind the same way.
val CLOUD_CROSSING_S = listOf(0.0 to 150.0, 5.0 to 100.0, 10.0 to 70.0, 20.0 to 50.0, 40.0 to 32.0,
    60.0 to 25.0, 80.0 to 21.0, 100.0 to 19.0)
const val MIN_EAST_WEST = 0.3
const val WIND_EASE_S = 3.0
const val CLOUD_FADE_S = 0.8
const val DAY_MOON_FADE = 0.3
const val PLAYBACK_MAX_S = 24 * 3600.0

/** Front-layer cloud speed in scene widths per second for a wind speed in km/h. */
fun cloudSpeed(windKmh: Double?): Double {
    val v = if (windKmh != null && windKmh.isFinite() && windKmh > 0) windKmh else 0.0
    val pts = CLOUD_CROSSING_S
    if (v >= pts.last().first) return 1.0 / pts.last().second
    for (i in 0 until pts.size - 1) {
        val (k0, t0) = pts[i]; val (k1, t1) = pts[i + 1]
        if (v <= k1) {
            val f = (v - k0) / (k1 - k0)
            return (1.0 / t0) + ((1.0 / t1) - (1.0 / t0)) * f
        }
    }
    return 1.0 / pts.last().second
}

/** +1 drift towards the east, -1 towards the west (with a minimum), for the direction the wind blows FROM (degrees). */
fun windDrift(directionFrom: Double?): Double {
    if (directionFrom == null || !directionFrom.isFinite()) return 1.0
    var east = -sin(Math.toRadians(directionFrom))
    if (abs(east) < 1e-9) east = 0.0
    val side = if (east >= 0) 1.0 else -1.0
    return side * (MIN_EAST_WEST + (1.0 - MIN_EAST_WEST) * abs(east))
}

enum class Kind { CLEAR, PARTLY, OVERCAST, FOG, DRIZZLE, RAIN, SNOW, THUNDER }

private val CODE_MAP: Map<Int, Pair<Kind, Double>> = mapOf(
    0 to (Kind.CLEAR to 0.0), 1 to (Kind.PARTLY to 0.25), 2 to (Kind.PARTLY to 0.55), 3 to (Kind.OVERCAST to 1.0),
    45 to (Kind.FOG to 0.7), 48 to (Kind.FOG to 0.9),
    51 to (Kind.DRIZZLE to 0.3), 53 to (Kind.DRIZZLE to 0.55), 55 to (Kind.DRIZZLE to 0.85), 56 to (Kind.DRIZZLE to 0.4), 57 to (Kind.DRIZZLE to 0.7),
    61 to (Kind.RAIN to 0.35), 63 to (Kind.RAIN to 0.6), 65 to (Kind.RAIN to 1.0), 66 to (Kind.RAIN to 0.4), 67 to (Kind.RAIN to 0.8),
    80 to (Kind.RAIN to 0.4), 81 to (Kind.RAIN to 0.7), 82 to (Kind.RAIN to 1.0),
    71 to (Kind.SNOW to 0.3), 73 to (Kind.SNOW to 0.6), 75 to (Kind.SNOW to 1.0), 77 to (Kind.SNOW to 0.3), 85 to (Kind.SNOW to 0.5), 86 to (Kind.SNOW to 0.9),
    95 to (Kind.THUNDER to 0.7), 96 to (Kind.THUNDER to 0.85), 99 to (Kind.THUNDER to 1.0),
)

/** WMO weather code → (kind, intensity 0..1). Unknown codes look partly cloudy. */
fun classify(code: Int?): Pair<Kind, Double> = code?.let { CODE_MAP[it] } ?: (Kind.PARTLY to 0.4)

/**
 * What the sky shows. latitude/longitude: the place the Sun and Moon are worked out for, at the
 * scene's clock (SceneEngine.sky()); null for a placeholder sky (no forecast yet, tests), which
 * puts them at sunAzimuth/sunAltitude and moonAzimuth/moonAltitude instead. windEast: drift on
 * screen, +1 to the right (towards the east when looking north, the west when looking south).
 */
data class Conditions(
    val kind: Kind = Kind.PARTLY,
    val intensity: Double = 0.4,
    val daylight: Double = 1.0,
    val twilight: Double = 0.0,
    val windKmh: Double = 10.0,
    val windEast: Double = 1.0,
    val fromForecast: Boolean = false,
    val cloudCover: Double? = null,
    val moonAge: Double = 0.5,
    val southern: Boolean = false,
    val moonPhaseAngle: Double? = null,
    val moonLimb: Double = 270.0,
    val moonRotation: Double? = null,
    val latitude: Double? = null,
    val longitude: Double? = null,
    val sunAzimuth: Double = 180.0,
    val sunAltitude: Double = 60.0,
    val moonAzimuth: Double = 261.0,
    val moonAltitude: Double = 45.0,
) {
    val cloudAmount: Double get() {
        var base = when (kind) {
            Kind.CLEAR -> 0.0; Kind.PARTLY -> 0.25 + 0.4 * intensity; Kind.OVERCAST -> 1.0; Kind.FOG -> 0.55
            Kind.DRIZZLE -> 0.85; Kind.RAIN -> 0.9; Kind.SNOW -> 0.85; Kind.THUNDER -> 1.0
        }
        if (kind == Kind.CLEAR && cloudCover != null && cloudCover > 0) base = minOf(0.25, cloudCover / 300.0)
        return base
    }

    /** How grey and heavy the clouds are. */
    val darkness: Double get() = when (kind) {
        Kind.CLEAR -> 0.0; Kind.PARTLY -> 0.05; Kind.OVERCAST -> 0.3; Kind.FOG -> 0.1; Kind.DRIZZLE -> 0.35
        Kind.RAIN -> 0.35 + 0.25 * intensity; Kind.SNOW -> 0.2; Kind.THUNDER -> 0.65 + 0.2 * intensity
    }
}

/** The place's local time now: its observation time moved on by the time since download (at most 6 hours). */
fun localTime(fc: Forecast, nowMs: Long = System.currentTimeMillis()): LocalDateTime? {
    val t = try { LocalDateTime.parse(fc.current.time) } catch (e: Exception) { return null }
    return if (fc.fetchedAt > 0) t.plusSeconds(((nowMs - fc.fetchedAt) / 1000).coerceIn(0, 6 * 3600)) else t
}

/** The forecast hour that contains a local time. */
fun hourlyAt(fc: Forecast, local: LocalDateTime?): Hour? {
    local ?: return null
    val key = local.toString().take(13)
    return fc.hourly.firstOrNull { it.time.take(13) == key }
}

/** How far ahead playback can go: to the end of the last forecast hour, at most 24 hours. */
fun playbackSeconds(fc: Forecast, nowMs: Long = System.currentTimeMillis()): Double {
    val t = localTime(fc, nowMs) ?: return 0.0
    val last = fc.hourly.filter { it.weatherCode != null }
        .mapNotNull { try { LocalDateTime.parse(it.time) } catch (e: Exception) { null } }.maxOrNull() ?: return 0.0
    val ahead = java.time.Duration.between(t, last.plusHours(1)).seconds - 1.0
    return ahead.coerceIn(0.0, PLAYBACK_MAX_S)
}

/**
 * Scene conditions from a forecast, moving the place's clock on by the time since download.
 * offsetS > 0 (forecast playback): the sky that many seconds from now: that hour's weather, and
 * daylight and the Moon for that instant; the wind stays as now. The Sun and Moon themselves are
 * placed by the scene for its clock, which playback moves on by the same offset.
 */
fun conditionsFromForecast(fc: Forecast, nowMs: Long = System.currentTimeMillis(), offsetS: Double = 0.0,
                           withMoon: Boolean = true): Conditions {
    val c = fc.current
    val atMs = nowMs + (offsetS * 1000).toLong()
    val localNow = localTime(fc, nowMs)?.plusSeconds(offsetS.toLong())
    var code = c.weatherCode
    var cover = c.cloudCover
    if (offsetS > 0) {
        val hp = hourlyAt(fc, localNow)
        if (hp?.weatherCode != null) { code = hp.weatherCode; cover = null }
    }
    val (kind, intensity) = classify(code)
    val lat = fc.place.latitude; val lon = fc.place.longitude
    val east = (if (c.windDirection != null) windDrift(c.windDirection) else 1.0) * SkyProjection.eastIsRight(lat)
    val at = Instant.ofEpochMilli(atMs)
    val sky = try { SkyPositions.at(at, lat, lon) } catch (e: Exception) { null }
    val daylight = sky?.let { SkyProjection.daylight(it.sun.altitude) } ?: if (c.isDay) 1.0 else 0.0
    val twilight = sky?.let { SkyProjection.twilight(it.sun.altitude) } ?: 0.0
    var cond = Conditions(kind = kind, intensity = intensity, daylight = daylight, twilight = twilight,
        windKmh = c.windSpeed ?: 0.0, windEast = east, fromForecast = true, cloudCover = cover,
        southern = lat < 0, latitude = if (sky != null) lat else null, longitude = if (sky != null) lon else null,
        moonAge = Moon.ageFraction(at))
    if (sky != null) cond = cond.copy(sunAzimuth = sky.sun.azimuth, sunAltitude = sky.sun.altitude,
        moonAzimuth = sky.moon.azimuth, moonAltitude = sky.moon.altitude)
    if (withMoon && sky != null) cond = cond.copy(moonPhaseAngle = sky.phaseAngle, moonLimb = sky.brightLimb, moonRotation = sky.parallactic)
    return cond
}
