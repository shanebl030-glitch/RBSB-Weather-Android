// 0.8.0: deciding what to send RBSB-Weather Watch, and when (approved by Shane, 5 Dec 2026).
// - Battery first: background runs do nothing at all when no watch with the app is connected, and
//   weather the watch already has is never sent again.
// - The watch is sent the place the widgets show (Settings.widgetPlace()).
// - Fetching: the background refresh only when the weather is older than the chosen interval
//   (30, 60 or 120 minutes; 60 by default); a refresh request from the watch at most once every
//   10 minutes; "Send to watch now" on the phone at most once a minute. Otherwise what the phone
//   already has is sent.
// - When the watch reconnects, the latest weather is sent again (even with no new fetch; 0.8.2: with
//   no network too, fetching first only when it's old and the phone is online).
// Plain Kotlin with the Android parts behind WatchTransport, so every rule is unit tested.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import io.github.shanebl030glitch.rbsbweather.data.Alert
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.Place
import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.sync.SettingsCodec
import io.github.shanebl030glitch.rbsbweather.sync.SnapshotCodec
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.json.JSONObject
import java.io.File
import java.security.MessageDigest
import java.util.UUID

/** Why a sync runs. */
enum class Reason { PERIODIC, FORECAST, CHECKS, SETTINGS, RECONNECT, WATCH_REQUEST, MANUAL }

enum class WatchStatus { CONNECTED, WATCH_WITHOUT_APP, NOT_CONNECTED, UNAVAILABLE }

/** The Wear OS side (Google Play services' Data Layer on the phone; a fake in tests). */
interface WatchTransport {
    suspend fun status(): WatchStatus
    suspend fun putSnapshot(bytes: ByteArray)
    suspend fun putSettings(bytes: ByteArray)
}

data class Outcome(val sent: Boolean, val fetched: Boolean, val message: String)

/** What the phone remembers about sending (a small file in its private storage). */
data class LinkState(
    /** Random per install (sync format: 8 to 64 letters, digits or '-'). */
    val sourceId: String = UUID.randomUUID().toString(),
    val sequence: Long = 0,
    val lastDigest: String = "",
    val lastSettingsDigest: String = "",
    val lastSentAt: Long = 0,
    val lastSentFetchedAt: Long = 0,
    val lastSentPlace: String = "",
    val lastWatchFetchAt: Long = 0,
    val lastManualFetchAt: Long = 0,
    val lastStatus: String = "",
    val lastMessage: String = "",
    val lastRunAt: Long = 0,
) {
    fun toJson(): JSONObject = JSONObject().put("sourceId", sourceId).put("sequence", sequence)
        .put("lastDigest", lastDigest).put("lastSettingsDigest", lastSettingsDigest).put("lastSentAt", lastSentAt)
        .put("lastSentFetchedAt", lastSentFetchedAt).put("lastSentPlace", lastSentPlace)
        .put("lastWatchFetchAt", lastWatchFetchAt).put("lastManualFetchAt", lastManualFetchAt)
        .put("lastStatus", lastStatus).put("lastMessage", lastMessage).put("lastRunAt", lastRunAt)

    companion object {
        private val SOURCE_ID = Regex("^[A-Za-z0-9-]{8,64}$")
        fun fromJson(o: JSONObject): LinkState {
            val d = LinkState()
            return LinkState(
                o.optString("sourceId").takeIf { SOURCE_ID.matches(it) } ?: d.sourceId,
                o.optLong("sequence", 0).coerceAtLeast(0),
                o.optString("lastDigest"), o.optString("lastSettingsDigest"),
                o.optLong("lastSentAt", 0), o.optLong("lastSentFetchedAt", 0), o.optString("lastSentPlace").take(100),
                o.optLong("lastWatchFetchAt", 0), o.optLong("lastManualFetchAt", 0),
                o.optString("lastStatus").take(40), o.optString("lastMessage").take(200), o.optLong("lastRunAt", 0))
        }
    }
}

/** The state file: written whole to a temporary file and renamed, so it is never half written. */
class LinkStateStore(private val dir: File) {
    private val file get() = File(dir, "watch-link.json")

    @Synchronized fun load(): LinkState = try {
        if (file.isFile && file.length() < 64 * 1024) LinkState.fromJson(JSONObject(file.readText())) else fresh()
    } catch (e: Exception) { fresh() }

    /** A damaged or missing file starts again with a new sourceId; the watch's ordering rules accept that. */
    private fun fresh(): LinkState = LinkState().also { save(it) }

    @Synchronized fun save(s: LinkState) {
        try {
            dir.mkdirs()
            val tmp = File(dir, "watch-link.json.tmp")
            tmp.writeText(s.toJson().toString())
            if (!tmp.renameTo(file)) { file.delete(); tmp.renameTo(file) }
        } catch (e: Exception) { }
    }
}

class WatchSync(
    private val settings: () -> Settings,
    private val cached: (Place) -> Forecast?,
    private val fetch: (Place) -> Forecast,
    private val shown: (Place, Settings, Forecast) -> List<Alert>,
    private val transport: WatchTransport,
    private val store: LinkStateStore,
    private val clock: () -> Long = System::currentTimeMillis,
    private val log: (String) -> Unit = {},
    /** 0.8.2: is the phone online? A reconnect with no network sends what the phone has without trying to fetch. */
    private val online: () -> Boolean = { true },
) {
    companion object {
        const val WATCH_FETCH_GAP_MS = 10 * 60_000L       // a watch's refresh request fetches at most this often
        const val MANUAL_FETCH_GAP_MS = 60_000L           // "Send to watch now" fetches at most this often
        const val PERIODIC_EARLY_MS = 5 * 60_000L         // WorkManager runs a little late or early: allow for it
        private val lock = Mutex()                        // one run at a time, whoever starts it
    }

    suspend fun run(reason: Reason, haveFetchedAt: Long? = null): Outcome = lock.withLock { runLocked(reason, haveFetchedAt) }

    private suspend fun runLocked(reason: Reason, haveFetchedAt: Long?): Outcome {
        val s = settings()
        var st = store.load()
        val now = clock()
        fun done(o: Outcome, status: WatchStatus? = null): Outcome {
            st = st.copy(lastMessage = o.message.take(200), lastRunAt = now, lastStatus = status?.name ?: st.lastStatus)
            store.save(st)
            log("$reason: ${o.message}")
            return o
        }
        if (!s.watchLink.enabled) return done(Outcome(false, false, "Sending to the watch is turned off."))
        val place = s.widgetPlace() ?: return done(Outcome(false, false, "No place to send yet."))
        val status = try { transport.status() } catch (e: Exception) { WatchStatus.UNAVAILABLE }
        if (status == WatchStatus.UNAVAILABLE) return done(Outcome(false, false, "Wear OS isn't available on this phone."), status)
        // Background runs with no watch to send to: nothing to do, no network used.
        if (status != WatchStatus.CONNECTED && reason == Reason.PERIODIC)
            return done(Outcome(false, false, "No watch with RBSB-Weather Watch is connected."), status)

        var fc = cached(place)?.takeIf { it.fetchedAt > 0 }
        val age = fc?.let { now - it.fetchedAt } ?: Long.MAX_VALUE
        val intervalMs = s.watchLink.intervalMinutes * 60_000L
        val wantFetch = when (reason) {
            // 0.8.2: at 15 minutes, 2 minutes' grace (as the refresh alarm), so the two never fetch 10 minutes apart
            Reason.PERIODIC -> age >= intervalMs - (if (intervalMs <= 15 * 60_000L) 2 * 60_000L else PERIODIC_EARLY_MS)
            Reason.RECONNECT -> age >= intervalMs && online()
            Reason.WATCH_REQUEST -> age >= WATCH_FETCH_GAP_MS && now - st.lastWatchFetchAt >= WATCH_FETCH_GAP_MS
            Reason.MANUAL -> now - st.lastManualFetchAt >= MANUAL_FETCH_GAP_MS
            Reason.FORECAST, Reason.CHECKS, Reason.SETTINGS -> fc == null
        }
        var fetched = false
        var fetchProblem: String? = null
        if (wantFetch) {
            try {
                fc = fetch(place)
                fetched = true
            } catch (e: Exception) {
                fetchProblem = e.message?.take(120) ?: "couldn't get the weather"
                log("$reason: fetch failed (${e.javaClass.simpleName})")
            }
            st = when (reason) {
                Reason.WATCH_REQUEST -> st.copy(lastWatchFetchAt = now)
                Reason.MANUAL -> st.copy(lastManualFetchAt = now)
                else -> st
            }
        }
        val weather = fc ?: return done(Outcome(false, fetched, "No weather to send yet" + (fetchProblem?.let { ": $it" } ?: ".")), status)

        // The six display settings (units, clock, animations, warning level): sent when they change.
        val ss = SnapshotBuilder.settings(s, now)
        val settingsDigest = sha(SettingsCodec.toJson(ss.copy(sentAt = 0)).toString())
        val force = reason == Reason.RECONNECT || reason == Reason.MANUAL ||
            (reason == Reason.WATCH_REQUEST && (haveFetchedAt == null || haveFetchedAt < weather.fetchedAt))
        if (force || settingsDigest != st.lastSettingsDigest) {
            try {
                transport.putSettings(SettingsCodec.encode(ss))
                st = st.copy(lastSettingsDigest = settingsDigest)
            } catch (e: Exception) { log("$reason: settings not sent (${e.javaClass.simpleName})") }
        }

        val snap = try {
            SnapshotBuilder.build(weather, shown(place, s, weather), now, st.sequence + 1, st.sourceId)
        } catch (e: CantSend) {
            return done(Outcome(false, fetched, e.message ?: "Can't send this forecast."), status)
        }
        val digest = SnapshotBuilder.contentDigest(snap)
        if (!force && digest == st.lastDigest)
            return done(Outcome(false, fetched, "The watch already has this weather."), status)
        val bytes = try { SnapshotCodec.encode(snap) } catch (e: IllegalArgumentException) {
            return done(Outcome(false, fetched, "Not sent: " + (e.message ?: "format problem").take(150)), status)
        }
        try {
            transport.putSnapshot(bytes)
        } catch (e: Exception) {
            return done(Outcome(false, fetched, "Couldn't hand the weather to Wear OS (${e.javaClass.simpleName})."), status)
        }
        st = st.copy(sequence = snap.sequence, lastDigest = digest, lastSentAt = now, lastSentFetchedAt = weather.fetchedAt,
            lastSentPlace = snap.place.name)
        val where = if (status == WatchStatus.CONNECTED) "Sent to the watch" else "Ready for the watch (it gets it when it connects)"
        return done(Outcome(true, fetched, "$where: ${snap.place.name}" + (fetchProblem?.let { " (couldn't refresh: $it)" } ?: "")), status)
    }

    private fun sha(t: String) = MessageDigest.getInstance("SHA-256").digest(t.toByteArray()).joinToString("") { "%02x".format(it) }
}
