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
    if (providers.gradleProperty("freeperiod.ios").orNull == "true") {
        versionCatalogs.create("spikeLibs") {
            from(files("spike/libs.versions.toml"))
        }
    }
}

rootProject.name = "FreePeriod"
include(":engine", ":app", ":shared")
if (providers.gradleProperty("freeperiod.ios").orNull == "true") {
    include(":spike")
}
