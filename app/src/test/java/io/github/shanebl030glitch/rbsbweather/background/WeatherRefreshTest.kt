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
        var fetched = 0; var redrawn = 0
        val fetch = { p: io.github.shanebl030glitch.rbsbweather.data.Place -> fetched++; fc(now).also { saveForecast(it) } }
        val redraw = { _: Context -> redrawn++; Unit }

        saveForecast(fc(now - 10 * min))
        assertTrue(WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw).startsWith("not due"))
        assertEquals(0, fetched); assertEquals(0, redrawn)

        saveForecast(fc(now - 45 * min))
        assertEquals("fetched", WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw))
        assertEquals(1, fetched); assertEquals(1, redrawn)
        assertTrue(WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw).startsWith("not due"))   // now fresh
        assertEquals(1, fetched)

        saveForecast(fc(now - 45 * min))
        val failed = WeatherRefresh.refreshIfDue(app, { throw RuntimeException("offline") }, { now }, redraw)
        assertEquals("fetch failed: offline", failed)
        assertEquals(1, redrawn)                                                        // nothing new to draw

        settings(Settings())
        assertEquals("no place", WeatherRefresh.refreshIfDue(app, fetch, { now }, redraw))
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

    @Test fun theRefreshLogKeepsTheLast40LinesWithoutWeatherOrPlace() {
        repeat(45) { WeatherRefresh.log(app, "background refresh: test $it") }
        val lines = File(app.filesDir, "refresh-log.txt").readLines()
        assertEquals(40, lines.size)
        assertTrue(lines.last().endsWith("test 44"))
        assertEquals(3, WeatherRefresh.lastLines(app, 3).size)
    }
}
