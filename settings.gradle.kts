rootProject.name = "K-tune2"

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
        maven("https://jitpack.io") {
            content {
                includeGroup("com.github.MetrolistGroup.innertubex")
                includeGroup("com.github.MetrolistGroup.quackjs")
            }
        }
        // PC版のアプリ内ブラウザ（KCEF）が使う
        maven("https://jogamp.org/deployment/maven") {
            content { includeGroupByRegex("""org\.jogamp.*""") }
        }
    }
}

include(":shared")
include(":androidApp")
include(":desktopApp")
