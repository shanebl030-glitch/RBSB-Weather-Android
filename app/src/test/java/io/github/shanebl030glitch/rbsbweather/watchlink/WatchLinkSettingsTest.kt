// 0.8.0: Settings → Galaxy Watch is saved and read back; bad or missing values fall back to the
// approved defaults (on, every 60 minutes) without touching the other settings. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.watchlink

import io.github.shanebl030glitch.rbsbweather.data.Settings
import io.github.shanebl030glitch.rbsbweather.data.WatchLinkSettings
import org.junit.Assert.assertEquals
import org.junit.Test

class WatchLinkSettingsTest {
    @Test fun `defaults are on, every 60 minutes`() {
        assertEquals(WatchLinkSettings(true, 60), Settings().watchLink)
        assertEquals(listOf(15, 30, 60, 120), WatchLinkSettings.INTERVALS)     // 0.8.2: 15 added (approved 5 Dec 2026)
    }

    @Test fun `saved and read back`() {
        for (i in WatchLinkSettings.INTERVALS) for (on in listOf(true, false)) {
            val s = Settings(watchLink = WatchLinkSettings(on, i), refreshMinutes = 15)
            val back = Settings.fromJson(s.toJson().toString())
            assertEquals(s.watchLink, back.watchLink)
            assertEquals(15, back.refreshMinutes)
        }
    }

    @Test fun `0_7_3 settings without the watch section get the defaults`() {
        val old = Settings(refreshMinutes = 60).toJson().apply { remove("watch_link") }.toString()
        val s = Settings.fromJson(old)
        assertEquals(WatchLinkSettings(), s.watchLink)
        assertEquals(60, s.refreshMinutes)
    }

    @Test fun `bad values fall back one by one`() {
        val j = Settings().toJson()
        j.put("watch_link", org.json.JSONObject().put("enabled", "yes").put("interval", 45))
        assertEquals(WatchLinkSettings(true, 60), Settings.fromJson(j.toString()).watchLink)
        j.put("watch_link", org.json.JSONObject().put("enabled", false).put("interval", 120))
        assertEquals(WatchLinkSettings(false, 120), Settings.fromJson(j.toString()).watchLink)
        j.put("watch_link", "nonsense")
        assertEquals(WatchLinkSettings(), Settings.fromJson(j.toString()).watchLink)
    }
}
