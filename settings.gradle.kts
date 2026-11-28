pluginManagement {
    includeBuild("build-logic")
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

rootProject.name = "cologne-navigator"

include(":app")
include(":core:model", ":core:network", ":core:database", ":core:data", ":core:ui", ":core:map")
include(
    ":feature:home",
    ":feature:journey",
    ":feature:departures",
    ":feature:lines",
    ":feature:alerts",
    ":feature:settings",
)
