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
import io.github.shanebl030glitch.rbsbweather.AppGraph
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.widget.Widgets
import kotlinx.coroutines.Dispatchers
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

    /** How old the widget's weather may get while the app is closed: the refresh setting ("only when I pull down": hourly, as the widget always did). */
    fun intervalMs(s: Settings): Long = (if (s.refreshMinutes == 0) 60 else s.refreshMinutes.coerceAtLeast(15)) * 60_000L

    /** Is the saved forecast old enough to fetch again? */
    fun due(s: Settings, fc: Forecast?, now: Long): Boolean =
        fc == null || fc.fetchedAt <= 0 || now - fc.fetchedAt >= intervalMs(s) - EARLY_MS

    /** How long until the next fetch is due (at least [MIN_DELAY_MS]). */
    fun delayMs(s: Settings, fc: Forecast?, now: Long): Long {
        val age = if (fc == null || fc.fetchedAt <= 0) Long.MAX_VALUE else (now - fc.fetchedAt).coerceAtLeast(0)
        val left = if (age == Long.MAX_VALUE) 0 else intervalMs(s) - age
        return left.coerceAtLeast(MIN_DELAY_MS)
    }

    private fun alarmIntent(ctx: Context): PendingIntent =
        PendingIntent.getBroadcast(ctx, 7301, Intent(ctx, RefreshAlarmReceiver::class.java).setAction(ACTION_ALARM),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /**
     * Set the next alarm for when the widget's weather is due (replacing any earlier one); with no
     * place there's nothing to refresh, so no alarm. Safe to call often. Returns the delay, or null.
     */
    fun schedule(ctx: Context, delayOverrideMs: Long? = null): Long? {
        val app = ctx.applicationContext
        val am = app.getSystemService(Context.ALARM_SERVICE) as? AlarmManager ?: return null
        return try {
            val g = AppGraph.get(app)
            val s = g.settings()
            val place = s.widgetPlace()
            if (place == null) { am.cancel(alarmIntent(app)); log(app, "no place yet: no alarm"); return null }
            val delay = delayOverrideMs ?: delayMs(s, g.repo.cached(place), System.currentTimeMillis())
            am.setAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, SystemClock.elapsedRealtime() + delay, alarmIntent(app))
            log(app, "next refresh in ${delay / 60_000} min")
            delay
        } catch (e: Exception) {
            Log.w(TAG, "Couldn't set the refresh alarm: ${e.javaClass.simpleName}"); null
        }
    }

    /** Start the refresh job now: expedited on Android 12+ (runs in Doze with network), ordinary before. */
    fun enqueueNow(ctx: Context) {
        val wm = try { WorkManager.getInstance(ctx) } catch (e: Exception) { return }
        val b = OneTimeWorkRequestBuilder<WeatherRefreshWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .addTag(TAG)
        if (Build.VERSION.SDK_INT >= 31) b.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        wm.enqueueUniqueWork(WORK, ExistingWorkPolicy.KEEP, b.build())
    }

    /** A widget update from Android: start the job if the weather is due (never downloads in the widget's broadcast). */
    fun enqueueIfDue(ctx: Context): Boolean {
        val g = AppGraph.get(ctx)
        val s = g.settings()
        val place = s.widgetPlace() ?: return false
        if (!due(s, g.repo.cached(place), System.currentTimeMillis())) return false
        enqueueNow(ctx); return true
    }

    /**
     * Fetch the widget's place if it's due, and redraw the widgets and status-bar temperature before
     * returning (so a frozen process can't hold the redraw back). Returns what happened, for the log.
     */
    fun refreshIfDue(ctx: Context, fetch: (io.github.shanebl030glitch.rbsbweather.data.Place) -> Forecast = { AppGraph.get(ctx).repo.fetch(it) },
                     now: () -> Long = System::currentTimeMillis,
                     redraw: (Context) -> Unit = { Widgets.updateAllNow(it) }): String {
        // one refresh at a time: the alarm's job and the 15-minute check can start together, and the
        // second then finds the forecast fresh instead of fetching it again
        synchronized(fetchLock) {
            val g = AppGraph.get(ctx)
            val s = g.settings()
            val place = s.widgetPlace() ?: return "no place"
            val fc = g.repo.cached(place)
            if (!due(s, fc, now())) return "not due (${(now() - fc!!.fetchedAt) / 60_000} min old)"
            return try {
                fetch(place)                       // saved, and handed to the watch link (repo.onFetched)
                redraw(ctx)
                "fetched"
            } catch (e: Exception) {
                "fetch failed: ${(e.message ?: e.javaClass.simpleName).take(120)}"
            }
        }
    }
    private val fetchLock = Any()

    /** Is the app exempt from battery optimisation ("Unrestricted" on Samsung)? */
    fun unrestricted(ctx: Context): Boolean = try {
        (ctx.getSystemService(Context.POWER_SERVICE) as PowerManager).isIgnoringBatteryOptimizations(ctx.packageName)
    } catch (e: Exception) { false }

    /** A short record of the last background refreshes (time, what happened), for Settings and diagnosis. Never the weather or the place. */
    @Synchronized fun log(ctx: Context, what: String) {
        Log.i(TAG, what)
        try {
            val f = File(ctx.applicationContext.filesDir, "refresh-log.txt")
            val keep = if (f.exists()) f.readLines().takeLast(39) else emptyList()
            val line = java.text.SimpleDateFormat("d MMM HH:mm", java.util.Locale.UK).format(java.util.Date()) + "  " + what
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
        val what = try { WeatherRefresh.refreshIfDue(app) } catch (e: Exception) { "problem: ${e.javaClass.simpleName}" }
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
        WeatherRefresh.enqueueNow(context)
    }
}

/** Alarms don't survive a restart or an app update: set it again. */
class RefreshRestartReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED, Intent.ACTION_MY_PACKAGE_REPLACED -> {
                WeatherRefresh.schedule(context)
                ChecksWorker.schedule(context)
            }
        }
    }
}
