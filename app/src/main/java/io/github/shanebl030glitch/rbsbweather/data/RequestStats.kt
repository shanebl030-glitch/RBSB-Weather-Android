// 0.8.3: counting the requests actually sent to weather services, and cleaning error messages
// for the refresh log.
//
// Shane, 6 Dec 2026: verify the real number of weather requests rather than relying on log
// messages, and don't lose useful error detail to the 120-character limit, without exposing API
// keys, credentials or private location information.
// - CountingHttp wraps the HTTP client the weather providers use (only they: place search and maps
//   aren't counted) and records each request before it is sent, so a failed one counts too. Only the
//   service's host name is kept, never the address, a key or a position.
// - The day's totals per service are kept in a small file, for Settings and the emulator test.
// - cleanMessage() keeps the whole message (up to 600 characters) but removes web addresses, key=value
//   parameters, the user's saved keys and coordinate pairs.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.data

import java.io.File
import java.time.LocalDate

/** The weather providers' HTTP client, counting every request it sends. */
class CountingHttp(private val inner: HttpClient) : HttpClient {
    override fun get(url: String, headers: Map<String, String>): String {
        RequestStats.record(url)
        return inner.get(url, headers)
    }
    override fun lastHeaders(): Map<String, String> = inner.lastHeaders()
}

object RequestStats {
    /** Where the day's totals are kept (set by the app; tests may leave it null: counts stay in memory). */
    @Volatile var file: File? = null
    private val onThisThread = ThreadLocal<Int>()
    private val today = linkedMapOf<String, Int>()
    private var day: String? = null

    /** Requests sent by this thread so far (to tell how many one refresh needed). */
    fun onThisThread(): Int = onThisThread.get() ?: 0

    fun hostOf(url: String): String = try { java.net.URI(url).host ?: "?" } catch (e: Exception) { "?" }

    fun record(url: String) {
        onThisThread.set(onThisThread() + 1)
        val host = hostOf(url)
        synchronized(this) {
            load()
            today[host] = (today[host] ?: 0) + 1
            save()
        }
    }

    /** Requests per weather service today (host → count). */
    fun today(): Map<String, Int> = synchronized(this) { load(); LinkedHashMap(today) }

    private fun load() {
        val d = LocalDate.now().toString()
        if (day == d) return
        today.clear(); day = d
        val f = file ?: return
        try {
            val lines = f.takeIf { it.exists() }?.readLines() ?: return
            if (lines.firstOrNull() != d) return                       // another day: start again
            lines.drop(1).forEach { l -> l.split(" ").takeIf { it.size == 2 }?.let { (h, n) -> n.toIntOrNull()?.let { today[h] = it } } }
        } catch (e: Exception) { }
    }

    private fun save() {
        val f = file ?: return
        try { f.writeText(day + "\n" + today.entries.joinToString("\n") { "${it.key} ${it.value}" } + "\n") } catch (e: Exception) { }
    }

    /** For tests. */
    fun resetForTest() = synchronized(this) { today.clear(); day = null; onThisThread.remove() }

    /** A friendly name for a weather service's host. */
    fun serviceName(host: String): String = when {
        host.endsWith("open-meteo.com") -> "Open-Meteo"
        host.endsWith("met.no") -> "MET Norway"
        host.endsWith("openweathermap.org") -> "OpenWeather"
        host.endsWith("weatherapi.com") -> "WeatherAPI.com"
        host.endsWith("visualcrossing.com") -> "Visual Crossing"
        host.endsWith("tomorrow.io") -> "Tomorrow.io"
        host.endsWith("weather.com") -> "Weather Underground"
        else -> host
    }
}

/** How much of an error message the refresh log keeps (it was 120 characters; 0.8.3). */
const val LOG_MESSAGE_MAX = 600

/**
 * An error message made safe for the log, whole up to [max] characters: web addresses, key=value
 * parameters, the given secrets (saved API keys) and coordinate pairs are replaced.
 */
fun cleanMessage(msg: String?, secrets: Collection<String> = emptyList(), max: Int = LOG_MESSAGE_MAX): String {
    var s = (msg ?: "").replace(Regex("\\s+"), " ").trim()
    secrets.filter { it.length >= 4 }.forEach { s = s.replace(it, "[key]") }
    s = s.replace(Regex("(?i)\\b[a-z][a-z0-9+.-]*://\\S+"), "[address]")
    s = s.replace(Regex("(?i)\\b(api_?key|appid|key|token|access_token|password|secret|lat|lon|latitude|longitude|location|q)=[^&\\s,;)]+"), "$1=[removed]")
    s = s.replace(Regex("-?\\d{1,3}\\.\\d{2,}\\s*,\\s*-?\\d{1,3}\\.\\d{2,}"), "[position]")
    if (s.isEmpty()) s = "no details"
    return if (s.length <= max) s else s.take(max - 1) + "…"
}
