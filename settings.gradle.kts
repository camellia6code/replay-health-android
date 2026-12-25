pluginManagement {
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
plugins {
    id("org.gradle.toolchains.foojay-resolver-convention") version "1.0.0"
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "ReplayHealth"
include(":app")
include(":core:model")
include(":core:domain")
include(":core:database")
include(":core:data")
include(":core:designsystem")
include(":feature:home")
include(":feature:explore")
include(":feature:day")
include(":feature:memory")
include(":feature:postcard")
include(":feature:vault")
include(":feature:onboarding")
include(":feature:settings")
