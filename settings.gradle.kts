pluginManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}

dependencyResolutionManagement {
    repositories {
        google {
            mavenContent {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

val serverOnly = providers.gradleProperty("serverOnly").orNull?.toBoolean() == true

if (serverOnly) {
    rootProject.name = "VakEdit-Server"
    rootProject.buildFileName = "infrastructure/docker/build.server.gradle.kts"
    include(":server")
} else {
    rootProject.name = "VakEdit"
    enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

    include(":core:domain")
    include(":core:designsystem")
    include(":core:database")
    include(":core:network")
    include(":core:media-engine")
    include(":feature:projects")
    include(":feature:editor")
    include(":preview-catalog")
    include(":composeApp")
    include(":server")
}
