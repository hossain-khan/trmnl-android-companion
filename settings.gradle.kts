pluginManagement {
    includeBuild("build-logic")
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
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

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

rootProject.name = "trmnl-android-companion"

include(":app")
include(":core:model")
include(":core:security")
include(":core:network")
include(":core:sync")
include(":core:ui")
include(":feature:pairing")
include(":feature:dashboard")
include(":feature:privacy")
include(":source:health-connect")
include(":source:screen-time")
