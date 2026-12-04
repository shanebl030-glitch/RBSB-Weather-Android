// 0.8.0 cross-device test, phone half: the phone's real sync engine (WatchSync + SnapshotBuilder +
// the shared codecs) turns a real Open-Meteo reply into the exact bytes it would hand to Wear OS,
// with fresh times, two warnings (official and the user's own limit) and °F settings. The "Watch
// link" workflow puts these bytes into RBSB-Weather Watch's real receiver on a Wear OS emulator.
// Runs only when the build sets rbsb.payloadDir. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import io.github.shanebl030glitch.rbsbweather.data.Alert
import io.github.shanebl030glitch.rbsbweather.data.Place
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.data.TempUnit
import io.github.shanebl030glitch.rbsbweather.data.UnitPrefs
import io.github.shanebl030glitch.rbsbweather.data.parseForecast
import io.github.shanebl030glitch.rbsbweather.sync.Decoded
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.ui.resource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

class WatchPayloadExport {
    @Test fun exportThePhonesPayloads() = runTest {
        val dir = System.getProperty("rbsb.payloadDir")?.let(::File)
        assumeTrue("only when the build asks for the payloads", dir != null)
        dir!!.mkdirs()
        val now = System.currentTimeMillis()
        val place = Place("Auckland", -36.84846, 174.76333, "New Zealand", "Auckland", "Pacific/Auckland")
        val fc = parseForecast(resource("openmeteo_forecast.json"), place).copy(fetchedAt = now - 2 * 60_000L)
        val shown = listOf(
            Alert("cross-device:1", "MetService", "orange", "Heavy Rain Warning", "Heavy rain", "Heavy rain in the ranges.",
                area = "Auckland", onset = now / 1000.0, expires = now / 1000.0 + 6 * 3600, hazard = "rain"),
            Alert("cross-device:own", "RBSB-Weather", "limit", "My limit: wind over 60 km/h", official = false))
        val sent = mutableMapOf<String, ByteArray>()
        val transport = object : WatchTransport {
            override suspend fun status() = WatchStatus.CONNECTED
            override suspend fun putSnapshot(bytes: ByteArray) { sent["snapshot"] = bytes }
            override suspend fun putSettings(bytes: ByteArray) { sent["settings"] = bytes }
        }
        val settings = Settings(places = listOf(place), selected = place.key, units = UnitPrefs(temp = TempUnit.F))
        val o = WatchSync({ settings }, { fc }, { error("no fetch in this test") }, { _, _, _ -> shown },
            transport, LinkStateStore(Files.createTempDirectory("wl").toFile()), { now }).run(Reason.MANUAL)
        assertTrue(o.message, o.sent)
        val snap = (SnapshotCodec.decode(sent["snapshot"]!!, now) as Decoded.Ok).value
        File(dir, "snapshot.bin").writeBytes(sent["snapshot"]!!)
        File(dir, "settings.bin").writeBytes(sent["settings"]!!)
        // what the watch must end up with, for the device test to compare
        File(dir, "expected.properties").writeText(listOf(
            "fetchedAt=${snap.fetchedAt}", "sourceId=${snap.sourceId}", "sequence=${snap.sequence}",
            "place=${snap.place.name}", "timezone=${snap.place.timezone}", "hours=${snap.hourly.size}", "days=${snap.daily.size}",
            "warnings=${snap.warnings.size}", "temperature=${snap.current.temperature}", "temperatureUnit=F",
            "moonPhase=${snap.moon.phase}", "bytes=${sent["snapshot"]!!.size}").joinToString("\n") + "\n")
        println("REPORT phone payload: ${sent["snapshot"]!!.size} bytes compressed, ${snap.hourly.size} hours, ${snap.daily.size} days, ${snap.warnings.size} warnings")
    }
}
