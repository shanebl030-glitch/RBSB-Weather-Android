// 0.8.3: weather requests are counted where they're sent, and error messages are cleaned before
// they reach the refresh log. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.nio.file.Files

class RequestStatsTest {
    @Before fun clean() { RequestStats.file = null; RequestStats.resetForTest() }
    @After fun done() { RequestStats.file = null; RequestStats.resetForTest() }

    @Test fun everyRequestIsCountedByServiceBeforeItIsSentEvenIfItFails() {
        val http = CountingHttp { url, _ -> if (url.contains("met.no")) throw WeatherException("down") else "{}" }
        http.get("https://api.open-meteo.com/v1/forecast?latitude=-36.85&longitude=174.76", emptyMap())
        http.get("https://api.open-meteo.com/v1/forecast?latitude=-36.85&longitude=174.76", emptyMap())
        try { http.get("https://api.met.no/weatherapi/locationforecast/2.0/complete?lat=-36.85", emptyMap()) } catch (e: WeatherException) { }
        assertEquals(mapOf("api.open-meteo.com" to 2, "api.met.no" to 1), RequestStats.today())
        assertEquals(3, RequestStats.onThisThread())
        assertEquals("Open-Meteo", RequestStats.serviceName("api.open-meteo.com"))
        assertEquals("MET Norway", RequestStats.serviceName("api.met.no"))
    }

    @Test fun theDaysTotalsAreKeptInAFileWithHostsOnly() {
        val f = Files.createTempFile("requests", ".txt").toFile()
        RequestStats.file = f
        CountingHttp { _, _ -> "{}" }.get("https://api.tomorrow.io/v4/weather/forecast?location=-36.85,174.76&apikey=SECRETKEY123", emptyMap())
        val text = f.readText()
        assertTrue(text.contains("api.tomorrow.io 1"))
        assertFalse(text.contains("SECRETKEY123") || text.contains("-36.85") || text.contains("forecast"))
        RequestStats.resetForTest()                                                  // a new process reads the file back
        assertEquals(mapOf("api.tomorrow.io" to 1), RequestStats.today())
        f.delete()
    }

    @Test fun messagesKeepTheirDetailButLoseAddressesKeysAndPositions() {
        val long = "Couldn't get the weather. Tomorrow.io: Couldn't reach the weather service " +
            "(https://api.tomorrow.io/v4/weather/forecast?location=-36.85,174.76&apikey=SECRETKEY123).  ·  " +
            "Open-Meteo: The weather service took too long to answer.  ·  MET Norway: The weather service had a problem (HTTP 503)." +
            " key=abcdef appid=XYZ987 at -41.12, 175.07; saved key MYSAVEDKEY99 appears here"
        val c = cleanMessage(long, listOf("MYSAVEDKEY99"))
        for (bad in listOf("SECRETKEY123", "MYSAVEDKEY99", "abcdef", "XYZ987", "-36.85", "174.76", "-41.12", "https://"))
            assertFalse("leaked $bad: $c", c.contains(bad))
        // the useful part survives, beyond the old 120-character cut
        assertTrue(c.length > 120)
        assertTrue(c.contains("Open-Meteo: The weather service took too long to answer."))
        assertTrue(c.contains("MET Norway: The weather service had a problem (HTTP 503)."))
        assertTrue(c.contains("[address]") && c.contains("[key]") && c.contains("[position]"))
        assertTrue(cleanMessage("x".repeat(2000)).length <= LOG_MESSAGE_MAX)
        assertEquals("no details", cleanMessage(null))
    }
}
