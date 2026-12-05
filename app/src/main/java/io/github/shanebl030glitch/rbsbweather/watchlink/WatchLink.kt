// 0.8.0: where the rest of the app hands work to the watch link. Everything runs as WorkManager
// work, off the screen's thread, so the app never waits for the watch:
// - the background refresh: a periodic run every 30, 60 or 120 minutes (Settings → Galaxy Watch),
//   only while sending is on; with no watch connected it ends at once, using no network;
// - a new forecast for the place the watch shows, changed settings, and the warnings check: a run
//   a few seconds later (bursts are merged) that sends only what changed, without fetching;
// - the watch reconnecting, a refresh request from the watch, "Send to watch now": a run at once.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import io.github.shanebl030glitch.rbsbweather.AppGraph
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Settings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

object WatchLink {
    const val TAG = "RBSBWatchLink"
    private const val PERIODIC = "rbsb-watch-periodic"
    private const val SOON = "rbsb-watch-soon"
    private const val NOW = "rbsb-watch-now"

    fun stateStore(ctx: Context) = LinkStateStore(File(ctx.applicationContext.filesDir, "watchlink"))

    /** The engine with the phone's real parts. */
    fun engine(ctx: Context, transport: WatchTransport = DataLayerTransport(ctx)): WatchSync {
        val g = AppGraph.get(ctx)
        return WatchSync(
            settings = { g.settings() },
            cached = { g.repo.cached(it) },
            fetch = { g.repo.fetch(it) },
            shown = { p, s, fc -> g.watch.alertsFor(p, s, fc) },
            transport = transport,
            store = stateStore(ctx),
            log = { Log.i(TAG, it) },       // never the weather or the place: reasons and outcomes only
        )
    }

    /** Runs now in the caller's coroutine (the warnings check uses this: it already has the network). */
    suspend fun runNow(ctx: Context, reason: Reason, haveFetchedAt: Long? = null): Outcome =
        withContext(Dispatchers.IO) {
            try { engine(ctx).run(reason, haveFetchedAt) } catch (e: Exception) {
                Log.w(TAG, "$reason failed: ${e.javaClass.simpleName}")
                Outcome(false, false, "Problem: ${e.javaClass.simpleName}")
            }
        }

    /** Keep the background refresh in step with the settings (safe to call often). */
    fun schedule(ctx: Context, s: Settings) {
        val wm = try { WorkManager.getInstance(ctx) } catch (e: Exception) { return }
        if (!s.watchLink.enabled) { wm.cancelUniqueWork(PERIODIC); return }
        val req = PeriodicWorkRequestBuilder<WatchSyncWorker>(s.watchLink.intervalMinutes.toLong(), TimeUnit.MINUTES)
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setInputData(workDataOf(WatchSyncWorker.REASON to Reason.PERIODIC.name))
            .addTag(TAG)
            .build()
        wm.enqueueUniquePeriodicWork(PERIODIC, ExistingPeriodicWorkPolicy.UPDATE, req)
    }

    /** A run soon (merged with others) or at once. */
    fun enqueue(ctx: Context, reason: Reason, haveFetchedAt: Long? = null) {
        val wm = try { WorkManager.getInstance(ctx) } catch (e: Exception) { return }
        val soon = reason == Reason.FORECAST || reason == Reason.SETTINGS || reason == Reason.CHECKS
        val b = OneTimeWorkRequestBuilder<WatchSyncWorker>()
            .setInputData(workDataOf(WatchSyncWorker.REASON to reason.name, WatchSyncWorker.HAVE to (haveFetchedAt ?: 0L)))
            .addTag(TAG)
        if (soon) b.setInitialDelay(3, TimeUnit.SECONDS)
        else b.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
        // "soon" runs replace each other (a burst of changes is one send); runs at once queue up behind each other.
        if (soon) wm.enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE, b.build())
        else wm.enqueueUniqueWork(NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, b.build())
    }

    /** A forecast was fetched (by the app, a widget or a background check). */
    fun onForecast(ctx: Context, fc: Forecast) {
        val s = AppGraph.get(ctx).settings()
        if (s.watchLink.enabled && fc.place.key == s.widgetPlace()?.key) enqueue(ctx, Reason.FORECAST)
    }

    /** The settings were saved. */
    fun onSettings(ctx: Context, s: Settings) {
        schedule(ctx, s)
        if (s.watchLink.enabled) enqueue(ctx, Reason.SETTINGS)
    }
}

class WatchSyncWorker(ctx: Context, params: WorkerParameters) : CoroutineWorker(ctx, params) {
    companion object {
        const val REASON = "reason"
        const val HAVE = "have"
    }

    override suspend fun doWork(): Result {
        val reason = try { Reason.valueOf(inputData.getString(REASON) ?: "") } catch (e: Exception) { Reason.PERIODIC }
        val have = inputData.getLong(HAVE, 0L).takeIf { it > 0 }
        val o = WatchLink.runNow(applicationContext, reason, have)
        // 0.8.1: a forecast fetched for the watch is the widget's place too: redraw the widget and the
        // status-bar temperature now (before, they kept the old weather until the app was opened)
        if (o.fetched) try { io.github.shanebl030glitch.rbsbweather.widget.Widgets.updateAllNow(applicationContext) } catch (e: Exception) { }
        if (o.fetched) io.github.shanebl030glitch.rbsbweather.background.WeatherRefresh.schedule(applicationContext)
        return Result.success()          // never retried in a loop: the next trigger or period tries again
    }
}
