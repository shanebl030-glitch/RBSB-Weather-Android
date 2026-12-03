// Where the Sun and Moon really are in a place's sky at an instant: azimuth and altitude (the Moon
// as seen from the ground, with its parallax), the Moon's bright limb and parallactic angle, and
// its phase. Plain Kotlin, worked out on the device from the Meeus series already in Moon.kt plus
// the topocentric correction (Meeus ch. 40). The method and its accuracy are in
// docs/SKY_PROJECTION.md; the shared reference (PyEphem, cross-checked with Astropy) is
// app/src/test/resources/sky_reference.json. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.data

import java.time.Instant
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan

object SkyPositions {
    /** A body is up when its centre's geometric altitude is above this (refraction + radius, as almanacs). */
    const val HORIZON = -0.833

    /** azimuth: degrees from north through east; altitude: degrees, geometric (no refraction). */
    data class Body(val azimuth: Double, val altitude: Double) {
        val up: Boolean get() = altitude > HORIZON
    }

    /**
     * brightLimb: position angle of the Moon's bright limb (from celestial north through east).
     * parallactic: the Moon's parallactic angle q. Seen from the ground the lit side points
     * brightLimb − parallactic counter-clockwise from the zenith.
     */
    data class Now(
        val sun: Body, val moon: Body, val brightLimb: Double, val parallactic: Double,
        val phaseAngle: Double, val illumination: Double,
    )

    private fun r(d: Double) = Math.toRadians(d)
    private fun d(x: Double) = Math.toDegrees(x)
    private fun mod(a: Double, m: Double) = ((a % m) + m) % m

    /** Azimuth and altitude from hour angle and declination (degrees), Meeus eq. 13.5-13.6. */
    fun altAz(hourAngle: Double, dec: Double, lat: Double): Body {
        val h = r(hourAngle); val de = r(dec); val la = r(lat)
        val alt = d(asin(sin(la) * sin(de) + cos(la) * cos(de) * cos(h)))
        val az = mod(d(atan2(sin(h), cos(h) * sin(la) - tan(de) * cos(la))) + 180.0, 360.0)
        return Body(az, alt)
    }

    fun at(t: Instant, lat: Double, lon: Double): Now {
        val jd = Moon.julianDay(t)
        val s = Moon.sunPosition(jd)
        val m = Moon.moonPosition(jd)
        val lst = Moon.gmst(jd) + lon
        val sun = altAz(lst - s.ra, s.dec, lat)

        // the Moon seen from the ground (observer at sea level), Meeus ch. 40
        val pi = asin(6378.14 / m.distKm)
        val u = atan(0.99664719 * tan(r(lat)))
        val rhoSin = 0.99664719 * sin(u)
        val rhoCos = cos(u)
        val h = r(lst - m.ra); val de = r(m.dec)
        val dRa = atan2(-rhoCos * sin(pi) * sin(h), cos(de) - rhoCos * sin(pi) * cos(h))
        val dec2 = atan2((sin(de) - rhoSin * sin(pi)) * cos(dRa), cos(de) - rhoCos * sin(pi) * cos(h))
        val ra2 = r(m.ra) + dRa
        val h2 = h - dRa
        val moon = altAz(d(h2), d(dec2), lat)

        val a0 = r(s.ra); val d0 = r(s.dec)
        val chi = mod(d(atan2(cos(d0) * sin(a0 - ra2), sin(d0) * cos(dec2) - cos(d0) * sin(dec2) * cos(a0 - ra2))), 360.0)
        val q = mod(d(atan2(sin(h2), tan(r(lat)) * cos(dec2) - sin(dec2) * cos(h2))), 360.0)
        val ph = Moon.phase(t)
        return Now(sun, moon, chi, q, ph.phaseAngle, ph.illumination)
    }
}
