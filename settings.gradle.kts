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
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "SP404MK2-ASCII-RANDOM-GEN"
include(":app")
include(":desktopApp")
include(":shared-ui")
include(":core:audio-dsp")
include(":core:storage")
include(":core:live-audio")
include(":core:trxs")
