// Created By Shane BlackbuRn
package io.github.shanebl030glitch.rbsbweather.data

import io.github.shanebl030glitch.rbsbweather.BuildConfig

object Version {
    /**
     * The version Android installs (versionName in app/build.gradle.kts), taken from the build so it
     * can never disagree again (0.7.3 once said 0.7.2). The development build says "0.8.0-dev".
     */
    val NAME: String = BuildConfig.VERSION_NAME
    const val AUTHOR_CREDIT = "Created By Shane BlackbuRn"
}
