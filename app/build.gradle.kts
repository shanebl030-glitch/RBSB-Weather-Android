// RBSB-Weather for Android. Created By Shane BlackbuRn
plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "io.github.shanebl030glitch.rbsbweather"
    compileSdk = 35

    defaultConfig {
        applicationId = "io.github.shanebl030glitch.rbsbweather"
        minSdk = 29                     // Android 10 and newer
        targetSdk = 35
        versionCode = 20                // 16 is the signed 0.7.2.1 rollback build; 17 was 0.8.0-dev, 18 0.8.1-dev, 19 0.8.2-dev
        versionName = "0.8.3"
    }

    signingConfigs {
        // Test builds (0.x) are signed with a test key kept in the repo, so each new
        // build installs over the last one. A real release key replaces it before any
        // public release (see README: "Signing").
        create("test") {
            storeFile = rootProject.file("keystore/rbsb-test.keystore")
            storePassword = "rbsbtest"
            keyAlias = "rbsbtest"
            keyPassword = "rbsbtest"
        }
    }

    buildTypes {
        getByName("debug") {
            signingConfig = signingConfigs.getByName("test")
            // 0.8.0: the development build is a separate app ("RBSB-Weather dev"), so it installs
            // beside the production app without touching it. Same package name and test key as
            // RBSB-Weather Watch's development build, which Wear OS needs to link the two.
            applicationIdSuffix = ".dev"
            versionNameSuffix = "-dev"
        }
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("test")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isIncludeAndroidResources = true
            isReturnDefaultValues = true
            // 0.8.0: where WatchPayloadExport writes the phone's payloads for the cross-device test
            all { it.systemProperty("rbsb.payloadDir", layout.buildDirectory.dir("watch-payloads").get().asFile.absolutePath) }
        }
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2025.05.01")
    implementation(composeBom)
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.0")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("androidx.work:work-runtime-ktx:2.10.1")         // background checks for warnings and quakes
    implementation(project(":sync"))                                   // 0.8.0: the watch sync format (shared with the watch)
    implementation("com.google.android.gms:play-services-wearable:20.0.1")       // 0.8.0: the Wear OS Data Layer
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.10.2")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")          // the real org.json for JVM tests
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.work:work-testing:2.10.1")        // 0.8.1: the background refresh job
    testImplementation(composeBom)
    testImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
