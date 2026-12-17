import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Random

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.jetbrains.kotlin.plugin.serialization)
}

// Keep Git diagnostics and local signing information out of generated sources.
val revision = providers.exec {
    commandLine("git", "log", "-1", "--no-show-signature", "--format=%h %cd", "--date=format:%y%m%d")
    workingDir = rootProject.rootDir
    isIgnoreExitValue = true
}.standardOutput.asText.map { output ->
    Regex("([0-9a-f]{4,64}) ([0-9]{6})").matchEntire(output.trim())?.destructured
        ?.let { (hash, date) -> hash to date } ?: ("local" to "dev")
}

private val seed = providers.gradleProperty("PACKAGE_NAME_SEED").orElse("0").get().toLong()
private val myPackageName = genPackageName(seed)

private fun genPackageName(seed: Long): String {
    val ALPHA = "abcdefghijklmnopqrstuvwxyz"
    val ALPHADOTS = "$ALPHA....."

    val random = Random(seed)
    val len = 5 + random.nextInt(15)
    val builder = StringBuilder(len)
    var next: Char
    var prev = 0.toChar()
    for (i in 0 until len) {
        next = if (prev == '.' || i == 0 || i == len - 1) {
            ALPHA[random.nextInt(ALPHA.length)]
        } else {
            ALPHADOTS[random.nextInt(ALPHADOTS.length)]
        }
        builder.append(next)
        prev = next
    }
    if (!builder.contains('.')) {
        // Pick a random index and set it as dot
        val idx = random.nextInt(len - 2)
        builder[idx + 1] = '.'
    }
    return builder.toString()
}

android {
    compileSdk = 37
    namespace = "io.github.chsbuffer.revancedxposed"

    defaultConfig {
        minSdk = 27
        targetSdk = 37
        applicationId = myPackageName
        versionCode = 33
        versionName = revision.get().second
        buildConfigField("String", "COMMIT_HASH", "\"${revision.get().first}\"")
    }
    flavorDimensions += "abi"
    productFlavors {
        create("universal") {
            dimension = "abi"
        }
    }
    packaging.resources {
        excludes.addAll(
            arrayOf(
                "META-INF/**", "**.bin"
            )
        )
    }
    buildFeatures.buildConfig = true
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"
            )
            signingConfig = signingConfigs.getByName("debug")
        }
    }
    lint {
        checkReleaseBuilds = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
kotlin {
    compilerOptions {
        freeCompilerArgs.addAll(
            "-Xno-param-assertions",
            "-Xno-receiver-assertions",
            "-Xno-call-assertions"
        )
        jvmTarget = JvmTarget.JVM_17
    }
}
tasks.withType<Test> {
    useJUnitPlatform()
}

dependencies {
    implementation(files("../libs/dexkit-android.aar"))
    implementation(libs.flatbuffers.java) // dexkit dependency
    implementation(libs.annotation)
    implementation(libs.kotlinx.serialization.protobuf)
    implementation(libs.material)
    testImplementation(kotlin("test-junit5"))
    testImplementation(libs.junit.jupiter.params)
    testImplementation(libs.jadx.core)
    testImplementation(libs.slf4j.simple)
    compileOnly(libs.xposed)
    compileOnly(project(":stub"))
}

androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.packaging.resources.excludes.add("kotlin/**")
    }
}
