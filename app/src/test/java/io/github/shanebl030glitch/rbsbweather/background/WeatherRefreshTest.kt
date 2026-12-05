// 0.8.1: the background weather refresh (Shane, 5 Dec 2026: the widget took a long time to update
// after unlocking, and the watch should get new weather while the phone is locked).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.background

import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import androidx.test.core.app.ApplicationProvider
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.SynchronousExecutor
import androidx.work.testing.WorkManagerTestInitHelper
import io.github.shanebl030glitch.rbsbweather.AppGraph
import io.github.shanebl030glitch.rbsbweather.data.AUCKLAND
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.ForecastCache
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.data.parseForecast
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeatherRefreshTest {
    private val app get() = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val min = 60_000L
    private fun fc(fetchedAt: Long): Forecast =
        parseForecast(javaClass.classLoader!!.getResourceAsStream("openmeteo_forecast.json")!!.bufferedReader().readText(), AUCKLAND)
            .copy(place = AUCKLAND, fetchedAt = fetchedAt)

    private fun settings(s: Settings) {
        val g = AppGraph.get(app)
        g.liveSettings = null
        g.store.save(s.toJson().toString())
    }
    private fun saveForecast(f: Forecast) = ForecastCache(File(app.filesDir, "forecasts")).save(f)

    @Before fun setUp() {
        // AppGraph is one object per process; Robolectric gives every test a new app with new folders,
        // so start each test with a graph built on this test's app (its forecast cache and settings)
        AppGraph::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
        WorkManagerTestInitHelper.initializeTestWorkManager(app,
            Configuration.Builder().setExecutor(SynchronousExecutor()).setMinimumLoggingLevel(android.util.Log.DEBUG).build())
        File(app.filesDir, "forecasts").deleteRecursively()
        File(app.filesDir, "refresh-log.txt").delete()
        app.getSharedPreferences("rbsb-refresh", Context.MODE_PRIVATE).edit().clear().commit()
    }
    @After fun tearDown() {
        settings(Settings())
        AppGraph::class.java.getDeclaredField("instance").apply { isAccessible = true }.set(null, null)
    }

    /** Robolectric's alarm record: a getter in newer versions, a field in older ones. */
    private fun prop(o: Any, getter: String, field: String): Any? =
        try { o.javaClass.getMethod(getter).invoke(o) } catch (e: NoSuchMethodException) {
            o.javaClass.getField(field).get(o)
        }

    @Test fun theIntervalFollowsTheRefreshSetting() {
        assertEquals(60 * min, WeatherRefresh.intervalMs(Settings(refreshMinutes = 0)))      // "only when I pull down": hourly, as the widget did
        assertEquals(15 * min, WeatherRefresh.intervalMs(Settings(refreshMinutes = 15)))
        assertEquals(30 * min, WeatherRefresh.intervalMs(Settings(refreshMinutes = 30)))
        assertEquals(120 * min, WeatherRefresh.intervalMs(Settings(refreshMinutes = 120)))
    }

    @Test fun dueWhenTheForecastIsAsOldAsTheIntervalAllowingForEarlyAlarms() {
        val s = Settings(refreshMinutes = 30)
        val now = 1_800_000_000_000L
        assertTrue(WeatherRefresh.due(s, null, now))                                   // nothing saved yet
        assertTrue(WeatherRefresh.due(s, fc(0L), now))
        assertTrue(WeatherRefresh.due(s, fc(now - 31 * min), now))
        assertTrue(WeatherRefresh.due(s, fc(now - 29 * min), now))                     // within 2 minutes of due
        assertFalse(WeatherRefresh.due(s, fc(now - 20 * min), now))
        assertFalse(WeatherRefresh.due(s, fc(now), now))
    }

    @Test fun theNextAlarmIsWhenTheWeatherIsDueButNeverSoonerThanFiveMinutes() {
        val s = Settings(refreshMinutes = 60)
        val now = 1_800_000_000_000L
        assertEquals(60 * min, WeatherRefresh.delayMs(s, fc(now), now))                // just fetched: in an hour
        assertEquals(20 * min, WeatherRefresh.delayMs(s, fc(now - 40 * min), now))
        assertEquals(WeatherRefresh.MIN_DELAY_MS, WeatherRefresh.delayMs(s, fc(now - 3 * 60 * min), now))   // overdue (a fetch failed): retry in 5
        assertEquals(WeatherRefresh.MIN_DELAY_MS, WeatherRefresh.delayMs(s, null, now))
    }

    @Test fun anAllowWhileIdleAlarmIsSetForTheWidgetsPlaceAndNoneWithoutAPlace() {
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        settings(Settings())
        assertNull(WeatherRefresh.schedule(app))
        assertNull(shadowOf(am).nextScheduledAlarm)

        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 30))
        saveForecast(fc(System.currentTimeMillis() - 10 * min))
        val delay = WeatherRefresh.schedule(app)!!
        assertTrue("about 20 minutes: $delay", delay in 19 * min..21 * min)
        val alarm = shadowOf(am).nextScheduledAlarm
        assertNotNull(alarm)
        val type = prop(alarm!!, "getType", "type"); val idle = prop(alarm, "isAllowWhileIdle", "allowWhileIdle")
        val at = (prop(alarm, "getTriggerAtMs", "triggerAtTime") as Number).toLong()
        val seen = "type=$type allowWhileIdle=$idle at=$at elapsed=${SystemClock.elapsedRealtime()} delay=$delay"
        assertEquals(seen, AlarmManager.ELAPSED_REALTIME_WAKEUP, (type as Number).toInt())
        assertEquals(seen, true, idle)
        assertTrue(seen, Math.abs(at - (SystemClock.elapsedRealtime() + delay)) < 5_000)
        val target = shadowOf(prop(alarm, "getOperation", "operation") as android.app.PendingIntent).savedIntent
        assertEquals(RefreshAlarmReceiver::class.java.name, target.component!!.className)
        assertEquals(WeatherRefresh.ACTION_ALARM, target.action)

        // setting it again replaces it (one alarm, never a pile of them)
        WeatherRefresh.schedule(app); WeatherRefresh.schedule(app)
        assertEquals(1, shadowOf(am).scheduledAlarms.size)

        // the place removed: the alarm is cancelled
        settings(Settings())
        WeatherRefresh.schedule(app)
        assertEquals(0, shadowOf(am).scheduledAlarms.size)
    }

    @Test fun theAlarmStartsTheRefreshJobWithANetworkConstraint() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 30))
        saveForecast(fc(System.currentTimeMillis()))          // fresh, so the job (run at once here) doesn't fetch
        RefreshAlarmReceiver().onReceive(app, Intent(app, RefreshAlarmReceiver::class.java).setAction(WeatherRefresh.ACTION_ALARM))
        val infos = WorkManager.getInstance(app).getWorkInfosByTag(WeatherRefresh.TAG).get()
        assertEquals(1, infos.size)
        assertEquals(NetworkType.CONNECTED, infos[0].constraints.requiredNetworkType)
        // the job needs a network: with the test's network constraint met it runs and logs what it did
        val wd = WorkManagerTestInitHelper.getTestDriver(app)!!
        wd.setAllConstraintsMet(infos[0].id)
        // the worker is a coroutine (Dispatchers.IO): wait for it to finish
        var state = WorkManager.getInstance(app).getWorkInfoById(infos[0].id).get()!!.state
        val until = System.currentTimeMillis() + 15_000
        while (!state.isFinished && System.currentTimeMillis() < until) {
            Thread.sleep(50); shadowOf(android.os.Looper.getMainLooper()).idle()
            state = WorkManager.getInstance(app).getWorkInfoById(infos[0].id).get()!!.state
        }
        assertEquals(WorkInfo.State.SUCCEEDED, state)
        assertTrue(WeatherRefresh.lastLines(app, 5).joinToString().contains("background refresh: not due"))
        // a stray broadcast with another action does nothing
        RefreshAlarmReceiver().onReceive(app, Intent("something.else"))
        assertEquals(1, WorkManager.getInstance(app).getWorkInfosByTag(WeatherRefresh.TAG).get().size)
    }

    @Test fun refreshIfDueFetchesOnlyWhenDueAndRedrawsTheWidgetsBeforeReturning() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 30))
        val now = System.currentTimeMillis()
        var fetched = 0; var redrawn = 0; var handed = 0
        val order = mutableListOf<String>()
        val fetch = { p: io.github.shanebl030glitch.rbsbweather.data.Place -> fetched++; order += "fetch"; fc(now).also { saveForecast(it) } }
        val redraw = { _: Context -> redrawn++; order += "widget"; Unit }
        val handOff = { _: Context -> handed++; order += "watch"; "handed to Wear OS (test)" }

        saveForecast(fc(now - 10 * min))
        assertTrue(WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw, handOff = handOff).startsWith("not due"))
        assertEquals(0, fetched); assertEquals(0, redrawn); assertEquals(0, handed)

        saveForecast(fc(now - 45 * min))
        assertEquals("fetched", WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw, handOff = handOff))
        assertEquals(1, fetched); assertEquals(1, redrawn)
        // 0.8.2: the watch gets the new weather in the same call, straight after it's saved, before returning
        assertEquals(1, handed)
        assertEquals(listOf("fetch", "watch", "widget"), order)
        assertTrue(WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw, handOff = handOff).startsWith("not due"))   // now fresh
        assertEquals(1, fetched); assertEquals(1, handed)

        saveForecast(fc(now - 45 * min))
        val failed = WeatherRefresh.refreshIfDue(app, { throw RuntimeException("offline") }, { now }, redraw, handOff = handOff)
        assertEquals("fetch failed: offline", failed)
        assertEquals(1, redrawn); assertEquals(1, handed)                              // nothing new to draw or send

        settings(Settings())
        assertEquals("no place", WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw, handOff = handOff))
    }

    @Test fun eachStepOfARefreshIsLoggedSeparatelyWithSecondsAndWithoutWeatherOrPlace() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 15))
        val now = System.currentTimeMillis()
        saveForecast(fc(now - 20 * min))
        WeatherRefresh.refreshIfDue(app, { fc(now).also { saveForecast(it) } }, { now }, { _: Context -> "updated (1 on the home screen)" },
            trigger = WeatherRefresh.TRIGGER_ALARM, handOff = { _: Context -> "handed to Wear OS for the watch (watch connected; not a confirmation that the watch received it)" })
        val log = WeatherRefresh.lastLines(app, 10)
        val steps = listOf("refresh started [alarm job]", "weather provider: OK, Open-Meteo", "saved on the phone: weather from",
            "watch: handed to Wear OS", "widget: updated (1 on the home screen)")
        var at = -1
        for (step in steps) {                                                           // each step once, in this order
            val i = log.indexOfFirst { it.contains(step) }
            assertTrue("missing or out of order: $step in $log", i > at); at = i
        }
        assertTrue(log.all { Regex("^\\d{1,2} \\w{3} \\d\\d:\\d\\d:\\d\\d  ").containsMatchIn(it) })      // time to the second
        assertFalse(log.any { it.contains("Auckland") || it.contains("°") })
    }

    @Test fun aFailedFetchIsRetriedIn5Then10Then15MinutesAndASuccessResetsIt() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 30))
        val now = System.currentTimeMillis()
        val s = Settings(places = listOf(AUCKLAND), refreshMinutes = 30)
        assertEquals(5 * min, WeatherRefresh.retryDelayMs(1, 30 * min))
        assertEquals(10 * min, WeatherRefresh.retryDelayMs(2, 30 * min))
        assertEquals(15 * min, WeatherRefresh.retryDelayMs(3, 30 * min))
        assertEquals(15 * min, WeatherRefresh.retryDelayMs(9, 30 * min))
        assertEquals(15 * min, WeatherRefresh.retryDelayMs(9, 15 * min))                 // never longer than the interval
        assertEquals(10 * min, WeatherRefresh.delayMs(s, fc(now - 3 * 60 * min), now, failures = 2))
        saveForecast(fc(now - 45 * min))
        // a minute apart (0.8.3: a failure isn't retried within a minute by another job)
        repeat(3) { i -> WeatherRefresh.refreshIfDue(app, { throw RuntimeException("offline") }, { now + i * 61_000L }, { _: Context -> Unit }, handOff = { _: Context -> "" }) }
        assertEquals(3, WeatherRefresh.failures(app))
        assertTrue(WeatherRefresh.lastLines(app, 1).single().contains("failure 3 in a row, next try in about 15 min"))
        WeatherRefresh.refreshIfDue(app, { fc(now).also { saveForecast(it) } }, { now + 4 * 61_000L }, { _: Context -> Unit }, handOff = { _: Context -> "" })
        assertEquals(0, WeatherRefresh.failures(app))
    }

    @Test fun theWatchIntervalShortensTheBackgroundRefreshOnlyWhileAWatchIsConnected() {
        val s = Settings(refreshMinutes = 30, watchLink = io.github.shanebl030glitch.rbsbweather.data.WatchLinkSettings(true, 15))
        assertEquals(30 * min, WeatherRefresh.intervalMs(s))                            // no watch: the phone's own setting, no extra data
        assertEquals(15 * min, WeatherRefresh.intervalMs(s, watchConnected = true))
        assertEquals(30 * min, WeatherRefresh.intervalMs(s.copy(watchLink = s.watchLink.copy(enabled = false)), watchConnected = true))
        assertEquals(15 * min, WeatherRefresh.intervalMs(s.copy(refreshMinutes = 15, watchLink = s.watchLink.copy(intervalMinutes = 60)), true))
        assertEquals(15 * min, WeatherRefresh.intervalMs(s.copy(refreshMinutes = 0), true))   // "only when I pull down" with a watch at 15
        val now = System.currentTimeMillis()
        assertTrue(WeatherRefresh.due(s, fc(now - 14 * min), now, watchConnected = true))   // 2 minutes' grace for early alarms
        assertFalse(WeatherRefresh.due(s, fc(now - 14 * min), now, watchConnected = false))
    }

    @Test fun theAlarmIsExactOnlyWhenTheBatteryIsUnrestricted() {
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 15))
        saveForecast(fc(System.currentTimeMillis()))
        WeatherRefresh.schedule(app)                                                     // optimised (the default): inexact
        assertTrue(WeatherRefresh.lastLines(app, 1).single().contains("Android may delay it: battery optimised"))
        assertEquals(1, shadowOf(am).scheduledAlarms.size)
        // "Unrestricted": exempt from battery optimisation, so an exact allow-while-idle alarm, with no extra permission
        val pm = app.getSystemService(Context.POWER_SERVICE) as android.os.PowerManager
        shadowOf(pm).setIgnoringBatteryOptimizations(app.packageName, true)
        try { org.robolectric.shadows.ShadowAlarmManager::class.java.getMethod("setCanScheduleExactAlarms", Boolean::class.javaPrimitiveType).invoke(null, true) } catch (e: NoSuchMethodException) { }
        app.getSharedPreferences("rbsb-refresh", Context.MODE_PRIVATE).edit().clear().commit()  // log the new kind of alarm
        WeatherRefresh.schedule(app)
        assertTrue(WeatherRefresh.lastLines(app, 1).single(), WeatherRefresh.lastLines(app, 1).single().contains("exact: battery Unrestricted"))
        val alarm = shadowOf(am).peekNextScheduledAlarm()!!                             // peek: getNextScheduledAlarm() removes it
        assertEquals(true, prop(alarm, "isAllowWhileIdle", "allowWhileIdle"))
        assertEquals(1, shadowOf(am).scheduledAlarms.size)                              // replaced, not added
    }

    // 0.8.3 (Shane's phone log, 6 Dec 2026): the refresh alarm and the watch link's own job started in the
    // same second and both downloaded. One download, then reuse, whichever comes first.
    @Test fun theAlarmJobAndTheWatchLinkNeverDownloadTheSameWeatherTwice() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 15))
        val downloads = java.util.concurrent.atomic.AtomicInteger()
        val slowFetch = { _: io.github.shanebl030glitch.rbsbweather.data.Place ->
            downloads.incrementAndGet(); Thread.sleep(400); fc(System.currentTimeMillis()).also { saveForecast(it) } }
        for (alarmFirst in listOf(true, false)) {
            downloads.set(0)
            saveForecast(fc(System.currentTimeMillis() - 20 * min))                     // due for both
            var watchGot: Forecast? = null; var alarm = ""
            val a = Thread { alarm = WeatherRefresh.refreshIfDue(app, slowFetch, redraw = { _: Context -> Unit }, handOff = { _: Context -> "test" }) }
            val w = Thread { watchGot = WeatherRefresh.fetchShared(app, AUCKLAND, fetch = slowFetch) }
            if (alarmFirst) { a.start(); Thread.sleep(100); w.start() } else { w.start(); Thread.sleep(100); a.start() }
            a.join(5000); w.join(5000)
            assertEquals("one download (alarm first: $alarmFirst)", 1, downloads.get())
            assertEquals(WeatherRefresh.lastLines(app, 1).isNotEmpty(), true)
            if (alarmFirst) {
                assertEquals("fetched", alarm)
                assertTrue(WeatherRefresh.lastLines(app, 20).any { it.contains("weather reused [watch link]") && it.contains("no new request") })
            } else assertTrue(alarm, alarm.startsWith("not due"))                       // the watch link's download is reused
            assertTrue(watchGot != null && watchGot!!.fetchedAt == AppGraph.get(app).repo.cached(AUCKLAND)!!.fetchedAt)
        }
    }

    @Test fun theWatchLinkDownloadsWhenTheWeatherIsOlderThanTwoMinutes() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 15))
        val now = System.currentTimeMillis()
        var downloads = 0
        val fetch = { _: io.github.shanebl030glitch.rbsbweather.data.Place -> downloads++; fc(now).also { saveForecast(it) } }
        saveForecast(fc(now - 90_000L))
        WeatherRefresh.fetchShared(app, AUCKLAND, fetch = fetch, now = { now })
        assertEquals(0, downloads)                                                       // 90 s old: reused
        saveForecast(fc(now - 3 * min))
        WeatherRefresh.fetchShared(app, AUCKLAND, fetch = fetch, now = { now })
        assertEquals(1, downloads)
        assertTrue(WeatherRefresh.lastLines(app, 3).any { it.contains("refresh started [watch link]") })
        assertTrue(WeatherRefresh.lastLines(app, 3).any { it.contains("weather provider: OK") && it.contains("0 requests sent") })  // a fake fetch sends none
    }

    @Test fun aFailedFetchIsLoggedWholeAndCleaned() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 15))
        val now = System.currentTimeMillis()
        saveForecast(fc(now - 20 * min))
        val msg = "Couldn't get the weather. Tomorrow.io: Couldn't reach the weather service (https://api.tomorrow.io/v4/x?apikey=SECRETKEY123&location=-36.85,174.76).  ·  " +
            "Open-Meteo: The weather service took too long to answer.  ·  MET Norway: The weather service had a problem (HTTP 503)."
        val r = WeatherRefresh.refreshIfDue(app, { throw io.github.shanebl030glitch.rbsbweather.data.WeatherException(msg) }, { now }, { _: Context -> Unit }, handOff = { _: Context -> "" })
        val line = WeatherRefresh.lastLines(app, 1).single()
        assertTrue(line, line.contains("Open-Meteo: The weather service took too long to answer.") && line.contains("MET Norway: The weather service had a problem (HTTP 503)."))
        assertFalse(line.contains("SECRETKEY123") || line.contains("-36.85") || line.contains("https://"))
        assertTrue(line.contains("failure 1 in a row"))
        assertTrue(r.contains("MET Norway") && !r.contains("SECRETKEY123"))
    }

    @Test fun aJobThatWaitedOnAFailedDownloadDoesNotRetryInTheSameMoment() {
        // 0.8.3: the emulator's offline round showed two failed attempts in the same second
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 15))
        val now = System.currentTimeMillis()
        saveForecast(fc(now - 20 * min))
        var tries = 0
        val failing = { _: io.github.shanebl030glitch.rbsbweather.data.Place -> tries++; throw io.github.shanebl030glitch.rbsbweather.data.WeatherException("No internet connection.") }
        WeatherRefresh.refreshIfDue(app, failing, { now }, { _: Context -> Unit }, handOff = { _: Context -> "" })
        assertTrue(WeatherRefresh.refreshIfDue(app, failing, { now + 5_000 }, { _: Context -> Unit }, handOff = { _: Context -> "" }).startsWith("not retried"))
        try { WeatherRefresh.fetchShared(app, AUCKLAND, fetch = failing, now = { now + 5_000 }); fail() } catch (e: io.github.shanebl030glitch.rbsbweather.data.WeatherException) { }
        assertEquals(1, tries)
        WeatherRefresh.refreshIfDue(app, failing, { now + 70_000 }, { _: Context -> Unit }, handOff = { _: Context -> "" })
        assertEquals(2, tries)                                                          // a minute later it tries again
    }

    @Test fun theNextRefreshIsLoggedOnlyWhenItsTimeMoves() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 15))
        saveForecast(fc(System.currentTimeMillis()))
        WeatherRefresh.schedule(app); WeatherRefresh.schedule(app); WeatherRefresh.schedule(app)
        val lines = WeatherRefresh.lastLines(app, 10).filter { it.contains("scheduled: next refresh") }
        assertEquals(1, lines.size)
        assertTrue(lines[0].contains("every 15 min"))
        assertTrue(WeatherRefresh.nextAt(app) > System.currentTimeMillis() + 10 * min)
    }

    @Test fun aWidgetUpdateStartsTheJobInsteadOfDownloadingInItsBroadcast() {
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 30))
        saveForecast(fc(System.currentTimeMillis() - 10 * min))
        assertFalse(WeatherRefresh.enqueueIfDue(app))                                   // fresh: nothing to do
        assertEquals(0, WorkManager.getInstance(app).getWorkInfosByTag(WeatherRefresh.TAG).get().size)
        saveForecast(fc(System.currentTimeMillis() - 60 * min))
        assertTrue(WeatherRefresh.enqueueIfDue(app))
        assertTrue(WeatherRefresh.enqueueIfDue(app))                                    // a second request joins the first (one job)
        assertEquals(1, WorkManager.getInstance(app).getWorkInfosByTag(WeatherRefresh.TAG).get().size)
    }

    @Test fun theRefreshAlarmIsSetAgainAfterARestartOrAnUpdate() {
        val am = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 60))
        saveForecast(fc(System.currentTimeMillis()))
        RefreshRestartReceiver().onReceive(app, Intent(Intent.ACTION_BOOT_COMPLETED))
        assertEquals(1, shadowOf(am).scheduledAlarms.size)
        settings(Settings()); WeatherRefresh.schedule(app)
        settings(Settings(places = listOf(AUCKLAND), refreshMinutes = 60))
        RefreshRestartReceiver().onReceive(app, Intent(Intent.ACTION_MY_PACKAGE_REPLACED))
        assertEquals(1, shadowOf(am).scheduledAlarms.size)
    }

    @Test fun theRefreshLogKeepsTheLast400LinesWithoutWeatherOrPlace() {
        // 0.8.2: about 8 lines a refresh, so 400 lines keep a night at 15 minutes (was 40)
        repeat(WeatherRefresh.LOG_LINES + 5) { WeatherRefresh.log(app, "background refresh: test $it") }
        val lines = File(app.filesDir, "refresh-log.txt").readLines()
        assertEquals(WeatherRefresh.LOG_LINES, lines.size)
        assertTrue(lines.last().endsWith("test ${WeatherRefresh.LOG_LINES + 4}"))
        assertEquals(3, WeatherRefresh.lastLines(app, 3).size)
    }
}
