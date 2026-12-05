// 0.8.0: when the phone fetches and sends to the watch (battery, rate limits, reconnects, the
// watch's refresh requests, settings), with a fake Data Layer. Every payload "sent" is decoded
// exactly as RBSB-Weather Watch decodes it. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import io.github.shanebl030glitch.rbsbweather.data.Alert
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Place
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.data.TempUnit
import io.github.shanebl030glitch.rbsbweather.data.UnitPrefs
import io.github.shanebl030glitch.rbsbweather.data.WatchLinkSettings
import io.github.shanebl030glitch.rbsbweather.data.WeatherException
import io.github.shanebl030glitch.rbsbweather.data.parseForecast
import io.github.shanebl030glitch.rbsbweather.sync.Decoded
import io.github.shanebl030glitch.rbsbweather.sync.Arrival
import io.github.shanebl030glitch.rbsbweather.sync.Ordering
import io.github.shanebl030glitch.rbsbweather.sync.SettingsCodec
import io.github.shanebl030glitch.rbsbweather.sync.Snapshot
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import io.github.shanebl030glitch.rbsbweather.ui.resource
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files
import java.time.Instant

class WatchSyncTest {
    private val place = Place("Auckland", -36.84846, 174.76333, "New Zealand", "Auckland", "Pacific/Auckland")
    private val t0 = Instant.parse("2026-11-14T21:20:00Z").toEpochMilli()
    private val base: Forecast = parseForecast(resource("openmeteo_forecast.json"), place)

    private class FakeTransport(var status: WatchStatus = WatchStatus.CONNECTED) : WatchTransport {
        val snapshots = mutableListOf<ByteArray>()
        val settings = mutableListOf<ByteArray>()
        var failPut = false
        override suspend fun status() = status
        override suspend fun putSnapshot(bytes: ByteArray) { if (failPut) throw IllegalStateException("down"); snapshots += bytes }
        override suspend fun putSettings(bytes: ByteArray) { settings += bytes }
    }

    private inner class Rig(dir: File = Files.createTempDirectory("watchlink").toFile()) {
        var now = t0
        var settings = Settings(places = listOf(place), selected = place.key)
        var cache: Forecast? = base.copy(fetchedAt = t0 - 10 * 60_000L)          // 10 minutes old
        var fetches = 0
        var fetchFails = false
        var shown: List<Alert> = emptyList()
        var online = true
        val transport = FakeTransport()
        val store = LinkStateStore(dir)
        fun sync() = WatchSync({ settings }, { cache }, { p ->
            fetches++
            if (fetchFails) throw WeatherException("offline")
            base.copy(place = p, fetchedAt = now).also { cache = it }
        }, { _, _, _ -> shown }, transport, store, { now }, online = { online })
        suspend fun run(r: Reason, have: Long? = null) = sync().run(r, have)
        /** The last snapshot as the watch decodes it. */
        fun last(): Snapshot = (SnapshotCodec.decode(transport.snapshots.last(), now) as Decoded.Ok).value
    }

    @Test fun `no watch connected - the background refresh does nothing and uses no network`() = runTest {
        val r = Rig(); r.transport.status = WatchStatus.NOT_CONNECTED
        r.cache = null
        val o = r.run(Reason.PERIODIC)
        assertFalse(o.sent); assertEquals(0, r.fetches); assertTrue(r.transport.snapshots.isEmpty())
        r.transport.status = WatchStatus.WATCH_WITHOUT_APP
        r.run(Reason.PERIODIC)
        assertEquals(0, r.fetches); assertTrue(r.transport.snapshots.isEmpty())
    }

    @Test fun `Wear OS missing on the phone - nothing is fetched or sent`() = runTest {
        val r = Rig(); r.transport.status = WatchStatus.UNAVAILABLE
        for (reason in Reason.values()) r.run(reason)
        assertEquals(0, r.fetches); assertTrue(r.transport.snapshots.isEmpty())
    }

    @Test fun `sending turned off - nothing happens`() = runTest {
        val r = Rig(); r.settings = r.settings.copy(watchLink = WatchLinkSettings(enabled = false))
        for (reason in Reason.values()) r.run(reason)
        assertEquals(0, r.fetches); assertTrue(r.transport.snapshots.isEmpty() && r.transport.settings.isEmpty())
    }

    @Test fun `background refresh - fresh weather is sent once, then not again`() = runTest {
        val r = Rig()
        assertTrue(r.run(Reason.PERIODIC).sent)
        assertEquals(0, r.fetches)                                 // 10 minutes old: no fetch at the 60-minute setting
        assertEquals(1, r.transport.snapshots.size)
        assertEquals(1, r.transport.settings.size)
        r.now += 20 * 60_000L
        val o = r.run(Reason.PERIODIC)
        assertFalse(o.sent); assertEquals("The watch already has this weather.", o.message)
        assertEquals(1, r.transport.snapshots.size); assertEquals(1, r.transport.settings.size)
    }

    @Test fun `background refresh fetches when the weather is older than the chosen interval`() = runTest {
        for (interval in WatchLinkSettings.INTERVALS) {
            val r = Rig(); r.settings = r.settings.copy(watchLink = WatchLinkSettings(true, interval))
            r.cache = base.copy(fetchedAt = t0 - (interval - 10) * 60_000L)
            r.run(Reason.PERIODIC); assertEquals("$interval: not yet due", 0, r.fetches)
            r.cache = base.copy(fetchedAt = t0 - interval * 60_000L)
            assertTrue(r.run(Reason.PERIODIC).fetched); assertEquals(1, r.fetches)
            assertEquals(t0, r.last().fetchedAt)
        }
    }

    @Test fun `each new send counts up, and the watch's ordering accepts it as newer`() = runTest {
        val r = Rig()
        r.run(Reason.PERIODIC)
        val first = r.last()
        r.now += 2 * 60_000L
        r.cache = base.copy(fetchedAt = r.now, current = base.current.copy(temperature = 30.0))
        r.run(Reason.FORECAST)
        val second = r.last()
        assertEquals(first.sequence + 1, second.sequence)
        assertEquals(first.sourceId, second.sourceId)
        assertEquals(Arrival.NEWER, Ordering.compare(second, first))
    }

    @Test fun `when the watch reconnects the latest weather is sent again, without fetching`() = runTest {
        val r = Rig()
        r.run(Reason.PERIODIC)
        val a = r.last()
        r.now += 5 * 60_000L
        val o = r.run(Reason.RECONNECT)
        assertTrue(o.sent); assertEquals(0, r.fetches)
        val b = r.last()
        assertEquals(a.fetchedAt, b.fetchedAt)
        assertEquals(Arrival.NEWER, Ordering.compare(b, a))     // same weather, higher sequence: the watch takes it
        assertEquals(2, r.transport.settings.size)                       // settings again too
    }

    @Test fun `a reconnect after a long time away fetches first`() = runTest {
        val r = Rig(); r.cache = base.copy(fetchedAt = t0 - 3 * 3_600_000L)
        assertTrue(r.run(Reason.RECONNECT).fetched)
        assertEquals(t0, r.last().fetchedAt)
    }

    @Test fun `at 15 minutes the background run allows 2 minutes' grace, never fetching 10 minutes apart`() = runTest {
        val r = Rig(); r.settings = r.settings.copy(watchLink = io.github.shanebl030glitch.rbsbweather.data.WatchLinkSettings(true, 15))
        r.cache = base.copy(fetchedAt = t0 - 11 * 60_000L)
        assertFalse(r.run(Reason.PERIODIC).fetched)
        r.cache = base.copy(fetchedAt = t0 - 13 * 60_000L)
        assertTrue(r.run(Reason.PERIODIC).fetched)
    }

    @Test fun `a reconnect with no network sends what the phone has without trying to fetch`() = runTest {
        // 0.8.2: Wear OS reconnects can happen while the phone is offline: the cached weather still goes
        val r = Rig(); r.cache = base.copy(fetchedAt = t0 - 3 * 3_600_000L); r.online = false
        val o = r.run(Reason.RECONNECT)
        assertTrue(o.sent); assertFalse(o.fetched); assertEquals(0, r.fetches)
        assertEquals(t0 - 3 * 3_600_000L, r.last().fetchedAt)
    }

    @Test fun `refresh requests from the watch fetch at most once every 10 minutes`() = runTest {
        val r = Rig(); r.cache = base.copy(fetchedAt = t0 - 50 * 60_000L)
        assertTrue(r.run(Reason.WATCH_REQUEST, have = t0 - 50 * 60_000L).fetched)
        assertEquals(1, r.fetches); assertEquals(1, r.transport.snapshots.size)
        // the weather ages; a second request 5 minutes later doesn't fetch again
        r.now += 5 * 60_000L; r.cache = base.copy(fetchedAt = t0 - 50 * 60_000L)
        val o = r.run(Reason.WATCH_REQUEST, have = t0)
        assertFalse(o.fetched); assertEquals(1, r.fetches)
        // 10 minutes after the first: fetches again
        r.now = t0 + 10 * 60_000L
        assertTrue(r.run(Reason.WATCH_REQUEST, have = t0).fetched); assertEquals(2, r.fetches)
    }

    @Test fun `a request from a watch that already has the latest weather sends nothing new`() = runTest {
        val r = Rig(); r.cache = base.copy(fetchedAt = t0 - 9 * 60_000L)       // under 10 minutes old
        r.run(Reason.PERIODIC)
        val o = r.run(Reason.WATCH_REQUEST, have = r.cache!!.fetchedAt)
        assertFalse(o.fetched)                                    // 9 minutes old: no fetch for a watch request
        assertFalse(o.sent)
        assertEquals(1, r.transport.snapshots.size)
        // a watch with older weather is sent what the phone has
        assertTrue(r.run(Reason.WATCH_REQUEST, have = r.cache!!.fetchedAt - 1).sent)
    }

    @Test fun `Send to watch now fetches at most once a minute, and always sends`() = runTest {
        val r = Rig()
        assertTrue(r.run(Reason.MANUAL).fetched)
        r.now += 30_000L
        val o = r.run(Reason.MANUAL)
        assertFalse(o.fetched); assertTrue(o.sent)
        assertEquals(1, r.fetches); assertEquals(2, r.transport.snapshots.size)
        r.now += 31_000L
        assertTrue(r.run(Reason.MANUAL).fetched)
    }

    @Test fun `with no watch connected a new forecast is still left ready for it`() = runTest {
        val r = Rig(); r.transport.status = WatchStatus.NOT_CONNECTED
        val o = r.run(Reason.FORECAST)
        assertTrue(o.sent); assertTrue(o.message.startsWith("Ready for the watch"))
        assertEquals(0, r.fetches)
    }

    @Test fun `settings are sent when they change, and only then`() = runTest {
        val r = Rig()
        r.run(Reason.PERIODIC)
        r.run(Reason.SETTINGS)
        assertEquals(1, r.transport.settings.size)
        r.settings = r.settings.copy(units = UnitPrefs(temp = TempUnit.F))
        r.run(Reason.SETTINGS)
        assertEquals(2, r.transport.settings.size)
        val ss = (SettingsCodec.decode(r.transport.settings.last(), r.now) as Decoded.Ok).value
        assertEquals("F", ss.temperatureUnit.name)
        assertEquals(1, r.transport.snapshots.size)                // the weather itself didn't change
    }

    @Test fun `changed warnings are sent without a new fetch`() = runTest {
        val r = Rig()
        r.run(Reason.PERIODIC)
        r.shown = listOf(Alert("metservice:9", "MetService", "red", "Red Wind Warning"))
        assertTrue(r.run(Reason.CHECKS).sent)
        assertEquals(0, r.fetches)
        assertEquals("Red Wind Warning", r.last().warnings.single().title)
    }

    @Test fun `a failed fetch still sends the weather the phone has, and says so`() = runTest {
        val r = Rig(); r.fetchFails = true
        val o = r.run(Reason.MANUAL)
        assertTrue(o.sent); assertFalse(o.fetched)
        assertTrue(o.message, o.message.contains("couldn't refresh"))
        r.cache = null
        val p = Rig().also { it.fetchFails = true; it.cache = null }
        val o2 = p.run(Reason.MANUAL)
        assertFalse(o2.sent); assertTrue(o2.message.startsWith("No weather to send yet"))
    }

    @Test fun `if Wear OS refuses the item, nothing is recorded as sent`() = runTest {
        val r = Rig(); r.transport.failPut = true
        assertFalse(r.run(Reason.PERIODIC).sent)
        r.transport.failPut = false
        assertTrue(r.run(Reason.PERIODIC).sent)                    // tried again next time, not skipped as "already sent"
    }

    @Test fun `the count and identity survive a restart, and a damaged file starts afresh`() = runTest {
        val dir = Files.createTempDirectory("watchlink").toFile()
        val a = Rig(dir); a.run(Reason.PERIODIC)
        val first = a.last()
        val b = Rig(dir); b.cache = base.copy(fetchedAt = t0, current = base.current.copy(temperature = 1.0)); b.run(Reason.FORECAST)
        assertEquals(first.sourceId, b.last().sourceId)
        assertEquals(first.sequence + 1, b.last().sequence)
        File(dir, "watch-link.json").writeText("{ not json")
        val c = Rig(dir); c.run(Reason.PERIODIC)
        assertNotEquals(first.sourceId, c.last().sourceId)
        assertEquals(1L, c.last().sequence)
        assertEquals(Arrival.NEWER, Ordering.compare(c.last(), first))   // the watch takes the new install's weather
    }
}
