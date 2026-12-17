plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "io.deepcontrol.mobile"
    compileSdk = 37

    defaultConfig {
        applicationId = "io.deepcontrol.mobile"
        minSdk = 26
        targetSdk = 34
        versionCode = 2
        versionName = "1.1"
    }

    val keys = file(System.getenv("DEEP_SIGN_DIR") ?: "${System.getProperty("user.home")}/.android/deep-control-signing")
    if (keys.resolve("key.p12").isFile) {
        signingConfigs.getByName("debug") {
            storeFile = keys.resolve("key.p12")
            storePassword = keys.resolve("password").readText().trim()
            keyPassword = storePassword
            keyAlias = "deepcontrol"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
