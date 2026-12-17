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
        exclusiveContent {
            forRepository { maven("https://api.xposed.info") }
            filter { includeGroup("de.robv.android.xposed") }
        }
    }
}

rootProject.name = "playground"
for (name in listOf("atv-alice-voice-input", "deep-cube", "firefox-oled", "lsposed-shortcut", "pixel-5a-fixes", "respotified")) {
    include(":$name")
    project(":$name").projectDir = file("android/$name/app")
}
include(":stub")
project(":stub").projectDir = file("android/respotified/stub")
