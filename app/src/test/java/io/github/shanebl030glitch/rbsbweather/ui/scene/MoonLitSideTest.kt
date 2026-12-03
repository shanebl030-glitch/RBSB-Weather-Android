// The Moon's lit side, measured from the pixels of the real Moon picture the sky draws (NASA
// textures), against where it really is (docs/SKY_PROJECTION.md section 6): for reference moments
// in both hemispheres, by day and by night, with the Sun up and below the horizon. The direction is
// found by fitting the ideal lit half of the disc to the picture, which the texture's light and dark
// patches can't move (accurate to about 5 degrees between 10% and 97% lit, measured on 160 random
// renders during the investigation). Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui.scene

import android.graphics.Bitmap
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import io.github.shanebl030glitch.rbsbweather.data.SkyPositions
import io.github.shanebl030glitch.rbsbweather.data.SkyReference
import io.github.shanebl030glitch.rbsbweather.data.angleDiff
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.sqrt

/** Counter-clockwise-from-up direction of a rendered Moon's lit side, by fitting the ideal lit half. */
fun measuredLitSide(b: Bitmap, phaseAngle: Double): Double {
    val n = b.width
    val px = IntArray(n * n); b.getPixels(px, 0, n, 0, 0, n, n)
    val xs = ArrayList<Double>(); val ys = ArrayList<Double>(); val zs = ArrayList<Double>(); val v = ArrayList<Double>()
    for (j in 0 until n) for (i in 0 until n) {
        val x = (i + 0.5) / n * 2 - 1; val y = 1 - (j + 0.5) / n * 2; val r2 = x * x + y * y
        val p = px[j * n + i]
        if (r2 >= 0.98 || (p ushr 24) < 200) continue
        xs += x; ys += y; zs += sqrt(1 - r2)
        v += (((p shr 16) and 0xFF) + ((p shr 8) and 0xFF) + (p and 0xFF)).toDouble()
    }
    val mean = v.average(); val vc = v.map { it - mean }; val vv = vc.sumOf { it * it }
    val inc = Math.toRadians(phaseAngle)
    var best = -2.0; var bestD = 0
    for (d in 0 until 360) {
        val t = Math.toRadians(d.toDouble())
        val sx = sin(inc) * -sin(t); val sy = sin(inc) * cos(t); val sz = cos(inc)
        val m = DoubleArray(xs.size) { k -> if (xs[k] * sx + ys[k] * sy + zs[k] * sz > 0) 1.0 else 0.0 }
        val mm = m.average()
        var num = 0.0; var den = 0.0
        for (k in m.indices) { val mc = m[k] - mm; num += mc * vc[k]; den += mc * mc }
        val c = num / (sqrt(den * vv) + 1e-9)
        if (c > best) { best = c; bestD = d }
    }
    return bestD.toDouble()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MoonLitSideTest {
    @Test fun litSideIsWhereItReallyAppears() {
        MoonRender.init(RuntimeEnvironment.getApplication().assets)
        val w = 900; val h = 420
        // reference moments with the Moon up and 10-97% lit, every place, spread through the file
        val picks = SkyReference.rows.filter { it.moonAlt > 2 && it.moonAlt < 80 && it.illumination in 0.10..0.97 }
            .groupBy { it.place.name }.values.flatMap { rows -> rows.filterIndexed { i, _ -> i % 9 == 0 }.take(8) }
        assertTrue(picks.size >= 40)
        var worst = 0.0; var sunDown = 0; var south = 0; var north = 0
        for (r in picks) {
            val e = SceneEngine(clock = { r.t.toEpochMilli() })
            e.setSize(w, h)
            val fc = fcAt(r.place.lat, r.place.lon)
            e.setConditions(conditionsFromForecast(fc, r.t.toEpochMilli()))
            var shown: Conditions? = null
            val d = Drawn()
            CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, Canvas(ImageBitmap(w, h)), Size(w.toFloat(), h.toFloat())) {
                drawScene(e, 0f, false, d, moonImage = { _, c -> shown = c; null })
            }
            assertNotNull("${r.place.name} ${r.t}: no Moon drawn", shown)
            val c = shown!!
            val pic = MoonRender.render(128, c.moonPhaseAngle!!, c.moonLimb, c.southern, c.moonRotation)!!
            val got = measuredLitSide(pic, c.moonPhaseAngle!!)
            val want = d.moonLitAngle!!
            // and want is the true sky direction carried through the projection
            val s = SkyPositions.at(r.t, r.place.lat, r.place.lon)
            val (phi, _) = SkyProjection.moonTurn(s.brightLimb, s.parallactic, s.moon.azimuth, s.moon.altitude) { az, alt ->
                SkyProjection.placeRect(az, alt, r.place.lat, 0f, 0f, w.toFloat(), h.toFloat(), minOf(w, h) * 0.09f) }
            assertEquals(phi, want, 1e-6)
            val err = angleDiff(got, want)
            worst = maxOf(worst, err)
            assertTrue("${r.place.name} ${r.t}: lit side measured at $got, should be $want", err < 8.0)
            if (!s.sun.up) sunDown++
            if (r.place.lat < 0) south++ else north++
        }
        println("REPORT MOON LIT SIDE: ${picks.size} moments, worst %.1f degrees (sun down in $sunDown; south $south, north $north)".format(worst))
        assertTrue(sunDown > 5 && south > 10 && north > 10)
    }
}
