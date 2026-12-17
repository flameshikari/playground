plugins {
    alias(libs.plugins.android.application)
}

android {
    namespace = "pw.hexed.barbetfix"
    compileSdk = 37

    defaultConfig {
        applicationId = "pw.hexed.barbetfix"
        minSdk = 34
        targetSdk = 34
        versionCode = 3
        versionName = "0.3"
    }

    System.getenv("DEBUG_KEYSTORE")?.let { path ->
        signingConfigs.getByName("debug").storeFile = file(path)
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    compileOnly(libs.xposed)
}
