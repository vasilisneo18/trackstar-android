import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The phone app's release signing (keystore.properties, gitignored): the watch app must be signed
// with the same key as the phone app, or the two don't pair over the Data Layer.
val keystoreProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}

android {
    namespace = "com.vasilisneo.trackstar.wear"
    compileSdk = 36

    defaultConfig {
        // The same applicationId as the phone app: Wear OS pairs the two (Data Layer) by package
        // name and signing key, and Play ships it on the same listing's Wear OS track.
        applicationId = "com.vasilisneo.trackstar"
        minSdk = 30            // Wear OS 3
        targetSdk = 36
        // Play needs a versionCode of its own for the watch bundle: the phone's + 1,000,000, with
        // the same versionName (release.mjs bumps both together).
        versionCode = 1_000_036
        versionName = "1.4.0"
    }

    signingConfigs {
        if (keystoreProps.getProperty("storeFile") != null) {
            create("release") {
                // The path is relative to the phone app's module, like its own signing config.
                storeFile = rootProject.file("app").resolve(keystoreProps.getProperty("storeFile"))
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2025.05.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    // The logo splash (the phone's animated launch logo, played in the app).
    implementation("androidx.compose.animation:animation-graphics")
    implementation("androidx.compose.material:material-icons-extended")
    // Compose for Wear OS: Material 3 components (cards, buttons, pickers, time text), scaling
    // lazy lists and swipe-to-dismiss navigation.
    implementation("androidx.wear.compose:compose-material3:1.5.0")
    implementation("androidx.wear.compose:compose-foundation:1.5.0")
    implementation("androidx.wear.compose:compose-navigation:1.5.0")
    implementation("androidx.navigation:navigation-compose:2.9.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")
    implementation("androidx.lifecycle:lifecycle-service:2.9.0")
    // The phone ↔ watch link (Data Layer): today's plan, finished workouts and activities, and the
    // live mirrors of a workout or recording going on the other device.
    implementation("com.google.android.gms:play-services-wearable:19.0.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.8.1")
    // Health Services: the exercise behind a workout or recording (heart rate, calories, treadmill
    // distance) that also keeps the app running with the screen off.
    implementation("androidx.health:health-services-client:1.1.0-alpha05")
    implementation("com.google.guava:guava:33.3.1-android")
    // GPS route, pace and altitude on a watch with GPS.
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // The ongoing-activity chip on the watch face while something records.
    implementation("androidx.wear:wear-ongoing:1.0.0")
    implementation("androidx.wear:wear:1.3.0")
    implementation("com.google.code.gson:gson:2.11.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
}
