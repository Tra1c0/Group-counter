import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Release builds get these from CI (tag v1.2.3 -> 1.2.3, run number -> version code).
val appVersion = (findProperty("appVersion") as String?) ?: "0.1.0-dev"
val appVersionCode = (findProperty("appVersionCode") as String?)?.toInt() ?: 1
// Signing comes only from the environment; the keystore never lives in the repository.
val keystoreFile: String? = System.getenv("GC_KEYSTORE_FILE")

android {
    namespace = "io.github.tra1c0.groupcounter"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.tra1c0.groupcounter"
        minSdk = 26
        targetSdk = 36
        versionCode = appVersionCode
        versionName = appVersion
        buildConfigField("String", "UPDATE_REPO", "\"tra1c0/group-counter\"")
    }

    buildFeatures {
        buildConfig = true
    }

    signingConfigs {
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("GC_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("GC_KEY_ALIAS")
                keyPassword = System.getenv("GC_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (keystoreFile != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(project(":core"))
}
