// Horizon Mobile's Android project (docs/android.md). Built with Gradle 8.14.3; the repository keeps no wrapper jar.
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

rootProject.name = "horizon-mobile"
include(":app")
