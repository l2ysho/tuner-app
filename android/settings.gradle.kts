pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "tuner"

// Dependency direction: core <- audio / ui <- app, as in apple/TunerKit.
include(":core", ":audio", ":ui", ":app")
