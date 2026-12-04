// 0.8.0: the snapshot the phone sends, built from real provider replies and checked with the shared
// sync format, exactly as RBSB-Weather Watch decodes it. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import io.github.shanebl030glitch.rbsbweather.data.Alert
import io.github.shanebl030glitch.rbsbweather.data.AlertSettings
import io.github.shanebl030glitch.rbsbweather.data.ClockFormat
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Moon
import io.github.shanebl030glitch.rbsbweather.data.Place
import io.github.shanebl030glitch.rbsbweather.data.PrecipUnit
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.data.Sun
import io.github.shanebl030glitch.rbsbweather.data.TempUnit
import io.github.shanebl030glitch.rbsbweather.data.UnitPrefs
import io.github.shanebl030glitch.rbsbweather.data.WindUnit
import io.github.shanebl030glitch.rbsbweather.data.parseForecast
import io.github.shanebl030glitch.rbsbweather.data.parseMetNorway
import io.github.shanebl030glitch.rbsbweather.sync.Decoded
import io.github.shanebl030glitch.rbsbweather.sync.Limits
import io.github.shanebl030glitch.rbsbweather.sync.MinWarningLevel
import io.github.shanebl030glitch.rbsbweather.sync.SettingsCodec
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.sync.WarningLevel
import io.github.shanebl030glitch.rbsbweather.ui.resource
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

class SnapshotBuilderTest {
    private val auckland = Place("Auckland", -36.84846, 174.76333, "New Zealand", "Auckland", "Pacific/Auckland")
    // The Open-Meteo reply's current time is 2026-11-15T10:15 in Auckland (UTC+13) = 21:15 UTC the day before.
    private val fetched = Instant.parse("2026-11-14T21:15:00Z").toEpochMilli()
    private val now = fetched + 5 * 60_000L
    private val nz = ZoneId.of("Pacific/Auckland")

    private fun openMeteo(): Forecast = parseForecast(resource("openmeteo_forecast.json"), auckland).copy(fetchedAt = fetched)

    /** Encode with the shared codec (refuses anything the watch would reject), then decode as the watch does. */
    private fun roundTrip(s: Snapshot, watchNow: Long = now): Snapshot {
        val bytes = SnapshotCodec.encode(s)
        assertTrue("compressed ${bytes.size} bytes", bytes.size <= Limits.TARGET_COMPRESSED_BYTES)
        return when (val d = SnapshotCodec.decode(bytes, watchNow)) {
            is Decoded.Ok -> d.value
            is Decoded.Rejected -> { fail("watch would reject: ${d.reason} at ${d.path}: ${d.detail}"); throw IllegalStateException() }
        }
    }

    @Test fun `a real Open-Meteo forecast goes to the watch unchanged`() {
        val fc = openMeteo()
        val s = SnapshotBuilder.build(fc, emptyList(), now, 7, "phone-test-0001", nz)
        assertEquals(s, roundTrip(s))
        assertEquals("Open-Meteo", s.provider)
        assertEquals(fetched, s.fetchedAt)
        assertEquals(now, s.sentAt)
        assertEquals(7L, s.sequence)
        assertEquals("Pacific/Auckland", s.place.timezone)
        assertEquals(-36.848, s.place.latitude, 0.0)          // rounded to 3 decimals (about 100 m)
        assertEquals(174.763, s.place.longitude, 0.0)
        assertEquals("2026-11-15T10:15", s.current.time)
        assertEquals(fc.current.temperature, s.current.temperature)
        assertEquals(fc.current.windSpeed, s.current.wind.speed)
        assertEquals(fc.current.windDirection, s.current.wind.direction)
        // 48 hours from the current hour, in order
        assertEquals(Limits.MAX_HOURS, s.hourly.size)
        assertEquals("2026-11-15T10:00", s.hourly.first().time)
        assertEquals(s.hourly.map { it.time }.sorted(), s.hourly.map { it.time })
        val h = fc.hourly.first { it.time == "2026-11-15T13:00" }
        val sh = s.hourly.first { it.time == "2026-11-15T13:00" }
        assertEquals(h.temperature, sh.temperature)
        assertEquals(h.precipitationProbability, sh.precipitationProbability)
        assertEquals(h.weatherCode, sh.weatherCode)
        // days from today, at most 10
        assertEquals("2026-11-15", s.daily.first().date)
        assertTrue(s.daily.size <= Limits.MAX_DAYS)
        assertEquals(fc.daily.first { it.date == "2026-11-15" }.tempMax, s.daily.first().tempMax)
    }

    @Test fun `Sun and Moon are the phone's own calculations, as the watch reads them`() {
        val s = SnapshotBuilder.build(openMeteo(), emptyList(), now, 1, "phone-test-0001", nz)
        val (rise, set) = Sun.riseSet(LocalDate.parse("2026-11-15"), auckland.latitude, auckland.longitude, nz)
        assertEquals(rise!!.toInstant().toEpochMilli(), s.sun.rise)
        assertEquals(set!!.toInstant().toEpochMilli(), s.sun.set)
        val p = Moon.phase(Instant.ofEpochMilli(now))
        assertEquals(now, s.moon.at)
        assertEquals(p.elongation, s.moon.phase, 1e-9)
        assertEquals(p.illumination, s.moon.illumination, 1e-9)
        assertEquals(p.brightLimb, s.moon.brightLimb, 1e-9)
        assertEquals(p.name, s.moon.phaseName)
        assertTrue(s.moon.tilt in -180.0..180.0)
        val day = Moon.moonDays(auckland.latitude, auckland.longitude, nz, LocalDate.parse("2026-11-15"), 1).first()
        assertEquals(day.rise?.toInstant()?.toEpochMilli(), s.moon.rise)
        assertEquals(day.set?.toInstant()?.toEpochMilli(), s.moon.set)
        assertFalse(s.moon.alwaysUp && s.moon.alwaysDown)
    }

    @Test fun `a real MET Norway forecast for My location gets a real time zone`() {
        val here = auckland.copy(timezone = "auto", current = true)
        val metFetched = Instant.parse("2026-11-22T00:30:00Z").toEpochMilli()      // inside the sample reply's hours
        val fc = parseMetNorway(resource("metno_forecast.json"), here, now = Instant.ofEpochMilli(metFetched)).copy(fetchedAt = metFetched)
        val sent = metFetched + 60_000L
        val s = SnapshotBuilder.build(fc.copy(timezone = "auto", utcOffsetSeconds = 13 * 3600), emptyList(), sent, 1, "phone-test-0001", nz)
        assertEquals("Pacific/Auckland", s.place.timezone)       // the phone's own zone, whose offset matches
        assertEquals("MET Norway", s.provider)
        assertTrue(s.hourly.isNotEmpty() && s.daily.isNotEmpty())
        assertEquals(s, roundTrip(s, watchNow = sent))
    }

    @Test fun `time zones never go as auto`() {
        val fc = openMeteo()
        fun zone(tz: String, placeTz: String, offset: Int, current: Boolean = false, device: String = "Europe/London") =
            SnapshotBuilder.zoneName(fc.copy(timezone = tz, utcOffsetSeconds = offset, place = fc.place.copy(timezone = placeTz, current = current)),
                ZoneId.of(device), now)
        assertEquals("Pacific/Auckland", zone("Pacific/Auckland", "auto", 46800))
        assertEquals("Europe/Oslo", zone("auto", "Europe/Oslo", 3600))
        assertEquals("Pacific/Auckland", zone("auto", "auto", 46800, current = true, device = "Pacific/Auckland"))
        assertEquals("Etc/GMT-13", zone("auto", "auto", 46800, current = true, device = "Europe/London"))   // offset doesn't match the phone
        assertEquals("Etc/GMT-13", zone("auto", "auto", 46800))
        assertEquals("Etc/GMT+5", zone("auto", "", -5 * 3600))
        assertEquals("Etc/UTC", zone("auto", "auto", 0))
        assertNull(zone("auto", "auto", 19800))                  // UTC+5:30 with no zone name: not guessed
        try { SnapshotBuilder.build(fc.copy(timezone = "auto", utcOffsetSeconds = 19800, place = fc.place.copy(timezone = "auto")),
                emptyList(), now, 1, "phone-test-0001", nz); fail("should refuse") } catch (e: CantSend) { }
    }

    @Test fun `a forecast with no fetch time isn't sent`() {
        try { SnapshotBuilder.build(openMeteo().copy(fetchedAt = 0), emptyList(), now, 1, "phone-test-0001", nz); fail() } catch (e: CantSend) { }
    }

    @Test fun `values outside the format's ranges are sent as missing, never invented`() {
        val fc = openMeteo()
        val bad = fc.copy(
            current = fc.current.copy(temperature = 75.0, pressure = 800.0, weatherCode = 120, humidity = 101.0, windSpeed = Double.NaN),
            hourly = fc.hourly.map { if (it.time == "2026-11-15T12:00") it.copy(precipitation = -1.0, temperature = Double.POSITIVE_INFINITY) else it },
            daily = fc.daily.mapIndexed { i, d -> if (i == 0) d.copy(tempMax = 5.0, tempMin = 10.0, uvIndexMax = 30.0) else d },
        )
        val s = roundTrip(SnapshotBuilder.build(bad, emptyList(), now, 1, "phone-test-0001", nz))
        assertNull(s.current.temperature); assertNull(s.current.pressure); assertNull(s.current.weatherCode)
        assertNull(s.current.humidity); assertNull(s.current.wind.speed)
        val h = s.hourly.first { it.time == "2026-11-15T12:00" }
        assertNull(h.precipitation); assertNull(h.temperature)
        assertNull(s.daily[0].tempMax); assertNull(s.daily[0].tempMin); assertNull(s.daily[0].uvIndexMax)
        assertNotNull(s.daily[1].tempMax)
    }

    @Test fun `warnings go as the phone shows them, shortened to the format's limits`() {
        val t0 = fetched / 1000.0
        val shown = listOf(
            Alert("metservice:1", "MetService", "orange", "Heavy Rain Warning", "Heavy rain", "Rain " + "x".repeat(900),
                area = "Auckland", onset = t0, expires = t0 + 86400, hazard = "rain"),
            Alert("own:rain", "RBSB-Weather", "limit", "My limit: rain over 50 mm", official = false),
            Alert("bad:times", "X", "yellow", "Wind " + "y".repeat(300), onset = t0 + 3600, expires = t0),     // ends before it starts
        ) + (1..30).map { Alert("many:$it", "X", "minor", "Minor $it") }
        val s = roundTrip(SnapshotBuilder.build(openMeteo(), shown, now, 1, "phone-test-0001", nz))
        assertEquals(Limits.MAX_WARNINGS, s.warnings.size)
        val w = s.warnings[0]
        assertEquals(WarningLevel.ORANGE, w.level)
        assertEquals("Orange Heavy Rain Warning", w.title)
        assertTrue(w.official); assertEquals("Auckland", w.area); assertEquals("rain", w.hazard)
        assertEquals((t0 * 1000).toLong(), w.start); assertEquals(((t0 + 86400) * 1000).toLong(), w.end)
        assertEquals(Limits.WARNING_SUMMARY, w.summary.codePointCount(0, w.summary.length))
        assertEquals(WarningLevel.LIMIT, s.warnings[1].level); assertFalse(s.warnings[1].official)
        assertNull(s.warnings[2].end)
        assertTrue(s.warnings[2].title.length <= Limits.WARNING_TITLE)
    }

    @Test fun `the same weather has the same digest whenever it is sent`() {
        val fc = openMeteo()
        val a = SnapshotBuilder.build(fc, emptyList(), now, 1, "phone-test-0001", nz)
        val b = SnapshotBuilder.build(fc, emptyList(), now + 40 * 60_000L, 9, "phone-test-0001", nz)   // later Moon, sequence and send time
        assertNotEquals(a.moon, b.moon)
        assertEquals(SnapshotBuilder.contentDigest(a), SnapshotBuilder.contentDigest(b))
        val c = SnapshotBuilder.build(fc.copy(current = fc.current.copy(temperature = (fc.current.temperature ?: 0.0) + 1)), emptyList(), now, 1, "phone-test-0001", nz)
        assertNotEquals(SnapshotBuilder.contentDigest(a), SnapshotBuilder.contentDigest(c))
        val d = SnapshotBuilder.build(fc, listOf(Alert("w", "X", "red", "Red Wind")), now, 1, "phone-test-0001", nz)
        assertNotEquals(SnapshotBuilder.contentDigest(a), SnapshotBuilder.contentDigest(d))     // a new warning is new weather
    }

    @Test fun `the watch follows the phone's units, clock, animations and warning level`() {
        val s = Settings(units = UnitPrefs(TempUnit.F, WindUnit.MPH, PrecipUnit.IN, ClockFormat.H12), animations = false,
            alerts = AlertSettings(minLevel = "red"))
        val ss = SnapshotBuilder.settings(s, now)
        assertEquals("F", ss.temperatureUnit.name); assertEquals("MPH", ss.windUnit.name); assertEquals("IN", ss.precipitationUnit.name)
        assertEquals("H12", ss.clock.name); assertFalse(ss.animations); assertEquals(MinWarningLevel.RED, ss.minWarningLevel)
        assertTrue(SettingsCodec.decode(SettingsCodec.encode(ss), now) is Decoded.Ok)
        assertEquals(MinWarningLevel.WATCH, SnapshotBuilder.settings(Settings(alerts = AlertSettings(minLevel = "nonsense")), now).minWarningLevel)
        for (w in WindUnit.values()) SnapshotBuilder.settings(Settings(units = UnitPrefs(wind = w)), now)   // every phone choice has a watch name
    }
}
