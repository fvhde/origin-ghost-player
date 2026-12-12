import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
}

// Release signing is optional and driven by a local, gitignored keystore.properties (see README).
// Its absence must not break a fresh clone's `assembleDebug` — only assembleRelease needs it, and
// even that build still succeeds unsigned if the file is missing.
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}

android {
    // Source/R-class package only — distinct from applicationId below, which is what the OS
    // actually sees installed.
    namespace = "com.originghostplayer.android"

    compileSdk = 36

    defaultConfig {
        // applicationId is set per product flavor below — it's the load-bearing identity spoof,
        // see docs/DEV.md. minSdk/targetSdk/version are shared: same code, same release, two
        // identities.
        minSdk = 34
        targetSdk = 36
        versionCode = 15
        versionName = "1.1.0"
    }

    flavorDimensions += "identity"
    productFlavors {
        create("luna") {
            dimension = "identity"
            // Luna Music — bigger lockscreen widget + karaoke support in OriginPlayer that
            // the other identity doesn't get you. Same code otherwise.
            applicationId = "com.luna.music"
        }
        create("apple") {
            dimension = "identity"
            // Apple Music — for global ROMs. origin-island-mimic reports it working on global
            // OriginOS 7 (with NowPlayingNotification, which only global ROMs post). Not
            // whitelisted on the Chinese ROM, where it was tried in August.
            applicationId = "com.apple.android.music"
        }
    }

    signingConfigs {
        if (keystorePropsFile.exists()) {
            create("release") {
                storeFile = file(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Falls back to unsigned when no keystore.properties is present (e.g. a fresh clone),
            // so `assembleRelease` never hard-fails on a missing local secret.
            if (keystorePropsFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
}
