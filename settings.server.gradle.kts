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

rootProject.name = "VakEdit-Server"
rootProject.buildFileName = "infrastructure/docker/build.server.gradle.kts"
include(":server")
