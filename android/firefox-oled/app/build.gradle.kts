plugins {
    id("com.android.application")
}

android {
    namespace = "pw.hexed.prettyfox"
    compileSdk = 37

    defaultConfig {
        applicationId = "pw.hexed.prettyfox"
        minSdk = 26
        targetSdk = 35
        versionCode = 59
        versionName = "2.8.4"
    }

    if (file("../debug/foxmonet-debug.keystore").isFile) {
        signingConfigs {
            getByName("debug") {
                storeFile = file("../debug/foxmonet-debug.keystore")
                storePassword = "android"
                keyAlias = "foxmonet-debug"
                keyPassword = "android"
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:101.0.1")
}
