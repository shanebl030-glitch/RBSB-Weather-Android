// The Sun's and Moon's real positions against the shared reference (sky_reference.json: PyEphem,
// cross-checked with Astropy; the same file in the desktop and Galaxy Watch repositories). The
// worst differences are written to build/sky-accuracy.txt for the test report.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.data

import io.github.shanebl030glitch.rbsbweather.ui.resource
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest
import java.time.Instant
import kotlin.math.abs
import kotlin.math.cos

/** The shared reference, read once. */
object SkyReference {
    const val SHA256 = "1abc7060a50df218741ba5898f1a8fb59cdab86c88a329e2d12852ce257c8041"
    val text: String by lazy { resource("sky_reference.json") }
    val json: JSONObject by lazy { JSONObject(text) }
    data class Place(val name: String, val lat: Double, val lon: Double)
    val places: List<Place> by lazy {
        val a = json.getJSONArray("places"); (0 until a.length()).map { a.getJSONObject(it).let { p -> Place(p.getString("name"), p.getDouble("lat"), p.getDouble("lon")) } }
    }
    data class Row(val place: Place, val t: Instant, val sunAz: Double, val sunAlt: Double, val moonAz: Double, val moonAlt: Double,
                   val brightLimb: Double, val parallactic: Double, val illumination: Double)
    val rows: List<Row> by lazy {
        val a = json.getJSONArray("rows")
        (0 until a.length()).map { i -> a.getJSONObject(i).let { r ->
            Row(places[r.getInt("p")], Instant.ofEpochMilli(r.getLong("utcMs")), r.getDouble("sunAz"), r.getDouble("sunAlt"),
                r.getDouble("moonAz"), r.getDouble("moonAlt"), r.getDouble("brightLimb"), r.getDouble("parallactic"), r.getDouble("illumination"))
        } }
    }
}

fun angleDiff(a: Double, b: Double): Double = abs(((a - b) % 360.0 + 540.0) % 360.0 - 180.0)

class SkyPositionsTest {
    @Test fun referenceFileIsTheSharedOne() {
        val sha = MessageDigest.getInstance("SHA-256").digest(SkyReference.text.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
        assertEquals("sky_reference.json differs from the copy in the other RBSB-Weather repositories", SkyReference.SHA256, sha)
        assertEquals(2520, SkyReference.rows.size)
        assertEquals(listOf("Auckland", "East Tamaki", "Sydney", "London", "New York", "Singapore", "Tromso"), SkyReference.places.map { it.name })
    }

    @Test fun positionsMatchTheReference() {
        val worst = linkedMapOf<String, Pair<Double, String>>()
        fun note(k: String, v: Double, where: String) { if (v > (worst[k]?.first ?: -1.0)) worst[k] = v to where }
        for (r in SkyReference.rows) {
            val s = SkyPositions.at(r.t, r.place.lat, r.place.lon)
            val where = "${r.place.name} ${r.t}"
            note("sun altitude", abs(s.sun.altitude - r.sunAlt), where)
            if (r.sunAlt < 85) note("sun azimuth (on the sky)", angleDiff(s.sun.azimuth, r.sunAz) * cos(Math.toRadians(r.sunAlt)), where)
            note("moon altitude", abs(s.moon.altitude - r.moonAlt), where)
            if (r.moonAlt < 85) note("moon azimuth (on the sky)", angleDiff(s.moon.azimuth, r.moonAz) * cos(Math.toRadians(r.moonAlt)), where)
            note("illumination", abs(s.illumination - r.illumination), where)
            if (r.illumination in 0.03..0.97) note("bright limb", angleDiff(s.brightLimb, r.brightLimb), where)
            if (r.moonAlt > SkyPositions.HORIZON && r.moonAlt < 85) note("parallactic angle", angleDiff(s.parallactic, r.parallactic), where)
        }
        val report = worst.entries.joinToString("\n") { (k, v) -> "%-26s worst %.4f  (%s)".format(k, v.first, v.second) }
        File("build").mkdirs(); File("build/sky-accuracy.txt").writeText("SkyPositions.at against sky_reference.json (${SkyReference.rows.size} moments)\n$report\n")
        report.lines().forEach { println("REPORT SKY $it") }
        val limits = mapOf("sun altitude" to 0.02, "sun azimuth (on the sky)" to 0.02, "moon altitude" to 0.01, "moon azimuth (on the sky)" to 0.01,
            "illumination" to 0.0005, "bright limb" to 0.05, "parallactic angle" to 0.05)
        for ((k, lim) in limits) assertTrue("$k: ${worst[k]}", worst.getValue(k).first < lim)
    }

    @Test fun moonUpAgreesWithTheReferenceAndRiseTimes() {
        // up/down from the same horizon the rise/set times use: every reference moment more than
        // 0.05 degrees from the horizon agrees
        var checked = 0
        for (r in SkyReference.rows) {
            if (abs(r.moonAlt - SkyPositions.HORIZON) < 0.05) continue
            assertEquals("${r.place.name} ${r.t}", r.moonAlt > SkyPositions.HORIZON, SkyPositions.at(r.t, r.place.lat, r.place.lon).moon.up)
            checked++
        }
        assertTrue(checked > 2400)
    }
}
