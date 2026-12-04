// 0.8.0 cross-device test, watch half (runs inside RBSB-Weather Watch's own tests on a Wear OS
// emulator; the "Watch link" workflow in RBSB-Weather-Android copies it in). The exact bytes the
// phone's sync engine produced are written to the real Data Layer with the phone's own write call
// (DataLayerWrite, copied unchanged from the phone app), then must come through the watch app's
// real receiver (listener or start-up read -> Inbox -> WeatherStore) unchanged.
// Results go to files/datalayer/phone-results.txt for the CI log. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.datalayer

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.google.android.gms.wearable.Wearable
import io.github.shanebl030glitch.rbsbweather.ui.WeatherRepository
import io.github.shanebl030glitch.rbsbweather.sync.SyncFormat
import io.github.shanebl030glitch.rbsbweather.sync.TemperatureUnit
import io.github.shanebl030glitch.rbsbweather.watchlink.DataLayerWrite
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.util.Properties

@RunWith(AndroidJUnit4::class)
class PhonePayloadDeviceTest {
    private val ctx = InstrumentationRegistry.getInstrumentation().targetContext
    private val dir = File("/data/local/tmp/rbsb-phone")
    private val results = mutableListOf<String>()
    private fun note(s: String) { results += s; android.util.Log.i("RBSBSync", "PHONE PAYLOAD TEST $s") }

    private fun waitFor(ms: Long, cond: () -> Boolean): Long? {
        val t0 = System.currentTimeMillis()
        while (System.currentTimeMillis() - t0 < ms) { if (cond()) return System.currentTimeMillis() - t0; Thread.sleep(100) }
        return null
    }

    @Test fun thePhonesBytesThroughTheWatchsReceiver() = runBlocking {
        val expected = Properties().apply { File(dir, "expected.properties").inputStream().use { load(it) } }
        val snapshotBytes = File(dir, "snapshot.bin").readBytes()
        val settingsBytes = File(dir, "settings.bin").readBytes()
        val store = WeatherRepository.store(ctx)
        store.clear()
        try {
            val client = Wearable.getDataClient(ctx)
            DataLayerWrite.put(client, SyncFormat.PATH_SETTINGS, settingsBytes, urgent = false)
            DataLayerWrite.put(client, SyncFormat.PATH_SNAPSHOT, snapshotBytes, urgent = true)
            note("WRITTEN: ${snapshotBytes.size} + ${settingsBytes.size} bytes with the phone's DataLayerWrite")
            val live = waitFor(20_000) { store.snapshot()?.sourceId == expected.getProperty("sourceId") }
            note(if (live != null) "LISTENER DELIVERY: yes, $live ms" else "LISTENER DELIVERY: no within 20 s (same-device delivery isn't guaranteed); using the start-up read")
            if (live == null) PhoneLink.readStoredItems(ctx)
            val s = store.snapshot()
            assertNotNull("the watch saved the phone's snapshot", s)
            s!!
            assertEquals(expected.getProperty("sourceId"), s.sourceId)
            assertEquals(expected.getProperty("fetchedAt").toLong(), s.fetchedAt)
            assertEquals(expected.getProperty("sequence").toLong(), s.sequence)
            assertEquals(expected.getProperty("place"), s.place.name)
            assertEquals(expected.getProperty("timezone"), s.place.timezone)
            assertEquals(expected.getProperty("hours").toInt(), s.hourly.size)
            assertEquals(expected.getProperty("days").toInt(), s.daily.size)
            assertEquals(expected.getProperty("warnings").toInt(), s.warnings.size)
            assertEquals(expected.getProperty("temperature"), s.current.temperature.toString())
            assertEquals(expected.getProperty("moonPhase").toDouble(), s.moon.phase, 1e-9)
            note("SNAPSHOT: saved unchanged (${s.place.name}, ${s.hourly.size} hours, ${s.daily.size} days, ${s.warnings.size} warnings, sequence ${s.sequence})")
            if (store.settings()?.temperatureUnit != TemperatureUnit.F) PhoneLink.readStoredItems(ctx)
            assertEquals(TemperatureUnit.F, store.settings()?.temperatureUnit)
            note("SETTINGS: applied (°F)")
            // the same bytes again are a duplicate: nothing changes
            DataLayerWrite.put(client, SyncFormat.PATH_SNAPSHOT, snapshotBytes, urgent = true)
            PhoneLink.readStoredItems(ctx)
            assertEquals(expected.getProperty("fetchedAt").toLong(), store.snapshot()!!.fetchedAt)
            note("DUPLICATE: the same item again changed nothing")
            assertTrue(true)
        } finally {
            // the snapshot stays for the workflow's look at the watch screen; the emulator is thrown away after
            File(ctx.filesDir, "datalayer").apply { mkdirs() }.resolve("phone-results.txt").writeText(results.joinToString("\n") + "\n")
        }
    }
}
