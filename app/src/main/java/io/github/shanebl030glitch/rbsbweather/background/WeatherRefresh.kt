// 0.8.1: the weather is refreshed while the phone is locked, so the widget, the status-bar
// temperature and the Galaxy Watch are already up to date when you look at them.
//
// Why (Shane, 5 Dec 2026: the widget took a long time to update after unlocking, and the watch
// should get new weather while the phone is locked): nothing fetched the weather reliably while
// the phone slept. The widget's own 30-minute update downloaded it after reporting itself done,
// which Android cuts off and blocks from the network when the phone is idle (Doze); the
// 15-minute background check only read the saved forecast; the watch link's hourly fetch didn't
// redraw the widget; and a widget redraw that waited 1.2 seconds after background work ended
// could be frozen with the app's process until the phone was next unlocked.
//
// Now:
// - an alarm that may fire while the phone is idle ("allow while idle": Android allows several an
//   hour in Doze) wakes the app when the weather is due, at the "Refresh the weather" setting;
// - it starts an expedited job (Android 12+), which Android runs at once, with network access,
//   even in Doze; on Android 10 and 11 an ordinary job, which runs in Doze's next maintenance window;
// - the job fetches the widget's place if it's due, redraws the widgets and the status-bar
//   temperature before it ends, hands the new forecast to the watch link, and sets the next alarm;
// - the 15-minute background check does the same when it runs, as a backstop, and the alarm is set
//   again after a restart or an update.
// One place is fetched (the widget's, which is also the watch's), at most once per refresh
// interval: the same downloads as with the app open.
//
// 0.8.2 (approved by Shane, 5 Dec 2026: the watch should get new weather about every 15 minutes
// while the phone is locked):
// - the new weather is handed to the watch INSIDE the same background job, straight after it is
//   saved. Before, the hand-off was queued as an ordinary job, which Android holds back in Doze
//   until its next maintenance window, so the watch could wait while the phone was up to date;
// - one interval: while sending to the watch is on and a watch is connected, the background refresh
//   uses the shorter of "Refresh the weather" and the Galaxy Watch interval (15, 30, 60 or 120
//   minutes); without a watch, the phone's own setting (no extra downloads);
// - after a failed fetch it tries again in 5, then 10, then 15 minutes (never longer than the
//   interval), instead of every 5 minutes, to save battery while offline;
// - the refresh log separates each step, to the second: scheduled, alarm fired, refresh started,
//   weather provider OK or failed, saved on the phone, widget updated, handed to the watch. The
//   phone can't see whether the watch received the weather: the watch's "Updated … ago" shows that.
// - measured on emulators in deep Doze (5 Dec 2026): Android held the ordinary "allow while idle" alarm
//   back by 5 to 11 minutes, even with battery Unrestricted. Apps that the user has exempted from
//   battery optimisation ("Unrestricted", or this app's Allow button) may set EXACT allow-while-idle
//   alarms without any extra permission (Android's rules for exact alarms), so then the refresh alarm
//   is exact; otherwise it stays inexact, as before. No new permission.
//
// 0.8.3 (Shane, 6 Dec 2026, after his phone test: one weather retrieval for the app, widget,
// status-bar temperature and watch; no duplicate requests): his log showed the refresh alarm and
// the watch link's own 15-minute job starting in the same second and both downloading. Now every
// background download goes through fetchShared(): one at a time, and a job that arrives while
// another is downloading (or within 2 minutes of a download) reuses that weather instead of asking
// again. The lock is held only while deciding and downloading, never while handing the weather to
// the watch, so the two jobs can't wait on each other. The log says how many requests each
// download actually sent (counted at the HTTP layer) and keeps whole, cleaned error messages.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.background

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.PowerManager
import android.os.SystemClock
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.OutOfQuotaPolicy
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.shanebl030glitch.rbsbweather.AppGraph
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.watchlink.Reason
import io.github.shanebl030glitch.rbsbweather.watchlink.WatchLink
import io.github.shanebl030glitch.rbsbweather.widget.Widgets
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import java.io.File

object WeatherRefresh {
    const val TAG = "RBSBRefresh"
    private const val WORK = "rbsb-weather-refresh"
    const val ACTION_ALARM = "io.github.shanebl030glitch.rbsbweather.action.REFRESH_ALARM"
    /** Alarms and jobs run a little early or late: a forecast this close to due counts as due. */
    const val EARLY_MS = 2 * 60_000L
    /** The soonest an alarm is set (a fetch that just failed waits at least this long). */
    const val MIN_DELAY_MS = 5 * 60_000L
    /** How many lines the refresh log keeps (about 8 lines a refresh: a night at 15 minutes). */
    const val LOG_LINES = 400
    /** Why a refresh ran, for the log. */
    const val TRIGGER_ALARM = "alarm job"
    const val TRIGGER_CHECK = "15-minute check"
    const val TRIGGER_WIDGET = "widget"
    const val TRIGGER_WATCH = "watch link"
    private const val INPUT_TRIGGER = "trigger"
    private const val PREFS = "rbsb-refresh"
    /** 0.8.3: weather downloaded this recently is reused by a background job instead of asking again. */
    const val REUSE_MS = 2 * 60_000L

    /**
     * How old the widget's weather may get while the app is closed: the refresh setting ("only when I
     * pull down": hourly, as the widget always did). 0.8.2: while sending to the watch is on and a
     * watch is connected, the Galaxy Watch interval when that is shorter.
     */
    fun intervalMs(s: Settings, watchConnected: Boolean = false): Long {
        val phone = (if (s.refreshMinutes == 0) 60 else s.refreshMinutes.coerceAtLeast(15)) * 60_000L
        val watch = if (watchConnected && s.watchLink.enabled) s.watchLink.intervalMinutes.coerceAtLeast(15) * 60_000L else Long.MAX_VALUE
        return minOf(phone, watch)
    }

    /** Is the saved forecast old enough to fetch again? */
    fun due(s: Settings, fc: Forecast?, now: Long, watchConnected: Boolean = false): Boolean =
        fc == null || fc.fetchedAt <= 0 || now - fc.fetchedAt >= intervalMs(s, watchConnected) - EARLY_MS

    /** 0.8.2: after [failures] failed fetches in a row, wait 5, then 10, then 15 minutes (never longer than the interval). */
    fun retryDelayMs(failures: Int, intervalMs: Long): Long =
        ((when { failures <= 1 -> 5; failures == 2 -> 10; else -> 15 }) * 60_000L).coerceAtMost(intervalMs).coerceAtLeast(MIN_DELAY_MS)

    /** How long until the next fetch is due (at least [MIN_DELAY_MS]; after failures, the retry delay). */
    fun delayMs(s: Settings, fc: Forecast?, now: Long, watchConnected: Boolean = false, failures: Int = 0): Long {
        val interval = intervalMs(s, watchConnected)
        val age = if (fc == null || fc.fetchedAt <= 0) Long.MAX_VALUE else (now - fc.fetchedAt).coerceAtLeast(0)
        val left = if (age == Long.MAX_VALUE) 0 else interval - age
        if (left <= 0 && failures > 0) return retryDelayMs(failures, interval)
        return left.coerceAtLeast(MIN_DELAY_MS)
    }

    /** The watch link last found a watch with RBSB-Weather Watch connected (and sending is on). */
    fun watchConnected(ctx: Context): Boolean = try {
        WatchLink.isConnected(ctx.applicationContext)
    } catch (e: Exception) { false }

    private fun prefs(ctx: Context) = ctx.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    /** Failed fetches in a row (reset by a successful one). */
    fun failures(ctx: Context): Int = try { prefs(ctx).getInt("failures", 0) } catch (e: Exception) { 0 }
    private fun setFailures(ctx: Context, n: Int) { try { prefs(ctx).edit().putInt("failures", n).apply() } catch (e: Exception) { } }
    /** When the next refresh alarm is set for (wall-clock milliseconds; 0 if none), for Settings. */
    fun nextAt(ctx: Context): Long = try { prefs(ctx).getLong("nextAt", 0) } catch (e: Exception) { 0 }

    private fun alarmIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, 7301, Intent(ctx, RefreshAlarmReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /**
     * Set the next alarm for when the widget's weather is due (replacing any earlier one); with no
     * place there's nothing to refresh, so no alarm. Safe to call often: the log records a new time
     * only when it moves by more than a minute. Returns the delay, or null.
     */
    fun schedule(ctx: Context, delayOverrideMs: Long? = null): Long? {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        return try {
            val g = AppGraph.get(app)
            val s = g.settings()
            val place = s.widgetPlace()
            if (place == null) {
                am.cancel(alarmIntent(app))
                if (nextAt(app) != 0L) { prefs(app).edit().putLong("nextAt", 0).apply(); log(app, "no place yet: no refresh scheduled") }
                return null
            }
            val watch = watchConnected(app)
            val interval = intervalMs(s, watch)
            val delay = delayOverrideMs ?: delayMs(s, g.repo.cached(place), System.currentTimeMillis(), watch, failures(app))
            val exact = setAlarm(app, am, SystemClock.elapsedRealtime() + delay)
            val at = System.currentTimeMillis() + delay
            if (kotlin.math.abs(at - nextAt(app)) > 60_000L) {
                prefs(app).edit().putLong("nextAt", at).apply()
                log(app, "scheduled: next refresh about ${clock(at)} (in ${(delay + 30_000) / 60_000} min; every ${interval / 60_000} min" +
                    (if (watch && s.watchLink.enabled) ", watch connected" else "") +
                    (if (exact) "; exact: battery Unrestricted" else "; Android may delay it: battery optimised") + ")")
            }
            delay
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't set the refresh alarm: ${e.javaClass.simpleName}"); null
        }
    }

    /**
     * Set the refresh alarm; returns true if it's exact. Exact only when the app is exempt from battery
     * optimisation (the user's choice; Android then allows exact allow-while-idle alarms without a
     * permission); if Android refuses anyway, the ordinary inexact alarm.
     */
    private fun setAlarm(app: Context, am: AlarmManager, atElapsed: Long): Boolean {
        if (unrestricted(app)) {
            try {
                am.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, atElapsed, alarmIntent(app))
                return true
            } catch (e: SecurityException) {
                Log.i(TAG, "Exact alarm refused: the ordinary one instead")
            }
        }
        am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, atElapsed, alarmIntent(app))
        return false
    }

    /** Start the refresh job now: expedited on Android 12+ (runs in Doze with network), ordinary before. */
    fun enqueueNow(ctx: Context, trigger: String = TRIGGER_ALARM) {
        val wm = try { WorkManager.getInstance(ctx) } catch (e: Exception) { return }
        val b = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(INPUT_TRIGGER to trigger))
            .addTag(TAG)
        if (Build.VERSION.SDK_INT >= 31) b.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, b.build())
    }

    /** A widget update from Android: start the job if the weather is due (never downloads in the widget's broadcast). */
    fun enqueueIfDue(ctx: Context): Boolean {
        val g = AppGraph.get(ctx)
        val s = g.settings()
        val place = s.widgetPlace() ?: return false
        if (!due(s, g.repo.cached(place), System.currentTimeMillis(), watchConnected(ctx))) return false
        enqueueNow(ctx, TRIGGER_WIDGET); return true
    }

    /** The widgets and status-bar temperature, redrawn before returning; says what happened (for the log). */
    fun redrawNow(ctx: Context): String {
        val n = try {
            val m = android.appwidget.AppWidgetManager.getInstance(ctx.applicationContext)
            if (m == null) 0 else Widgets.allIds(ctx.applicationContext, m).size
        } catch (e: Exception) { 0 }
        val done = Widgets.updateAllNow(ctx)
        return when {
            n == 0 -> "none on the home screen (status-bar temperature updated, if it's on)"
            done -> "updated ($n on the home screen)"
            else -> "update not confirmed within 30 s"
        }
    }

    /** The new weather to the watch, now, in the caller's job (0.8.2). Says what happened, never the weather or the place. */
    fun handOffNow(ctx: Context): String = try {
        val o = runBlocking { WatchLink.runNow(ctx.applicationContext, Reason.FORECAST) }
        WatchLink.describe(ctx.applicationContext, o)
    } catch (e: Exception) { "problem (${e.javaClass.simpleName})" }

    /**
     * Fetch the widget's place if it's due; then, in this order and before returning (so a frozen
     * process can't hold anything back): check it was saved, hand it to the watch, redraw the widgets
     * and the status-bar temperature. Each step is logged. Returns what happened: "fetched",
     * "not due (…)", "fetch failed: …" or "no place".
     */
    fun refreshIfDue(ctx: Context, fetch: (io.github.shanebl030glitch.rbsbweather.data.Place) -> Forecast = { AppGraph.get(ctx).repo.fetch(it) },
                     now: () -> Long = System::currentTimeMillis,
                     redraw: (Context) -> Any? = { redrawNow(it) },
                     trigger: String = TRIGGER_CHECK,
                     handOff: (Context) -> String = { handOffNow(it) }): String {
        val g = AppGraph.get(ctx)
        val s = g.settings()
        val place = s.widgetPlace() ?: return "no place"
        // one download at a time (0.8.3: shared with the watch link's own job): the second finds the
        // forecast fresh instead of fetching it again. The lock covers only deciding and downloading.
        val new: Forecast = synchronized(fetchLock) {
            val fc = g.repo.cached(place)
            val watch = watchConnected(ctx)
            if (!due(s, fc, now(), watch)) return "not due (${(now() - fc!!.fetchedAt) / 60_000} min old)"
            // 0.8.3: a job that waited while another's download failed doesn't try again in the same moment
            justFailed(ctx, now())?.let { return "not retried: a download failed $it s ago (next try at the next alarm)" }
            log(ctx, "refresh started [$trigger]")
            try {
                fetchLogged(ctx, place, fetch, intervalMs(s, watch))   // saved, and handed to the watch link (repo.onFetched)
            } catch (e: Exception) {
                return "fetch failed: " + cleanFor(ctx, e.message ?: e.javaClass.simpleName)
            }
        }
        val saved = try { g.repo.cached(place) } catch (e: Exception) { null }
        log(ctx, if (saved != null && saved.fetchedAt == new.fetchedAt) "saved on the phone: weather from ${clock(new.fetchedAt)}"
                 else "saved on the phone: NOT confirmed (the saved forecast is older)")
        // the watch first (its objective: new weather while the phone is locked), then the widget
        if (s.watchLink.enabled) log(ctx, "watch: " + handOff(ctx)) else log(ctx, "watch: sending is turned off")
        val r = redraw(ctx)
        log(ctx, "widget: " + (r as? String ?: "updated"))
        return "fetched"
    }

    /**
     * 0.8.3: a background download for [place] by another job (the watch link): reuses weather
     * downloaded in the last 2 minutes, or waits for a download in progress and reuses it; otherwise
     * downloads, with the same log lines as a refresh. The caller sends it on.
     */
    fun fetchShared(ctx: Context, place: io.github.shanebl030glitch.rbsbweather.data.Place, trigger: String = TRIGGER_WATCH,
                    fetch: (io.github.shanebl030glitch.rbsbweather.data.Place) -> Forecast = { AppGraph.get(ctx).repo.fetch(it) },
                    now: () -> Long = System::currentTimeMillis): Forecast = synchronized(fetchLock) {
        val g = AppGraph.get(ctx)
        val fc = g.repo.cached(place)
        if (fc != null && fc.fetchedAt > 0 && now() - fc.fetchedAt in 0 until REUSE_MS) {
            log(ctx, "weather reused [$trigger]: downloaded ${(now() - fc.fetchedAt) / 1000} s ago, no new request")
            return fc
        }
        justFailed(ctx, now())?.let {
            log(ctx, "weather not downloaded [$trigger]: a download failed $it s ago (the last weather is used)")
            throw io.github.shanebl030glitch.rbsbweather.data.WeatherException("A download failed $it s ago; not retried yet.")
        }
        log(ctx, "refresh started [$trigger]")
        fetchLogged(ctx, place, fetch, intervalMs(g.settings(), watchConnected(ctx)))
    }

    /** 0.8.3: seconds since a background download failed, if under a minute ago (else null). */
    private fun justFailed(ctx: Context, now: Long): Long? {
        val at = try { prefs(ctx).getLong("failedAt", 0) } catch (e: Exception) { 0L }
        return if (at > 0 && now - at in 0 until 60_000L) (now - at) / 1000 else null
    }

    /** Download with the log lines: provider OK (time, requests sent) or FAILED (whole, cleaned message; the retry count). Call holding [fetchLock]. */
    private fun fetchLogged(ctx: Context, place: io.github.shanebl030glitch.rbsbweather.data.Place,
                            fetch: (io.github.shanebl030glitch.rbsbweather.data.Place) -> Forecast, interval: Long): Forecast {
        val t0 = SystemClock.elapsedRealtime()
        val before = io.github.shanebl030glitch.rbsbweather.data.RequestStats.onThisThread()
        try {
            val new = fetch(place)
            setFailures(ctx, 0)
            try { prefs(ctx).edit().putLong("failedAt", 0).apply() } catch (e: Exception) { }
            val n = io.github.shanebl030glitch.rbsbweather.data.RequestStats.onThisThread() - before
            log(ctx, "weather provider: OK, ${new.source.take(40)} (${"%.1f".format((SystemClock.elapsedRealtime() - t0) / 1000.0)} s; " +
                "$n request${if (n == 1) "" else "s"} sent)")
            return new
        } catch (e: Exception) {
            val f = failures(ctx) + 1
            setFailures(ctx, f)
            try { prefs(ctx).edit().putLong("failedAt", System.currentTimeMillis()).apply() } catch (e: Exception) { }
            val n = io.github.shanebl030glitch.rbsbweather.data.RequestStats.onThisThread() - before
            log(ctx, "weather provider: FAILED ($n request${if (n == 1) "" else "s"} sent): " + cleanFor(ctx, e.message ?: e.javaClass.simpleName) +
                "; failure $f in a row, next try in about ${retryDelayMs(f, interval) / 60_000} min")
            throw e
        }
    }

    /** An error message safe for the log (no addresses, keys or positions), whole up to 600 characters. */
    private fun cleanFor(ctx: Context, msg: String): String {
        val keys = try { AppGraph.get(ctx).providers.savedKeys() } catch (e: Exception) { emptyList() }
        return io.github.shanebl030glitch.rbsbweather.data.cleanMessage(msg, keys)
    }

    private val fetchLock = Any()

    /** Is the app exempt from battery optimisation ("Unrestricted" on Samsung)? */
    fun unrestricted(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    } catch (e: Exception) { false }

    private fun clock(ms: Long): String = java.text.SimpleDateFormat("HH:mm:ss", java.util.Locale.UK).format(java.util.Date(ms))

    /**
     * A short record of the background refreshes (time to the second, what happened), for Settings and
     * diagnosis. Never the weather or the place. Keeps the last [LOG_LINES] lines.
     */
    @Synchronized fun log(ctx: Context, what: String) {
        Log.i(TAG, what)
        try {
            val f = File(ctx.applicationContext.filesDir, "refresh-log.txt")
            val keep = if (f.exists()) f.readLines().takeLast(LOG_LINES - 1) else emptyList()
            val line = java.text.SimpleDateFormat("d MMM HH:mm:ss", java.util.Locale.UK).format(java.util.Date()) + "  " + what
            f.writeText((keep + line).joinToString("\n") + "\n")
        } catch (e: Exception) { }
    }

    fun lastLines(ctx: Context, n: Int = 5): List<String> = try {
        File(ctx.applicationContext.filesDir, "refresh-log.txt").takeIf { it.exists() }?.readLines()?.takeLast(n) ?: emptyList()
    } catch (e: Exception) { emptyList() }
}

class WeatherRefreshWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        val app = applicationContext
        val trigger = inputData.getString("trigger") ?: WeatherRefresh.TRIGGER_ALARM
        val what = try { WeatherRefresh.refreshIfDue(app, trigger = trigger) } catch (e: Exception) { "problem: ${e.javaClass.simpleName}" }
        val idle = try { (app.getSystemService(Context.POWER_SERVICE) as PowerManager).isDeviceIdleMode } catch (e: Exception) { false }
        WeatherRefresh.log(app, "background refresh: $what" + (if (idle) " (phone idle)" else ""))
        WeatherRefresh.schedule(app)
        Result.success()                       // never retried in a loop: the next alarm tries again
    }
}

/** The refresh alarm: starts the job (quickly; the work itself runs in the job). */
class RefreshAlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != WeatherRefresh.ACTION_ALARM) return
        WeatherRefresh.log(context, "alarm fired: refresh job queued")
        WeatherRefresh.enqueueNow(context)
    }
}

/** Alarms don't survive a restart or an app update: set it again. */
class RefreshRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                WeatherRefresh.log(context, if (intent.action == Intent.ACTION_BOOT_COMPLETED) "phone restarted: refresh set again" else "app updated: refresh set again")
                WeatherRefresh.schedule(context)
                ChecksWorker.schedule(context)
            }
        }
    }
}
