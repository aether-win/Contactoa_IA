pluginManagement {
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

rootProject.name = "Vinculo"

include(":app")
include(":core:model")
include(":core:data")
include(":core:designsystem")
include(":feature:contacts")
include(":feature:detail")
