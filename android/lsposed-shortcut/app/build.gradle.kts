plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "pw.hexed.lsposed"
    compileSdk = 37

    defaultConfig {
        applicationId = "pw.hexed.lsposed"
        minSdk = 27
        targetSdk = 34
        versionCode = 100000
        versionName = "1.0.0"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
