// Builds the provider chain from the settings (primary, then backups) and keeps API keys apart
// from the settings, in their own private store. Keys never appear in messages or the settings file.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.data

/** Where API keys are kept (a separate private SharedPreferences file on the phone, memory in tests). */
interface KeyStore {
    fun get(providerId: String): String?
    fun set(providerId: String, key: String?)
}

class MemoryKeys(private val map: MutableMap<String, String> = mutableMapOf()) : KeyStore {
    override fun get(providerId: String) = map[providerId]
    override fun set(providerId: String, key: String?) {
        if (key.isNullOrBlank()) map.remove(providerId) else map[providerId] = key.trim()
    }
}

/** A key is plain letters, digits and a few separators; anything else is a paste mistake. */
fun cleanKey(raw: String?): String? {
    val k = raw?.trim()?.removeSurrounding("\"")?.trim() ?: return null
    if (k.isEmpty()) return null
    require(k.length in 8..128 && k.all { it.isLetterOrDigit() || it in "-_." }) {
        "That doesn't look like an API key (letters and digits only, 8–128 characters)."
    }
    return k
}

class ProviderManager(
    private val http: HttpClient,
    val keys: KeyStore,
    private val settings: () -> Settings,
) {
    private val openMeteo = OpenMeteoProvider(OpenMeteo(http))
    private val metNo = MetNorwayProvider(MetNorway(http))
    private val keyed = mutableMapOf<String, Provider>()

    /** One provider object per service, so state such as One Call fallback lasts between updates. */
    fun provider(id: String): Provider? = when (id) {
        "open-meteo" -> openMeteo
        "met.no" -> metNo
        else -> synchronized(keyed) {
            keyed.getOrPut(id) {
                val key = { keys.get(id) }
                when (id) {
                    "openweather" -> OpenWeatherProvider(http, key)
                    "weatherapi" -> WeatherApiProvider(http, key)
                    "visualcrossing" -> VisualCrossingProvider(http, key)
                    "tomorrow" -> TomorrowProvider(http, key)
                    "wunderground" -> WundergroundProvider(http, key, { settings().option("wunderground", "station") })
                    else -> return null
                }
            }
        }
    }

    fun hasKey(id: String) = !keys.get(id).isNullOrBlank()

    /**
     * The chain to ask, in the user's order. 0.8.3 (Shane, 6 Dec 2026: no attempts or misleading
     * errors for providers without a key): a provider that needs a key and has none is skipped,
     * the primary too; the user's choice is kept in the settings, and Weather Providers shows
     * "no key yet: skipped". If that leaves nothing to ask, Open-Meteo (free, no key) is used so the
     * weather keeps working.
     */
    fun chain(): List<Provider> {
        val ids = settings().providers
        val usable = ids.mapNotNull { id ->
            val info = providerInfo(id) ?: return@mapNotNull null
            if (info.needsKey && !hasKey(id)) null else provider(id)
        }
        return if (usable.isEmpty() && ids.isNotEmpty()) listOf(openMeteo) else usable
    }

    /** 0.8.3: the chosen providers that are skipped for want of a key (names, in order). */
    fun skippedForNoKey(): List<String> = settings().providers.mapNotNull { id ->
        providerInfo(id)?.takeIf { it.needsKey && !hasKey(id) }?.name
    }

    /** 0.8.3: the saved keys, so messages can be cleaned of them before they're logged. */
    fun savedKeys(): List<String> = listOf("openweather", "weatherapi", "visualcrossing", "tomorrow", "wunderground").mapNotNull { keys.get(it) }
}
