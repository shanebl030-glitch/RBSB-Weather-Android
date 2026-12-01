// Pictures of the clear sky at fixed moments (sky_moments.json: the six test places at sunrise,
// midday, sunset and night on both solstices, polar day and night, and Shane's 30 Nov screenshot
// moment), drawn by the real scene code with the NASA Moon, into build/screens/sky-*.png. Each
// moment's forecast carries what a provider would send (local time, that day's sunrise and
// sunset), so the same test pictures the sky before and after the Sun and Moon correction.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui.scene

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.shanebl030glitch.rbsbweather.data.AUCKLAND
import io.github.shanebl030glitch.rbsbweather.data.Forecast
import io.github.shanebl030glitch.rbsbweather.data.parseForecast
import io.github.shanebl030glitch.rbsbweather.ui.resource
import org.json.JSONObject
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

data class SkyMoment(val name: String, val label: String, val lat: Double, val lon: Double, val utcMs: Long,
                     val local: String, val date: String, val sunrise: String?, val sunset: String?, val isDay: Boolean) {
    val file: String get() = "sky-" + (name + "-" + date + "-" + label).lowercase().replace(" ", "-")

    /** A clear-sky forecast for this moment, as a provider would send it. */
    fun forecast(): Forecast {
        val base = parseForecast(resource("openmeteo_forecast.json"), AUCKLAND.copy(name = name, latitude = lat, longitude = lon))
        val d0 = base.daily[0].copy(date = date, sunrise = sunrise, sunset = sunset, weatherCode = 0)
        return base.copy(current = base.current.copy(time = local, weatherCode = 0, cloudCover = 0.0, isDay = isDay, windDirection = 270.0, windSpeed = 8.0),
            daily = listOf(d0) + base.daily.drop(1), fetchedAt = utcMs)
    }

    companion object {
        val all: List<SkyMoment> by lazy {
            val a = JSONObject(resource("sky_moments.json")).getJSONArray("moments")
            (0 until a.length()).map { i -> a.getJSONObject(i).let { m ->
                SkyMoment(m.getString("name"), m.getString("label"), m.getDouble("lat"), m.getDouble("lon"), m.getLong("utcMs"),
                    m.getString("local"), m.getString("date"), m.optString("sunrise").takeIf { !m.isNull("sunrise") },
                    m.optString("sunset").takeIf { !m.isNull("sunset") }, m.getBoolean("isDay"))
            } }
        }
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SkyMomentsTest {
    @Test fun pictureEachMoment() {
        MoonRender.init(RuntimeEnvironment.getApplication().assets)
        val out = File("build/screens").apply { mkdirs() }
        val w = 900; val h = 420
        var drawn = 0
        for (m in SkyMoment.all) {
            val e = SceneEngine(seed = 7, clock = { m.utcMs })
            e.setSize(w, h)
            e.setConditions(conditionsFromForecast(m.forecast(), m.utcMs))
            repeat(8) { e.advance(0.1) }
            val img = ImageBitmap(w, h)
            val d = Drawn()
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(img), Size(w.toFloat(), h.toFloat())) {
                drawScene(e, 18f, true, d, moonImage = { px, c ->
                    c.moonPhaseAngle?.let { MoonRender.render(px, it, c.moonLimb, c.southern, c.moonRotation)?.asImageBitmap() } })
            }
            val b = img.asAndroidBitmap()
            File(out, m.file + ".png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            println("SKY ${m.file} sun=${d.sun} moon=${d.moon}")
            drawn++
        }
        assertTrue(drawn == SkyMoment.all.size && drawn >= 50)
    }
}
