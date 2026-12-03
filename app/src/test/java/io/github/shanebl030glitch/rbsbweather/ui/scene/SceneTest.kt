// The animated sky's conditions and moving parts, mirroring the desktop app's test_scene.py.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui.scene

import io.github.shanebl030glitch.rbsbweather.data.AUCKLAND
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.WeatherCodes
import io.github.shanebl030glitch.rbsbweather.data.parseForecast
import io.github.shanebl030glitch.rbsbweather.ui.resource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/** A forecast at a chosen local time with sunrise 06:00 and sunset 20:10 (as the desktop's _fc). */
fun sceneFc(code: Int = 2, now: String = "2026-11-15T10:15", lat: Double = -36.8, windDir: Double? = 225.0,
            isDay: Boolean = true, fetchedAt: Long = 0L): Forecast {
    val base = parseForecast(resource("openmeteo_forecast.json"), AUCKLAND.copy(latitude = lat))
    val d0 = base.daily[0].copy(date = "2026-11-15", sunrise = "2026-11-15T06:00", sunset = "2026-11-15T20:10")
    return base.copy(current = base.current.copy(weatherCode = code, time = now, windDirection = windDir, isDay = isDay),
        daily = listOf(d0) + base.daily.drop(1), fetchedAt = fetchedAt)
}

private fun nzMs(local: String) = LocalDateTime.parse(local).atZone(ZoneId.of("Pacific/Auckland")).toInstant().toEpochMilli()

class SceneTest {
    @Test fun everyKnownCodeClassified() {
        for (code in WeatherCodes.known) {
            val (k, i) = classify(code)
            assertNotNull(k); assertTrue(i in 0.0..1.0)
        }
        assertEquals(Kind.PARTLY, classify(null).first)
        assertEquals(Kind.PARTLY, classify(42).first)
        assertEquals(Kind.RAIN to 1.0, classify(65))
        assertEquals(Kind.THUNDER, classify(95).first)
    }

    @Test fun moonAgeKnownDates() {
        assertEquals(0.0, io.github.shanebl030glitch.rbsbweather.data.Moon.ageFraction(java.time.Instant.parse("2000-01-06T18:14:00Z")), 0.01)
        assertEquals(0.5, io.github.shanebl030glitch.rbsbweather.data.Moon.ageFraction(java.time.Instant.parse("2024-01-25T17:54:00Z")), 0.03)
    }

    @Test fun dayNightTwilightFollowTheRealSun() {
        // daylight comes from the Sun's real altitude at the instant shown (SkyProjectionTest has the
        // detail); the forecast's own clock no longer moves the Sun
        assertEquals(1.0, conditionsFromForecast(sceneFc(now = "2026-11-15T13:00"), nzMs("2026-11-15T13:00")).daylight, 0.0)
        val night = conditionsFromForecast(sceneFc(now = "2026-11-15T23:30"), nzMs("2026-11-15T23:30"))
        assertEquals(0.0, night.daylight, 0.0); assertEquals(0.0, night.twilight, 0.0)
        val dusk = conditionsFromForecast(sceneFc(now = "2026-11-15T20:09"), nzMs("2026-11-15T20:09"))
        assertTrue(dusk.twilight > 0.9); assertEquals(0.5, dusk.daylight, 0.05)
        val dawn = conditionsFromForecast(sceneFc(now = "2026-11-15T05:50"), nzMs("2026-11-15T05:50"))
        assertTrue(dawn.twilight > 0.5); assertTrue(dawn.daylight < 0.5)        // the Sun 3.3 degrees down (PyEphem): twilight 0.59
        // the same instant gives the same sky whatever the forecast's observation time says
        assertEquals(conditionsFromForecast(sceneFc(now = "2026-11-15T03:00"), nzMs("2026-11-15T13:00")).daylight, 1.0, 0.0)
    }

    @Test fun placeClockAdvancesSinceDownload() {
        // the forecast's own clock (which hour's weather is shown) still moves on since download
        val fc = sceneFc(now = "2026-11-15T19:00", fetchedAt = 1_000_000L)
        assertEquals(LocalDateTime.parse("2026-11-15T22:00"), localTime(fc, 1_000_000L + 3 * 3_600_000L))
        assertEquals(LocalDateTime.parse("2026-11-15T19:00"), localTime(fc, 1_000_000L))
    }

    @Test fun windDirectionAndHemisphere() {
        // looking north (Auckland): from the west → right, from the east → left (the other way
        // round looking south: SkyProjectionTest)
        assertTrue(conditionsFromForecast(sceneFc(windDir = 270.0)).windEast > 0)
        assertTrue(conditionsFromForecast(sceneFc(windDir = 90.0)).windEast < 0)
        assertTrue(conditionsFromForecast(sceneFc(lat = -36.8)).southern)
        assertFalse(conditionsFromForecast(sceneFc(lat = 51.5)).southern)
        assertEquals(1.0, windDrift(270.0), 1e-9)
        assertEquals(-1.0, windDrift(90.0), 1e-9)
        assertEquals(0.3 + 0.7 * 0.7071, windDrift(315.0), 0.01)
        assertEquals(MIN_EAST_WEST, windDrift(0.0), 1e-9)                               // north wind still drifts
        assertEquals(1.0, windDrift(null), 0.0)
    }

    @Test fun cloudSpeedsFollowTheDesktopTable() {
        assertEquals(1 / 150.0, cloudSpeed(0.0), 1e-9)
        assertEquals(1 / 150.0, cloudSpeed(null), 1e-9)
        assertEquals(1 / 70.0, cloudSpeed(10.0), 1e-9)
        assertEquals(1 / 32.0, cloudSpeed(40.0), 1e-9)
        assertEquals(1 / 19.0, cloudSpeed(250.0), 1e-9)
        assertTrue(cloudSpeed(15.0) in (1 / 70.0)..(1 / 50.0))
    }

    @Test fun cloudAmountOrdering() {
        fun amt(code: Int) = classify(code).let { Conditions(it.first, it.second).cloudAmount }
        assertEquals(0.0, amt(0), 0.0)
        assertTrue(amt(1) < amt(2)); assertTrue(amt(2) < amt(3))
        assertTrue(classify(99).let { Conditions(it.first, it.second).darkness } > classify(61).let { Conditions(it.first, it.second).darkness })
    }

    @Test fun particlesBoundedOverALongRun() {
        for (code in listOf(65, 75, 99, 55, 45)) {
            val s = SceneEngine(seed = 9)
            s.setSize(500, 200)
            val (k, i) = classify(code)
            s.setConditions(Conditions(k, i, windKmh = 60.0))
            val counts = listOf(s.weather.drops.size, s.weather.flakes.size, s.clouds.size, s.weather.fog.size)
            repeat(6000) { s.advance(0.1) }                       // 10 simulated minutes
            assertEquals(counts, listOf(s.weather.drops.size, s.weather.flakes.size, s.clouds.size, s.weather.fog.size))
            assertTrue(s.weather.splashes.size <= 60)
            s.weather.drops.forEach { assertTrue(it.x in -60.0..560.0 && it.y in -40.0..220.0) }
            s.weather.flakes.forEach { assertTrue(it.x in -10.0..510.0 && it.y in -10.0..210.0) }
            s.clouds.forEach { assertTrue(it.x >= -it.w - 40 && it.x <= 540) }
        }
    }

    @Test fun lightningOnlyInStorms() {
        val s = SceneEngine(seed = 4)
        s.setSize(400, 200)
        s.setConditions(Conditions(Kind.THUNDER, 1.0))
        var flashes = 0
        repeat(600) { val before = s.flash; s.advance(1 / 30.0); if (s.flash > before) flashes++ }
        assertTrue(flashes >= 2)
        assertNotNull(s.bolt)
        s.setConditions(Conditions(Kind.RAIN, 1.0))
        repeat(600) { s.advance(1 / 30.0) }
        assertEquals(0.0, s.flash, 0.0)
    }

    @Test fun rainSlantsWithWind() {
        for (sign in listOf(1.0, -1.0)) {
            val s = SceneEngine(seed = 2)
            s.setSize(400, 200)
            s.setConditions(Conditions(Kind.RAIN, 0.5, windKmh = 40.0, windEast = sign))
            val xs = s.weather.drops.map { it.x }
            s.advance(0.02)
            val moved = s.weather.drops.zip(xs).map { (d, x) -> d.x - x }.filter { kotlin.math.abs(it) < 50 }.average()
            assertEquals(sign > 0, moved > 0)
        }
    }

    @Test fun windEasesInsteadOfJumping() {
        val s = SceneEngine(seed = 1)
        s.setSize(400, 200)
        s.setConditions(Conditions(Kind.PARTLY, 0.5, windKmh = 10.0, windEast = 1.0, fromForecast = true))
        s.setConditions(Conditions(Kind.PARTLY, 0.5, windKmh = 60.0, windEast = -1.0, fromForecast = true))
        assertEquals(1.0, s.driftEast!!, 1e-9)                    // not jumped
        s.advance(WIND_EASE_S)
        assertTrue(s.driftEast!! < 1.0 && s.driftEast!! > -1.0)
        repeat(100) { s.advance(0.5) }
        assertEquals(-1.0, s.driftEast!!, 0.01)
        assertEquals(cloudSpeed(60.0), s.driftSpeed!!, 1e-4)
    }

    @Test fun weatherChangeFadesAndEnds() {
        val s = SceneEngine(seed = 3)
        s.setSize(400, 200)
        s.setConditions(Conditions(Kind.RAIN, 0.6))
        s.setConditions(Conditions(Kind.CLEAR, 0.0))
        assertEquals(0.0, s.cloudFade, 0.0)
        assertTrue(s.fading.isNotEmpty() && s.oldWeather.isNotEmpty())
        repeat(20) { s.advance(0.1) }
        assertEquals(1.0, s.cloudFade, 0.0)
        assertTrue(s.fading.isEmpty() && s.oldWeather.isEmpty())
        // without animation the change is instant
        val still = SceneEngine(seed = 3).apply { animations = false; setSize(400, 200); setConditions(Conditions(Kind.RAIN, 0.6)) }
        still.setConditions(Conditions(Kind.CLEAR, 0.0))
        assertEquals(1.0, still.cloudFade, 0.0)
    }

    @Test fun nightAndDaySkiesDiffer() {
        val day = SceneEngine().apply { setConditions(Conditions(Kind.CLEAR, 0.0, daylight = 1.0)) }.skyColors()
        val night = SceneEngine().apply { setConditions(Conditions(Kind.CLEAR, 0.0, daylight = 0.0)) }.skyColors()
        assertTrue(night.first.blue + night.first.green < day.first.blue + day.first.green)
    }

    @Test fun moonIsWorkedOutForThePlaceAndTime() {
        // 21:00 NZDT on 15 Nov 2026 the Moon is up in Auckland (46 degrees, west); at 08:00 the next
        // morning it isn't (PyEphem: 46.4 and -27.8 degrees)
        val evening = SceneEngine(clock = { nzMs("2026-11-15T21:00") })
        evening.setConditions(conditionsFromForecast(sceneFc(now = "2026-11-15T21:00"), nzMs("2026-11-15T21:00")))
        assertTrue(evening.sky().moon.up); assertEquals(46.4, evening.sky().moon.altitude, 0.2)
        assertNotNull(evening.cond.moonPhaseAngle)
        val morning = SceneEngine(clock = { nzMs("2026-11-16T08:00") })
        morning.setConditions(conditionsFromForecast(sceneFc(now = "2026-11-16T08:00"), nzMs("2026-11-16T08:00")))
        assertFalse(morning.sky().moon.up)
    }

    @Test fun playbackUsesThatHoursWeather() {
        val base = sceneFc(code = 0, now = "2026-11-15T10:00")
        val hours = (0 until 30).map { i ->
            io.github.shanebl030glitch.rbsbweather.data.Hour(LocalDateTime.parse("2026-11-15T10:00").plusHours(i.toLong()).toString(), 15.0 + i, 10.0, 0.0,
                if (i == 3) 63 else 0)
        }
        val fc = base.copy(hourly = hours)
        val now = nzMs("2026-11-15T10:00")
        assertEquals(Kind.CLEAR, conditionsFromForecast(fc, now).kind)
        assertEquals(Kind.RAIN, conditionsFromForecast(fc, now, 3 * 3600.0 + 600).kind)
        assertEquals(PLAYBACK_MAX_S, playbackSeconds(fc, now), 0.0)
        assertEquals(0.0, playbackSeconds(fc.copy(hourly = emptyList()), now), 0.0)
        assertEquals(hours[3], hourlyAt(fc, LocalDateTime.parse("2026-11-15T13:40")))
    }
}
