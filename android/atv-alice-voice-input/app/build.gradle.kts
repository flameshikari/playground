plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "pw.hexed.aliceinput"
    compileSdk = 37

    defaultConfig {
        applicationId = "pw.hexed.aliceinput"
        minSdk = 25
        targetSdk = 30
        versionCode = 4
        versionName = "0.4"
    }

    val data = file(System.getenv("XDG_DATA_HOME") ?: "${System.getProperty("user.home")}/.local/share")
    val previousKey = data.resolve("alice-android-bridge/development.jks")
    if (previousKey.isFile) {
        signingConfigs.getByName("debug") {
            storeFile = previousKey
            storePassword = "android"
            keyPassword = "android"
            keyAlias = "local"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
