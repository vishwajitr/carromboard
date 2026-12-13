import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}
// Firebase Analytics: enabled once app/google-services.json (from the Firebase console, package com.vishwajit.carrom) is present
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")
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
        versionCode = 4
        versionName = "1.3"
        // Google's public TEST ids by default; real ids come from ~/.gradle/gradle.properties (CARROM_ADMOB_*) in release only
        manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
        buildConfigField("String", "BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
        buildConfigField("String", "INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
        buildConfigField("String", "REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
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
            // rewarded: real unit from CARROM_ADMOB_REWARDED; without it the release build hides the "watch ad" offers
            buildConfigField("String", "REWARDED_ID", "\"${findProperty("CARROM_ADMOB_REWARDED") ?: ""}\"")
        }
    }
}
android.compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
dependencies {
    implementation("com.google.android.gms:play-services-ads:24.4.0")
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.firebase:firebase-analytics")
    testImplementation("junit:junit:4.13.2")
}
