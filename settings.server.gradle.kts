pluginManagement {
    repositories {
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "WESHOT-SERVER"
rootProject.buildFileName = "infrastructure/docker/build.server.gradle.kts"
include(":server")
