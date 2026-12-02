// Every location request the app makes is closed again: after the 20 s limit when no position
// comes (an emulator or a phone indoors with no fix), and straight away when the work is cancelled
// (Android stopping the background check). Added in the 0.7.3 stability investigation (2 Dec 2026):
// the stability audit once reported a request still open 50 s after the background check started.
// The audit log showed every request closing at its 20 s limit, so it was most likely the audit
// checking while the check was still waiting for GPS. This test pins the behaviour down on
// Android 10 (one update by listening) and Android 14 (getCurrentLocation), so a real leak would
// fail here. Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.background

import android.Manifest
import android.app.Application
import android.location.LocationManager
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
class LocationCleanupTest {
    private lateinit var app: Application
    private lateinit var lm: LocationManager

    @Before fun setUp() {
        app = ApplicationProvider.getApplicationContext()
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        lm = app.getSystemService(LocationManager::class.java)
        val s = shadowOf(lm)
        s.setLocationEnabled(true)
        s.setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        s.setProviderEnabled(LocationManager.NETWORK_PROVIDER, true)
        if (android.os.Build.VERSION.SDK_INT >= 31) s.setProviderEnabled(LocationManager.FUSED_PROVIDER, true)
        // no position anywhere: the slow path (fused or network for 20 s, then GPS for 20 s)
    }

    private fun open(): Int {
        shadowOf(Looper.getMainLooper()).idle()
        return listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER)
            .sumOf { p -> try { shadowOf(lm).getLegacyLocationRequests(p).size } catch (e: Exception) { 0 } }
    }

    private fun noPositionClosesEverything() = runTest {
        val job = async { LocationFinder.androidSource(app, staleMs = 0L).current() }
        runCurrent()
        assertEquals("the quick position request is open while waiting", 1, open())
        advanceTimeBy(LocationFinder.TIMEOUT_MS + 1)
        runCurrent()
        assertEquals("then only the GPS request is open", 1, open())
        advanceUntilIdle()
        assertNull(job.await())
        assertEquals("every request is closed when the check gives up", 0, open())
    }

    private fun cancellingClosesEverything() = runTest {
        val job = async { LocationFinder.androidSource(app, staleMs = 0L).current() }
        runCurrent()
        assertTrue(open() >= 1)
        job.cancel()                                   // Android stopping the background check
        runCurrent()
        assertEquals("cancelling closes the request at once", 0, open())
        advanceTimeBy(LocationFinder.TIMEOUT_MS * 3)   // and nothing opens one later
        runCurrent()
        assertEquals(0, open())
    }

    @Test @Config(sdk = [34]) fun android14NoPositionClosesEverything() = noPositionClosesEverything()
    @Test @Config(sdk = [34]) fun android14CancellingClosesEverything() = cancellingClosesEverything()
    @Test @Config(sdk = [29]) fun android10NoPositionClosesEverything() = noPositionClosesEverything()
    @Test @Config(sdk = [29]) fun android10CancellingClosesEverything() = cancellingClosesEverything()
}
