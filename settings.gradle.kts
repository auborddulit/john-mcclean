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
rootProject.name = "john-mcclean"
include(":app")

// Kit graphisme commun (sous-module Git) : couleurs, police, composants.
include(":kit-base")
project(":kit-base").projectDir = file("kit-graphisme-app/kit-base")
include(":kit-compose")
project(":kit-compose").projectDir = file("kit-graphisme-app/kit-compose")
