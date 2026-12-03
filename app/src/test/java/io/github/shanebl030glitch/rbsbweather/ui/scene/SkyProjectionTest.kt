// Where the Sun and Moon go on screen (docs/SKY_PROJECTION.md): the expected placements and Moon
// turns in the shared reference, the direction of travel in both hemispheres, the seasons, polar
// day and night, no jumps where the panorama wraps or near the zenith, playback at the right
// instant, the wind on screen, and daylight from the Sun's real altitude. These are the regression
// tests for the sky drawn as a mirror image south of the equator (found by Shane, 30 Nov 2026).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui.scene

import io.github.shanebl030glitch.rbsbweather.data.AUCKLAND
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.SkyPositions
import io.github.shanebl030glitch.rbsbweather.data.SkyReference
import io.github.shanebl030glitch.rbsbweather.data.angleDiff
import io.github.shanebl030glitch.rbsbweather.data.parseForecast
import io.github.shanebl030glitch.rbsbweather.ui.resource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** A forecast for any place (the Open-Meteo fixture's weather), clear sky, wind from windFrom. */
fun fcAt(lat: Double, lon: Double, code: Int = 0, windFrom: Double? = 270.0): Forecast {
    val base = parseForecast(resource("openmeteo_forecast.json"), AUCKLAND.copy(latitude = lat, longitude = lon))
    return base.copy(current = base.current.copy(weatherCode = code, windDirection = windFrom), fetchedAt = 0L)
}

private val places = SkyReference.places.associateBy { it.name }
private fun at(zone: String, local: String) = LocalDateTime.parse(local).atZone(ZoneId.of(zone)).toInstant()

class SkyProjectionTest {
    private val sizes = mapOf("card" to Triple(900f, 420f, false), "widget" to Triple(360f, 170f, false), "watch" to Triple(450f, 450f, true))

    @Test fun placementsMatchTheReference() {
        val a = SkyReference.json.getJSONArray("placement")
        var worst = 0.0
        for (i in 0 until a.length()) {
            val p = a.getJSONObject(i)
            val r = SkyReference.rows[p.getInt("row")]
            val (w, h, round) = sizes.getValue(p.getString("size"))
            val sun = p.getString("body") == "sun"
            val rad = min(w, h) * (if (sun) 0.11f else 0.09f)
            val (x, y) = SkyProjection.place(round, if (sun) r.sunAz else r.moonAz, if (sun) r.sunAlt else r.moonAlt, r.place.lat, w, h, rad)
            worst = max(worst, max(abs(x - p.getDouble("x")), abs(y - p.getDouble("y"))))
        }
        println("REPORT PLACEMENT: ${a.length()} reference placements, worst %.5f px".format(worst))
        assertTrue("worst $worst px over ${a.length()} placements", worst < 0.01)
        assertTrue(a.length() > 2500)
    }

    @Test fun moonTurnsMatchTheReference() {
        val a = SkyReference.json.getJSONArray("limb")
        var worst = 0.0
        for (i in 0 until a.length()) {
            val l = a.getJSONObject(i)
            val r = SkyReference.rows[l.getInt("row")]
            val (w, h, round) = sizes.getValue(l.getString("size"))
            val rad = min(w, h) * 0.09f
            val (phi, rot) = SkyProjection.moonTurn(r.brightLimb, r.parallactic, r.moonAz, r.moonAlt) { az, alt ->
                SkyProjection.place(round, az, alt, r.place.lat, w, h, rad) }
            worst = max(worst, max(angleDiff(phi, l.getDouble("screenAngle")), angleDiff(rot, l.getDouble("rotation"))))
        }
        println("REPORT MOON TURN: ${a.length()} reference Moon turns, worst %.5f degrees".format(worst))
        assertTrue("worst $worst deg over ${a.length()} Moon turns", worst < 0.01)
    }

    @Test fun eastIsRightLookingNorthAndLeftLookingSouth() {
        // due east at the horizon: right of centre from Auckland, left of centre from London
        assertTrue(SkyProjection.placeRect(90.0, 10.0, -36.8, 0f, 0f, 900f, 420f, 40f).first > 450)
        assertTrue(SkyProjection.placeRect(90.0, 10.0, 51.5, 0f, 0f, 900f, 420f, 40f).first < 450)
        // the equator-facing direction is the centre; the point behind is the edge
        assertEquals(450.0, SkyProjection.placeRect(0.0, 30.0, -36.8, 0f, 0f, 900f, 420f, 40f).first, 1e-9)
        assertEquals(450.0, SkyProjection.placeRect(180.0, 30.0, 51.5, 0f, 0f, 900f, 420f, 40f).first, 1e-9)
        assertEquals(0.0, SkyProjection.placeRect(180.0, 30.0, -36.8, 0f, 0f, 900f, 420f, 40f).first, 1e-9)
        assertEquals(-1.0, SkyProjection.eastIsRight(1.352), 0.0)          // Singapore faces south
    }

    /** Sun x across a day at one-minute steps while up, at 900 px; ignores the wrap behind the viewer. */
    private fun sunTrack(lat: Double, lon: Double, day: String): List<Double> {
        val t0 = Instant.parse(day + "T00:00:00Z").minusSeconds(14 * 3600)
        return (0 until 48 * 60).mapNotNull { m ->
            val s = SkyPositions.at(t0.plusSeconds(m * 60L), lat, lon)
            if (s.sun.up) SkyProjection.placeRect(s.sun.azimuth, s.sun.altitude, lat, 0f, 0f, 900f, 420f, 46f).first else null
        }
    }

    @Test fun riseOnTheRightInTheSouthAndOnTheLeftInTheNorth() {
        for (name in listOf("Auckland", "Sydney", "London", "New York")) {
            val p = places.getValue(name)
            for (day in listOf("2026-06-21", "2026-12-21", "2026-03-20")) {
                val xs = sunTrack(p.lat, p.lon, day)
                val steps = xs.zipWithNext { a, b -> b - a }.filter { abs(it) < 450 }
                val left = steps.count { it < 0 }; val right = steps.count { it > 0 }
                if (p.lat < 0) assertTrue("$name $day moves right to left ($left/$right)", left > 50 * right + 0)
                else assertTrue("$name $day moves left to right ($left/$right)", right > 50 * left + 0)
            }
        }
    }

    @Test fun seasonsMoveSunriseAndTheMiddayHeight() {
        val auck = places.getValue("Auckland")
        fun sunrise(day: String): SkyPositions.Now {
            var t = at("Pacific/Auckland", day + "T03:00")
            while (!SkyPositions.at(t, auck.lat, auck.lon).sun.up) t = t.plusSeconds(30)
            return SkyPositions.at(t, auck.lat, auck.lon)
        }
        // PyEphem, geometric, at the -0.833 degree horizon: 120.77 (ESE) and 61.13 (ENE); found here
        // to within the 30-second search step
        assertEquals(120.77, sunrise("2026-12-21").sun.azimuth, 0.5)
        assertEquals(61.13, sunrise("2026-06-21").sun.azimuth, 0.5)
        val london = places.getValue("London")
        fun maxAlt(day: String) = (0 until 24 * 60).maxOf { SkyPositions.at(Instant.parse(day + "T00:00:00Z").plusSeconds(it * 60L), london.lat, london.lon).sun.altitude }
        assertEquals(62.0, maxAlt("2026-06-21"), 0.5)
        assertEquals(15.0, maxAlt("2026-12-21"), 0.5)
    }

    @Test fun polarDayAndNight() {
        val t = places.getValue("Tromso")
        val june = (0 until 24 * 12).map { SkyPositions.at(Instant.parse("2026-06-21T00:00:00Z").plusSeconds(it * 300L), t.lat, t.lon) }
        assertTrue("midnight Sun: up all day", june.all { it.sun.up })
        val lowest = june.minBy { it.sun.altitude }
        assertEquals(0.0, angleDiff(lowest.sun.azimuth, 0.0), 2.0)             // low in the north at midnight...
        assertTrue(abs(SkyProjection.delta(lowest.sun.azimuth, t.lat)) > 178)  // ...behind the viewer (looking south)
        val dec = (0 until 24 * 12).map { SkyPositions.at(Instant.parse("2026-12-21T00:00:00Z").plusSeconds(it * 300L), t.lat, t.lon) }
        assertFalse("polar night: never up", dec.any { it.sun.up })
        // ...but at noon the Sun is only 3 degrees down: a dim twilight, never full day
        assertTrue(dec.all { SkyProjection.daylight(it.sun.altitude) < 0.35 })
        assertTrue(dec.maxOf { SkyProjection.twilight(it.sun.altitude) } > 0.5)
    }

    @Test fun noJumpWhereThePanoramaWraps() {
        // Tromso, midnight Sun crossing north (behind the viewer): every frame, a drawn copy is
        // within a few pixels of one drawn the minute before
        val t = places.getValue("Tromso")
        val w = 900f; val rad = 46f
        var prev: List<Double>? = null
        var crossed = false
        for (m in 0 until 6 * 60) {
            val s = SkyPositions.at(Instant.parse("2026-06-20T20:00:00Z").plusSeconds(m * 60L), t.lat, t.lon)
            val (x, y) = SkyProjection.placeRect(s.sun.azimuth, s.sun.altitude, t.lat, 0f, 0f, w, 420f, rad)
            val drawn = SkyProjection.copies(false, s.sun.azimuth, t.lat, x, y, w, 420f, rad)
            val xs = drawn.map { it.first }
            if (xs.size > 1) crossed = true
            prev?.let { p -> assertTrue("minute $m: $p -> $xs", xs.any { a -> p.any { b -> abs(a - b) < 3.0 } }) }
            prev = xs
        }
        assertTrue(crossed)
        // round screens too: the copy is mirrored across the circle at the same height
        val (x, y) = SkyProjection.placeRound(359.9, 3.0, t.lat, 0f, 0f, 450f, 450f, 40f)
        val xs = SkyProjection.copies(true, 359.9, t.lat, x, y, 450f, 450f, 40f)
        assertEquals(2, xs.size); assertEquals(450.0, xs[0].first + xs[1].first, 1.0)
        assertEquals(1f, xs[1].second, 0.02f)                                // on the seam: both fully drawn
    }

    @Test fun noCopyAtTheFarSideWhileTheDiscIsClearOfTheSeam() {
        // Auckland's December sunrise (azimuth 115, 65 degrees from the point behind): one Sun only,
        // on the round watch and the phone card (found in the first round pictures: a faint glow
        // copy showed at the far edge)
        val (rx, ry) = SkyProjection.placeRound(115.0, 5.0, -36.8, 0f, 0f, 450f, 450f, 49.5f)
        assertEquals(1, SkyProjection.copies(true, 115.0, -36.8, rx, ry, 450f, 450f, 49.5f).size)
        val (x, y) = SkyProjection.placeRect(115.0, 5.0, -36.8, 0f, 0f, 900f, 420f, 46f)
        assertEquals(1, SkyProjection.copies(false, 115.0, -36.8, x, y, 900f, 420f, 46f).size)
        // the copy fades in with the overlap: none at a disc's width away, full on the seam
        val near = SkyProjection.copiesRect(900.0 - 46.0 * 0.5, 0f, 900f, 46f)
        assertEquals(2, near.size); assertTrue(near[1].second in 0.4f..0.6f)
    }

    @Test fun smoothNearTheZenith() {
        // Singapore at the March equinox: the Sun passes 1.5 degrees from the zenith. Second by second
        // around noon it glides across the top without a jump.
        val s = places.getValue("Singapore")
        val noon = at("Asia/Singapore", "2026-03-20T13:00")
        var worst = 0.0; var travelled = 0.0
        var prevX: Double? = null
        for (k in -900..900) {
            val n = SkyPositions.at(noon.plusSeconds(k.toLong()), s.lat, s.lon)
            val x = SkyProjection.placeRect(n.sun.azimuth, n.sun.altitude, s.lat, 0f, 0f, 900f, 420f, 46f).first
            prevX?.let { worst = max(worst, abs(x - it)); travelled += abs(x - it) }
            prevX = x
        }
        println("REPORT ZENITH: Singapore equinox noon, largest step %.2f px per second, %.0f px travelled in 30 min".format(worst, travelled))
        assertTrue("largest step $worst px per second", worst < 3.0)
        assertTrue("crosses the top: $travelled px", travelled > 200)        // measured: 255 px in these 30 minutes
    }

    @Test fun playbackShowsTheTrueSkyForThatInstant() {
        val p = places.getValue("Auckland")
        val fc = fcAt(p.lat, p.lon)
        val now = at("Pacific/Auckland", "2026-11-30T07:41").toEpochMilli()
        for (offsetH in listOf(0, 3, 9, 20)) {
            val offset = offsetH * 3600.0
            val e = SceneEngine(clock = { now + (offset * 1000).toLong() })
            e.setConditions(conditionsFromForecast(fc, now, offset))
            val want = SkyPositions.at(Instant.ofEpochMilli(now + (offset * 1000).toLong()), p.lat, p.lon)
            val got = e.sky()
            assertEquals(want.sun.azimuth, got.sun.azimuth, 0.01); assertEquals(want.sun.altitude, got.sun.altitude, 0.01)
            assertEquals(want.moon.azimuth, got.moon.azimuth, 0.01); assertEquals(want.moon.altitude, got.moon.altitude, 0.01)
            assertEquals(SkyProjection.daylight(want.sun.altitude), e.cond.daylight, 0.01)
        }
    }

    @Test fun theScreenshotMomentFromShanesPhone() {
        // East Tamaki, 30 Nov 2026 07:41 NZDT (Shane's screenshot): the Sun low in the ESE, on the
        // right; the Moon in the NNW, just left of centre; its lit side up and to the right
        val p = places.getValue("East Tamaki")
        val s = SkyPositions.at(at("Pacific/Auckland", "2026-11-30T07:41"), p.lat, p.lon)
        val (sx, sy) = SkyProjection.placeRect(s.sun.azimuth, s.sun.altitude, p.lat, 0f, 0f, 900f, 420f, 46f)
        val (mx, my) = SkyProjection.placeRect(s.moon.azimuth, s.moon.altitude, p.lat, 0f, 0f, 900f, 420f, 38f)
        assertTrue(sx > 650 && mx in 350.0..450.0 && my < sy)
        val (lit, _) = SkyProjection.moonTurn(s.brightLimb, s.parallactic, s.moon.azimuth, s.moon.altitude) { az, alt ->
            SkyProjection.placeRect(az, alt, p.lat, 0f, 0f, 900f, 420f, 38f) }
        assertTrue("lit side at $lit (counter-clockwise from up)", lit in 270.0..360.0)
    }

    @Test fun windMovesWithTheSkyInBothHemispheres() {
        // wind from the west blows towards the east: right when looking north, left when looking south
        assertTrue(conditionsFromForecast(fcAt(-36.8, 174.8, windFrom = 270.0)).windEast > 0)
        assertTrue(conditionsFromForecast(fcAt(51.5, -0.1, windFrom = 270.0)).windEast < 0)
        assertTrue(conditionsFromForecast(fcAt(-36.8, 174.8, windFrom = 90.0)).windEast < 0)
        assertTrue(conditionsFromForecast(fcAt(51.5, -0.1, windFrom = 90.0)).windEast > 0)
        assertEquals(abs(windDrift(225.0)), abs(conditionsFromForecast(fcAt(51.5, -0.1, windFrom = 225.0)).windEast), 1e-9)
    }

    @Test fun daylightFromTheSunsRealAltitude() {
        assertEquals(0.5, SkyProjection.daylight(SkyPositions.HORIZON), 1e-9)
        assertEquals(1.0, SkyProjection.twilight(SkyPositions.HORIZON), 1e-9)
        assertEquals(1.0, SkyProjection.daylight(10.0), 0.0); assertEquals(0.0, SkyProjection.daylight(-10.0), 0.0)
        assertEquals(0.0, SkyProjection.twilight(20.0), 0.0)
        val p = places.getValue("Auckland")
        val fc = fcAt(p.lat, p.lon)
        fun c(local: String) = conditionsFromForecast(fc, at("Pacific/Auckland", local).toEpochMilli())
        assertEquals(1.0, c("2026-11-15T13:00").daylight, 0.0)
        assertEquals(0.0, c("2026-11-15T23:30").daylight, 0.0); assertEquals(0.0, c("2026-11-15T23:30").twilight, 0.0)
        val dusk = c("2026-11-15T20:09")                                  // sunset 20:09 NZDT
        assertEquals(0.5, dusk.daylight, 0.05); assertTrue(dusk.twilight > 0.9)
    }
}
