// Debug builds only: lets the emulator test (scripts/emulator/locked-refresh.sh) make the saved
// forecast old and set the refresh alarm a minute ahead, then check the weather is fetched while
// the phone is locked and idle. Only the shell can send it (android.permission.DUMP).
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
            "io.github.shanebl030glitch.rbsbweather.test.ALARM_IN" -> {
                WeatherRefresh.schedule(context, intent.getIntExtra("seconds", 60) * 1000L)
            }
        }
    }
}
