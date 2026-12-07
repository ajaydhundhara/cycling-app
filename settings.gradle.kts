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

rootProject.name = "velo"

include(":app")

include(":core:model")
include(":core:common")
include(":core:design-system")
include(":core:datastore")
include(":core:database")
include(":core:location")
include(":core:permissions")
include(":core:tracking")
include(":core:bluetooth")
include(":core:export")
include(":core:platform")

include(":service:ride-tracking")

include(":domain:repository")
include(":domain:usecase")
include(":domain:calculation")
include(":domain:analytics")

include(":feature:home")
include(":feature:ride-setup")
include(":feature:live-ride")
include(":feature:ride-history")
include(":feature:ride-details")
include(":feature:progress")
include(":feature:settings")
include(":feature:sensor-management")
include(":feature:export")
