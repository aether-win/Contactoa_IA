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
include(":core:vcard")
include(":core:mmspdu")
include(":core:data")
include(":core:designsystem")
include(":core:messaging")
include(":core:calls")
include(":feature:contacts")
include(":feature:detail")
include(":feature:messaging")
include(":feature:editor")
include(":feature:groups")
include(":feature:phone")
include(":feature:incall")
include(":feature:settings")
