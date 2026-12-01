// Where the Sun and Moon go on the screen: a view of the real sky looking towards the equator
// (north from the Southern Hemisphere, south from the Northern), the whole horizon across the
// width, altitude up the height. Also the Moon's turn, so its lit side is as it really appears,
// carried through the same projection; daylight and twilight from the Sun's real altitude; and
// which way the wind moves things on screen. Plain Kotlin, the same formulas as the desktop and
// the Galaxy Watch: docs/SKY_PROJECTION.md. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.ui.scene

import io.github.shanebl030glitch.rbsbweather.data.SkyPositions
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.math.sqrt

object SkyProjection {
    const val HORIZON = SkyPositions.HORIZON

    /** The direction the view looks: north (0) from the Southern Hemisphere, south (180) from the Northern. */
    fun facing(lat: Double): Double = if (lat < 0) 0.0 else 180.0

    /** +1 when east is on the right of the screen (looking north), -1 when it is on the left. */
    fun eastIsRight(lat: Double): Double = if (lat < 0) 1.0 else -1.0

    /** Azimuth relative to the facing direction, in [-180, 180); positive = to the viewer's right. */
    fun delta(azimuth: Double, lat: Double): Double = (((azimuth - facing(lat) + 540.0) % 360.0) + 360.0) % 360.0 - 180.0

    private fun vertical(alt: Double, top: Float, h: Float, rad: Float, base: Double): Double {
        val apex = top + max(1.35 * rad, 0.2 * h)
        val sy = (base - apex) / (90.0 - HORIZON)
        return base - (alt - HORIZON) * sy
    }

    /** A rectangular scene (app card, widget): x from azimuth across the whole horizon, y from altitude. */
    fun placeRect(azimuth: Double, altitude: Double, lat: Double, left: Float, top: Float, w: Float, h: Float, rad: Float): Pair<Double, Double> {
        val x = left + w * (0.5 + delta(azimuth, lat) / 360.0)
        val y = vertical(altitude, top, h, rad, (top + h + 1.05 * rad).toDouble())
        return x to y
    }

    /** A round scene (watch): the horizon 80% down the circle, x scaled to the circle's width at each height. */
    fun placeRound(azimuth: Double, altitude: Double, lat: Double, left: Float, top: Float, w: Float, h: Float, rad: Float): Pair<Double, Double> {
        val cx = left + w / 2.0; val cy = top + h / 2.0; val rr = minOf(w, h) / 2.0
        val y = vertical(altitude, top, h, rad, cy + 0.6 * rr + 1.05 * rad)
        val half = sqrt(max(rr * rr - (y - cy) * (y - cy), 0.0))
        return (cx + delta(azimuth, lat) / 180.0 * half) to y
    }

    /**
     * The x positions to draw a body at: its own, and a copy at the other end of the panorama when
     * it overlaps an edge (the point behind the viewer), so it slides off one side and onto the
     * other with no jump. reach: how far the body's glow extends, in pixels.
     */
    fun copiesRect(x: Double, left: Float, w: Float, reach: Float): List<Double> {
        val out = mutableListOf(x)
        if (x - reach < left) out += x + w
        if (x + reach > left + w) out += x - w
        return out
    }

    /**
     * The same for a round scene: a copy at the other end of the panorama (the mirrored side of the
     * circle at the same height) when the body is within reach of the point behind the viewer.
     */
    fun copiesRound(azimuth: Double, lat: Double, x: Double, y: Double, left: Float, top: Float, w: Float, h: Float, reach: Float): List<Double> {
        val cx = left + w / 2.0; val cy = top + h / 2.0; val rr = minOf(w, h) / 2.0
        val half = sqrt(max(rr * rr - (y - cy) * (y - cy), 0.0))
        val d = delta(azimuth, lat)
        if (half < 1e-6 || abs(d) < 180.0 - reach / half * 180.0) return listOf(x)
        val other = d - (if (d >= 0) 360.0 else -360.0)
        return listOf(x, cx + other / 180.0 * half)
    }

    /** Where a body goes, on a rectangular or a round scene. */
    fun place(round: Boolean, azimuth: Double, altitude: Double, lat: Double, w: Float, h: Float, rad: Float): Pair<Double, Double> =
        if (round) placeRound(azimuth, altitude, lat, 0f, 0f, w, h, rad) else placeRect(azimuth, altitude, lat, 0f, 0f, w, h, rad)

    /** The x positions to draw a body at (its own, plus its copy across the point behind the viewer). */
    fun copies(round: Boolean, azimuth: Double, lat: Double, x: Double, y: Double, w: Float, h: Float, reach: Float): List<Double> =
        if (round) copiesRound(azimuth, lat, x, y, 0f, 0f, w, h, reach) else copiesRect(x, 0f, w, reach)

    /**
     * The clockwise turn for the north-up Moon picture (MoonRender's rotation) so the lit side is
     * where it really appears: chi - q counter-clockwise from the zenith in the sky, carried onto the
     * screen through [place] by a small step (docs/SKY_PROJECTION.md section 6). Returns
     * (screen angle of the lit side, counter-clockwise from up; rotation).
     */
    fun moonTurn(brightLimb: Double, parallactic: Double, azimuth: Double, altitude: Double,
                 place: (Double, Double) -> Pair<Double, Double>): Pair<Double, Double> {
        val th = Math.toRadians(brightLimb - parallactic)
        val c = max(cos(Math.toRadians(altitude)), 0.01)
        val step = 0.01
        val (x1, y1) = place(azimuth, altitude)
        val (x2, y2) = place(azimuth - sin(th) * step / c, altitude + cos(th) * step)
        val phi = ((Math.toDegrees(atan2(-(x2 - x1), -(y2 - y1))) % 360.0) + 360.0) % 360.0
        val rot = (((brightLimb - phi) % 360.0) + 360.0) % 360.0
        return phi to rot
    }

    /** 0 night .. 1 day: 0.5 at sunrise and sunset, from the Sun's real altitude. */
    fun daylight(sunAltitude: Double): Double = (0.5 + (sunAltitude - HORIZON) / 12.0).coerceIn(0.0, 1.0)

    /** Dawn and dusk glow, strongest at sunrise and sunset. */
    fun twilight(sunAltitude: Double): Double = max(0.0, 1.0 - abs(sunAltitude - HORIZON) / 6.0)

    /** The Sun's orange tint when it is low. */
    fun warmth(sunAltitude: Double): Double = max(twilight(sunAltitude), (1.0 - (sunAltitude - HORIZON) / 25.0).coerceIn(0.0, 1.0))
}
