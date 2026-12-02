// The version the app shows and the updater compares (Version.NAME) must be the version Android
// installs (versionName in app/build.gradle.kts). 0.7.3 was found still saying 0.7.2 on 3 Dec 2026.
// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.data

import io.github.shanebl030glitch.rbsbweather.BuildConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class VersionTest {
    @Test fun nameMatchesTheInstalledVersion() {
        assertEquals(BuildConfig.VERSION_NAME, Version.NAME)
    }

    @Test fun creditIsSpelledExactly() {
        assertEquals("Created By Shane BlackbuRn", Version.AUTHOR_CREDIT)
    }

    @Test fun theUpdaterDoesNotOfferTheRunningVersion() {
        assertTrue(Updates.compareVersions(Version.NAME, BuildConfig.VERSION_NAME) == 0)
    }
}
