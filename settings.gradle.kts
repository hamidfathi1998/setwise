rootProject.name = "SetWise"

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
        // The Plugin Portal redirects Central artifacts back to the first host.
        maven("https://repo1.maven.org/maven2/")
        gradlePluginPortal()
    }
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
        maven("https://repo1.maven.org/maven2/")
    }
}

plugins {
    // setup-build installs the required Azul JDK before Gradle starts on Actions.
    if (providers.environmentVariable("GITHUB_ACTIONS").orNull != "true") {
        id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
    }
}

include(":androidApp")
include(":desktopApp")
include(":shared")
include(":webApp")
include(":backend")
include(":backend:domain")
include(":backend:contract")
