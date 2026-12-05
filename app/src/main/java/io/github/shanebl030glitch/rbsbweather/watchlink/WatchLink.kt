// 0.8.0: where the rest of the app hands work to the watch link. Everything runs as WorkManager
// work, off the screen's thread, so the app never waits for the watch:
// - the background refresh: a periodic run every 30, 60 or 120 minutes (Settings → Galaxy Watch),
//   only while sending is on; with no watch connected it ends at once, using no network;
// - a new forecast for the place the watch shows, changed settings, and the warnings check: a run
//   a few seconds later (bursts are merged) that sends only what changed, without fetching;
// - the watch reconnecting, a refresh request from the watch, "Send to watch now": a run at once.
// 0.8.2: the background refresh hands new weather to the watch inside its own job (WeatherRefresh);
// the queued run after a forecast stays as a safety net (it sends nothing the watch already has).
// The watch reconnecting needs no network: what the phone has is sent at once (fetched first only
// when it's old and the phone is online). Reconnects and the watch's refresh requests run as
// expedited work on Android 12+, so Doze doesn't hold them back. The periodic run can be every 15
// minutes too.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OutOfQuotaPolicy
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
            // 0.8.3: through the background refresh's shared download, so the watch link and the refresh
            // alarm never download the same weather at the same time (it reuses a fresh download)
            fetch = { io.github.shanebl030glitch.rbsbweather.background.WeatherRefresh.fetchShared(ctx, it) },
            shown = { p, s, fc -> g.watch.alertsFor(p, s, fc) },
            transport = transport,
            store = stateStore(ctx),
            log = { Log.i(TAG, it) },       // reasons and outcomes for Android's log (the refresh log uses describe())
            online = { isOnline(ctx) },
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

    /** 0.8.2: which runs must wait for a network. A reconnect sends what the phone has without one. */
    fun needsNetwork(reason: Reason): Boolean = reason == Reason.WATCH_REQUEST || reason == Reason.MANUAL || reason == Reason.PERIODIC

    /** 0.8.2: runs the watch is waiting for start at once, even in Doze (expedited, Android 12+). */
    fun expedite(reason: Reason): Boolean = reason == Reason.RECONNECT || reason == Reason.WATCH_REQUEST

    /** A run soon (merged with others) or at once. */
    fun enqueue(ctx: Context, reason: Reason, haveFetchedAt: Long? = null) {
        val wm = try { WorkManager.getInstance(ctx) } catch (e: Exception) { return }
        val soon = reason == Reason.FORECAST || reason == Reason.SETTINGS || reason == Reason.CHECKS
        val b = OneTimeWorkRequestBuilder<WatchSyncWorker>()
            .setInputData(workDataOf(WatchSyncWorker.REASON to reason.name, WatchSyncWorker.HAVE to (haveFetchedAt ?: 0L)))
            .addTag(TAG)
        if (soon) b.setInitialDelay(3, TimeUnit.SECONDS)
        else {
            if (needsNetwork(reason)) b.setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            // expedited needs Android 12+ here (before 12 it would need a foreground notification): ordinary there
            if (expedite(reason) && android.os.Build.VERSION.SDK_INT >= 31) b.setExpedited(OutOfQuotaPolicy.RUN_AS_NON_EXPEDITED_WORK_REQUEST)
        }
        // "soon" runs replace each other (a burst of changes is one send); runs at once queue up behind each other.
        if (soon) wm.enqueueUniqueWork(SOON, ExistingWorkPolicy.REPLACE, b.build())
        else wm.enqueueUniqueWork(NOW, ExistingWorkPolicy.APPEND_OR_REPLACE, b.build())
    }

    /** A forecast was fetched (by the app, a widget or a background check). */
    fun onForecast(ctx: Context, fc: Forecast) {
        val s = AppGraph.get(ctx).settings()
        if (s.watchLink.enabled && fc.place.key == s.widgetPlace()?.key) enqueue(ctx, Reason.FORECAST)
    }

    /** Does the phone have a working internet connection now? (Unknown counts as yes: the fetch then decides.) */
    fun isOnline(ctx: Context): Boolean = try {
        val cm: android.net.ConnectivityManager? = ctx.getSystemService(android.net.ConnectivityManager::class.java)
        if (cm == null) true else {
            val n = cm.activeNetwork
            n != null && cm.getNetworkCapabilities(n)?.hasCapability(android.net.NetworkCapabilities.NET_CAPABILITY_INTERNET) == true
        }
    } catch (e: Exception) { true }

    /** 0.8.2: sending is on and the last run found a watch with RBSB-Weather Watch connected. */
    fun isConnected(ctx: Context): Boolean =
        AppGraph.get(ctx).settings().watchLink.enabled && stateStore(ctx).load().lastStatus == WatchStatus.CONNECTED.name

    /** 0.8.2: Wear OS reports the watch app gone (out of range, Bluetooth off, watch off). */
    fun markDisconnected(ctx: Context) {
        val st = stateStore(ctx)
        st.save(st.load().copy(lastStatus = WatchStatus.NOT_CONNECTED.name))
    }

    /** What a run did, for the refresh log, after the run has saved the watch's status. */
    fun describe(ctx: Context, o: Outcome): String = describe(o, stateStore(ctx).load().lastStatus)

    /**
     * 0.8.2: what a run did, in words for the refresh log: never the weather or the place. Handing the
     * weather to Wear OS is not the watch receiving it: the phone can't see that (the watch's
     * "Updated … ago" can).
     */
    fun describe(o: Outcome, status: String): String = when {
        o.sent && status == WatchStatus.CONNECTED.name ->
            "handed to Wear OS for the watch (watch connected; not a confirmation that the watch received it)"
        o.sent -> "handed to Wear OS; no watch connected now: Wear OS delivers it when the watch reconnects"
        o.message.startsWith("The watch already has") -> "the watch already has this weather"
        else -> "not sent: " + o.message.take(120)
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
        fun label(r: Reason): String = when (r) {
            Reason.PERIODIC -> "watch's background refresh"
            Reason.FORECAST -> "after a fetch"
            Reason.CHECKS -> "warnings check"
            Reason.SETTINGS -> "settings changed"
            Reason.RECONNECT -> "watch reconnected"
            Reason.WATCH_REQUEST -> "the watch asked"
            Reason.MANUAL -> "Send to watch now"
        }
    }

    override suspend fun doWork(): Result {
        val reason = try { Reason.valueOf(inputData.getString(REASON) ?: "") } catch (e: Exception) { Reason.PERIODIC }
        val have = inputData.getLong(HAVE, 0L).takeIf { it > 0 }
        val o = WatchLink.runNow(applicationContext, reason, have)
        // 0.8.1: a forecast fetched for the watch is the widget's place too: redraw the widget and the
        // status-bar temperature now (before, they kept the old weather until the app was opened)
        if (o.fetched) try { io.github.shanebl030glitch.rbsbweather.widget.Widgets.updateAllNow(applicationContext) } catch (e: Exception) { }
        // 0.8.2: the refresh log: what the watch's own requests, reconnects and "Send to watch now" did, and
        // any send from the other runs (a send there means the background job's hand-off didn't happen)
        if (o.sent || reason == Reason.RECONNECT || reason == Reason.WATCH_REQUEST || reason == Reason.MANUAL)
            io.github.shanebl030glitch.rbsbweather.background.WeatherRefresh.log(applicationContext,
                "watch sync [${label(reason)}]: " + WatchLink.describe(applicationContext, o))    // 0.8.3: the download (or reuse) has its own lines
        // the background interval can change with the watch's connection (0.8.2): set the next alarm again
        io.github.shanebl030glitch.rbsbweather.background.WeatherRefresh.schedule(applicationContext)
        return Result.success()          // never retried in a loop: the next trigger or period tries again
    }
}
