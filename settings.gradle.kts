// RBSB-Weather for Android. Created By Shane BlackbuRn
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "RBSB-Weather-Android"
include(":app")
include(":sync")       // 0.8.0: the watch sync format, an exact copy of RBSB-Weather Watch's sync module
