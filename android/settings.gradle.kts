pluginManagement {
    repositories {
        google {
            content {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google {
            content {
                includeGroupAndSubgroups("androidx")
                includeGroupAndSubgroups("com.android")
                includeGroupAndSubgroups("com.google")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "HCL"
include(":app")
include(":core")
project(":core").projectDir = file("engine/core")
include(":runtime")
project(":runtime").projectDir = file("engine/runtime")
include(":processors")
project(":processors").projectDir = file("engine/processors")
include(":touchagent")
project(":touchagent").projectDir = file("engine/touchagent")
