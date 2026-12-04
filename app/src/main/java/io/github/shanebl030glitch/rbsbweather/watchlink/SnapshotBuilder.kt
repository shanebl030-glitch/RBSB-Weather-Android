// 0.8.0: what the phone sends RBSB-Weather Watch, built from what the phone already has: the
// forecast (the same one the app and widgets show), the warnings the phone currently shows (its
// own filters applied, muted ones left out: Stage 1 decision 6), and the Sun and Moon from the
// phone's own Sun.kt and Moon.kt (the watch runs an identical Moon.kt and cross-checks).
// The format is sync format v1 (the shared `sync` module): SnapshotCodec.encode() refuses anything
// the watch would reject, so a value outside the format's range is sent as missing (null) here,
// never invented or clamped. Plain Kotlin, unit tested.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import io.github.shanebl030glitch.rbsbweather.data.Alert
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Moon
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.data.Sun
import io.github.shanebl030glitch.rbsbweather.sync.ClockFormat
import io.github.shanebl030glitch.rbsbweather.sync.Coordinates
import io.github.shanebl030glitch.rbsbweather.sync.Limits
import io.github.shanebl030glitch.rbsbweather.sync.MinWarningLevel
import io.github.shanebl030glitch.rbsbweather.sync.MoonState
import io.github.shanebl030glitch.rbsbweather.sync.PrecipitationUnit
import io.github.shanebl030glitch.rbsbweather.sync.Ranges
import io.github.shanebl030glitch.rbsbweather.sync.SnapCurrent
import io.github.shanebl030glitch.rbsbweather.sync.SnapDay
import io.github.shanebl030glitch.rbsbweather.sync.SnapHour
import io.github.shanebl030glitch.rbsbweather.sync.SnapPlace
import io.github.shanebl030glitch.rbsbweather.sync.SnapWarning
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.sync.SunTimes
import io.github.shanebl030glitch.rbsbweather.sync.SyncSettings
import io.github.shanebl030glitch.rbsbweather.sync.SyncText
import io.github.shanebl030glitch.rbsbweather.sync.TemperatureUnit
import io.github.shanebl030glitch.rbsbweather.sync.TimeZones
import io.github.shanebl030glitch.rbsbweather.sync.WarningLevel
import io.github.shanebl030glitch.rbsbweather.sync.Wind
import io.github.shanebl030glitch.rbsbweather.sync.WindUnit
import java.security.MessageDigest
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Why a forecast can't be sent (shown in Settings → Galaxy Watch). */
class CantSend(message: String) : Exception(message)

object SnapshotBuilder {
    private val LOCAL_TIME = Regex("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}(:\\d{2})?$")
    private val LOCAL_DATE = Regex("^\\d{4}-\\d{2}-\\d{2}$")

    /**
     * The snapshot for [fc]. [shown] = Watch.alertsFor(place, settings, fc): exactly the warnings the
     * phone shows. [nowMs] is when it is sent (also the moment the Moon is calculated for).
     * Throws [CantSend] when the forecast can't be sent at all (no fetch time, unknown time zone).
     */
    fun build(fc: Forecast, shown: List<Alert>, nowMs: Long, sequence: Long, sourceId: String,
              deviceZone: ZoneId = ZoneId.systemDefault()): Snapshot {
        if (fc.fetchedAt !in Ranges.TIME_MS) throw CantSend("The forecast has no fetch time yet.")
        val zoneName = zoneName(fc, deviceZone, nowMs) ?: throw CantSend("This place's time zone isn't known yet.")
        val zone = ZoneId.of(zoneName)
        val sentAt = maxOf(nowMs, fc.fetchedAt)
        val c = fc.current
        val currentTime = localTime(c.time) ?: throw CantSend("The forecast has no current time.")
        val today = currentTime.take(10)
        val currentHour = currentTime.take(13) + ":00"
        val lat = Coordinates.round3(fc.place.latitude)
        val lon = Coordinates.round3(fc.place.longitude)
        val utcOffset = fc.utcOffsetSeconds.takeIf { it.toLong() in Ranges.UTC_OFFSET_S }
            ?: zone.rules.getOffset(Instant.ofEpochMilli(fc.fetchedAt)).totalSeconds

        val hours = fc.hourly.mapNotNull { h -> localTime(h.time)?.let { it to h } }
            .filter { (t, _) -> t >= currentHour }
            .distinctBy { (t, _) -> t }.sortedBy { (t, _) -> t }
            .take(Limits.MAX_HOURS)
            .map { (t, h) ->
                SnapHour(t, temp(h.temperature), pct(h.precipitationProbability), inR(h.precipitation, Ranges.PRECIPITATION_MM),
                    code(h.weatherCode), wind = null)        // 0.8.0 fetches no hourly wind: the watch uses the current wind
            }
        val days = fc.daily.filter { LOCAL_DATE.matches(it.date) && it.date >= today }
            .distinctBy { it.date }.sortedBy { it.date }
            .take(Limits.MAX_DAYS)
            .map { d ->
                var hi = temp(d.tempMax); var lo = temp(d.tempMin)
                if (hi != null && lo != null && hi < lo) { hi = null; lo = null }      // contradictory: not shown rather than guessed
                SnapDay(d.date, code(d.weatherCode), hi, lo, inR(d.precipitationSum, Ranges.PRECIPITATION_SUM_MM),
                    pct(d.precipitationProbabilityMax), inR(d.windSpeedMax, Ranges.WIND_KMH), inR(d.gustMax, Ranges.GUST_KMH),
                    inR(d.uvIndexMax, Ranges.UV_INDEX), d.sunrise?.let(::localTime), d.sunset?.let(::localTime))
            }
        return Snapshot(
            provider = SyncText.clip(fc.source.ifBlank { "Unknown" }, Limits.PROVIDER),
            fetchedAt = fc.fetchedAt,
            sentAt = sentAt,
            sequence = sequence,
            sourceId = sourceId,
            place = SnapPlace(
                name = SyncText.clip(fc.place.name.ifBlank { "Here" }, Limits.PLACE_NAME),
                latitude = lat, longitude = lon,
                timezone = zoneName,
                utcOffsetSeconds = utcOffset,
                country = SyncText.clip(fc.place.country, Limits.COUNTRY),
                admin1 = SyncText.clip(fc.place.admin1, Limits.ADMIN1),
            ),
            current = SnapCurrent(
                time = currentTime, isDay = c.isDay,
                temperature = temp(c.temperature),
                apparentTemperature = inR(c.apparentTemperature, Ranges.APPARENT_TEMPERATURE),
                humidity = pct(c.humidity), pressure = inR(c.pressure, Ranges.PRESSURE_HPA),
                cloudCover = pct(c.cloudCover), precipitation = inR(c.precipitation, Ranges.PRECIPITATION_MM),
                weatherCode = code(c.weatherCode),
                wind = Wind(inR(c.windSpeed, Ranges.WIND_KMH), inR(c.windGusts, Ranges.GUST_KMH), inR(c.windDirection, Ranges.DIRECTION_DEG)),
            ),
            hourly = hours,
            daily = days,
            warnings = shown.take(Limits.MAX_WARNINGS).map { warning(it) },
            sun = sun(fc.place.latitude, fc.place.longitude, zone, LocalDate.parse(today)),
            moon = moon(nowMs, fc.place.latitude, fc.place.longitude, zone, LocalDate.parse(today)),
        )
    }

    /** The settings the watch follows, from the phone's own (the same names). */
    fun settings(s: Settings, nowMs: Long) = SyncSettings(
        sentAt = nowMs,
        temperatureUnit = TemperatureUnit.valueOf(s.units.temp.name),
        windUnit = WindUnit.valueOf(s.units.wind.name),
        precipitationUnit = PrecipitationUnit.valueOf(s.units.precip.name),
        clock = ClockFormat.valueOf(s.units.clock.name),
        animations = s.animations,
        minWarningLevel = MinWarningLevel.fromWire(s.alerts.minLevel) ?: MinWarningLevel.WATCH,
    )

    /**
     * What the weather in a snapshot says, without the parts that change on every send (send time,
     * sequence, the Moon calculated for the moment of sending). Two snapshots with the same digest
     * carry the same weather, so the second needn't be sent (battery).
     */
    fun contentDigest(s: Snapshot): String {
        val fixed = s.copy(sentAt = s.fetchedAt, sequence = 1, moon = MoonState(s.fetchedAt, 0.0, "-", 0.0, 0.0, 0.0))
        val text = SnapshotCodec.toJsonText(fixed)
        return MessageDigest.getInstance("SHA-256").digest(text.toByteArray()).joinToString("") { "%02x".format(it) }
    }

    /**
     * A real IANA time-zone name for the forecast (the watch refuses anything else; 0.7.x keeps
     * "auto" for My location). In order: the forecast's own zone, the place's saved zone, this
     * phone's zone for My location (when its offset matches the forecast's), then a fixed
     * whole-hour zone (Etc/GMT-13 = UTC+13). Null if none fits.
     */
    fun zoneName(fc: Forecast, deviceZone: ZoneId, nowMs: Long): String? {
        listOf(fc.timezone, fc.place.timezone).firstOrNull { TimeZones.isValid(it) }?.let { return it }
        val offset = fc.utcOffsetSeconds
        if (fc.place.current && TimeZones.isValid(deviceZone.id) &&
            deviceZone.rules.getOffset(Instant.ofEpochMilli(nowMs)).totalSeconds == offset) return deviceZone.id
        if (offset % 3600 == 0) {
            val h = offset / 3600
            val name = when { h == 0 -> "Etc/UTC"; h > 0 -> "Etc/GMT-$h"; else -> "Etc/GMT+${-h}" }
            if (TimeZones.isValid(name)) return name
        }
        return null
    }

    private fun warning(a: Alert): SnapWarning {
        val start = a.onset?.let { ms(it) }
        val end = a.expires?.let { ms(it) }
        return SnapWarning(
            id = SyncText.clip(a.id.ifBlank { "warning" }, Limits.WARNING_ID),
            level = WarningLevel.fromWire(a.level) ?: WarningLevel.MINOR,
            title = SyncText.clip(a.title().ifBlank { "Warning" }, Limits.WARNING_TITLE),
            official = a.official,
            area = SyncText.clip(a.area, Limits.WARNING_AREA),
            start = start,
            end = if (start != null && end != null && end < start) null else end,   // an end before its start isn't sent
            summary = SyncText.clip(a.description.ifBlank { a.headline }, Limits.WARNING_SUMMARY),
            source = SyncText.clip(a.source, Limits.WARNING_SOURCE),
            hazard = SyncText.clip(a.hazard.ifBlank { "other" }, Limits.WARNING_HAZARD),
        )
    }

    private fun ms(seconds: Double): Long? = (seconds * 1000).toLong().takeIf { it in Ranges.TIME_MS }

    private fun sun(lat: Double, lon: Double, zone: ZoneId, day: LocalDate): SunTimes = try {
        val (rise, set) = Sun.riseSet(day, lat, lon, zone)
        SunTimes(rise?.toInstant()?.toEpochMilli()?.takeIf { it in Ranges.TIME_MS }, set?.toInstant()?.toEpochMilli()?.takeIf { it in Ranges.TIME_MS })
    } catch (e: Exception) { SunTimes() }

    /** The Moon exactly as the watch's own fallback reads it (MoonNow): Moon.phase, skyView, moonDays. */
    fun moon(nowMs: Long, lat: Double, lon: Double, zone: ZoneId, today: LocalDate): MoonState {
        val t = Instant.ofEpochMilli(nowMs)
        val p = Moon.phase(t)
        val tilt = try { Moon.skyView(t, lat, lon, zone).rotation } catch (e: Exception) { 0.0 }
        val day = try { Moon.moonDays(lat, lon, zone, today, 1).firstOrNull() } catch (e: Exception) { null }
        val up = day?.alwaysUp == true
        val down = day?.alwaysDown == true && !up
        return MoonState(
            at = nowMs,
            phase = norm360(p.elongation),
            phaseName = SyncText.clip(p.name, Limits.MOON_PHASE_NAME),
            illumination = p.illumination.coerceIn(0.0, 1.0),       // a lit fraction can't be outside 0..1; rounding only
            brightLimb = norm360(p.brightLimb),
            tilt = ((tilt % 360.0 + 540.0) % 360.0) - 180.0,
            rise = day?.rise?.toInstant()?.toEpochMilli()?.takeIf { it in Ranges.TIME_MS },
            set = day?.set?.toInstant()?.toEpochMilli()?.takeIf { it in Ranges.TIME_MS },
            alwaysUp = up, alwaysDown = down,
        )
    }

    private fun norm360(a: Double): Double { val x = ((a % 360.0) + 360.0) % 360.0; return if (x >= 360.0) 0.0 else x }

    private fun localTime(s: String): String? = s.trim().let { t -> if (LOCAL_TIME.matches(t)) t else t.take(16).takeIf { LOCAL_TIME.matches(it) } }
    private fun inR(v: Double?, r: ClosedFloatingPointRange<Double>): Double? = v?.takeIf { it.isFinite() && it in r }
    private fun temp(v: Double?) = inR(v, Ranges.TEMPERATURE)
    private fun pct(v: Double?) = inR(v, Ranges.PERCENT)
    private fun code(v: Int?): Int? = v?.takeIf { it.toLong() in Ranges.WEATHER_CODE }
}
