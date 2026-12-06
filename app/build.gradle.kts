import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// Release signing: ~/.carrom-signing/keystore.properties (outside the repo; back up the .jks and passwords)
val keystoreProps = Properties().apply {
    File(System.getProperty("user.home"), ".carrom-signing/keystore.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
    signingConfigs {
        if (keystoreProps.isNotEmpty()) create("release") {
            storeFile = File(keystoreProps.getProperty("storeFile"))
            storePassword = keystoreProps.getProperty("storePassword")
            keyAlias = keystoreProps.getProperty("keyAlias")
            keyPassword = keystoreProps.getProperty("keyPassword")
        }
    }
    namespace = "com.vishwajit.carrom"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.vishwajit.carrom"
        minSdk = 24
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        // Google's public TEST ids by default; real ids come from ~/.gradle/gradle.properties (CARROM_ADMOB_*) in release only
        manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("String", "BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
        buildConfigField("String", "INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
    }
    buildFeatures { buildConfig = true }
    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfigs.findByName("release")?.let { signingConfig = it }
            (findProperty("CARROM_ADMOB_APP") as String?)?.let { manifestPlaceholders["admobAppId"] = it }
            (findProperty("CARROM_ADMOB_BANNER") as String?)?.let { buildConfigField("String", "BANNER_ID", "\"$it\"") }
            (findProperty("CARROM_ADMOB_INTERSTITIAL") as String?)?.let { buildConfigField("String", "INTERSTITIAL_ID", "\"$it\"") }
        }
    }
}
android.compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    testImplementation("junit:junit:4.13.2")
}
