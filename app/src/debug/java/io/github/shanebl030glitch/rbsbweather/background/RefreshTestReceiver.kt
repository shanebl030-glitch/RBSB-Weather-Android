// Debug builds only: lets the emulator test (scripts/emulator/locked-refresh.sh) make the saved
// forecast old and set the refresh alarm a minute ahead, then check the weather is fetched while
// the phone is locked and idle; 0.8.2: set the refresh intervals for the 15-minute test. Only the
// shell can send it (android.permission.DUMP).
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.background

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import io.github.shanebl030glitch.rbsbweather.AppGraph
import io.github.shanebl030glitch.rbsbweather.data.ForecastCache
import java.io.File

class RefreshTestReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val g = AppGraph.get(context)
        when (intent.action) {
            "io.github.shanebl030glitch.rbsbweather.test.AGE" -> {
                val minutes = intent.getIntExtra("minutes", 180)
                val place = g.settings().widgetPlace() ?: return
                val fc = g.repo.cached(place) ?: return
                ForecastCache(File(context.filesDir, "forecasts")).save(fc.copy(fetchedAt = fc.fetchedAt - minutes * 60_000L))
                WeatherRefresh.log(context, "test: forecast made $minutes min older")
            }
            // 0.8.2: set the refresh intervals ("Refresh the weather" and the Galaxy Watch interval), in minutes
            "io.github.shanebl030glitch.rbsbweather.test.INTERVAL" -> {
                val s = g.settings()
                val phone = intent.getIntExtra("phone", s.refreshMinutes)
                val watch = intent.getIntExtra("watch", s.watchLink.intervalMinutes)
                g.store.save(s.copy(refreshMinutes = phone, watchLink = s.watchLink.copy(intervalMinutes = watch)).toJson().toString())
                g.liveSettings = null
                WeatherRefresh.log(context, "test: refresh every $phone min, watch interval $watch min")
                WeatherRefresh.schedule(context)
            }
            "io.github.shanebl030glitch.rbsbweather.test.ALARM_IN" -> {
                WeatherRefresh.schedule(context, intent.getIntExtra("seconds", 60) * 1000L)
            }
        }
    }
}
