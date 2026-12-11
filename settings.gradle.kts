rootProject.name = "otonaru"

pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
    }
}
include(":shared")
include(":ui")
include(":androidApp")
include(":desktopApp")
