plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.gms.google-services")
}

android {
    namespace = "com.xtra.noblimservice"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.xtra.noblimservice"
        minSdk = 26
        targetSdk = 35
        versionCode = 10000
        versionName = "1.0.0"
        val apiBaseUrl = System.getenv("NOBLIM_API_BASE_URL")?.trim()?.trimEnd('/')
            ?.takeIf { it.startsWith("https://") } ?: "https://noblim-api.onrender.com"
        buildConfigField("String", "NOBLIM_API_BASE_URL", "\"$apiBaseUrl\"")
    }

    // CI can provide a persistent debug keystore through GitHub Actions secrets.
    // Local builds without these environment variables keep Android's default debug signing.
    val noblimKeystorePath = System.getenv("NOBLIM_DEBUG_KEYSTORE_PATH")
    val noblimStorePassword = System.getenv("NOBLIM_DEBUG_STORE_PASSWORD")
    val noblimKeyAlias = System.getenv("NOBLIM_DEBUG_KEY_ALIAS")
    val noblimKeyPassword = System.getenv("NOBLIM_DEBUG_KEY_PASSWORD")
    val hasNoblimDebugSigning = listOf(
        noblimKeystorePath, noblimStorePassword, noblimKeyAlias, noblimKeyPassword
    ).all { !it.isNullOrBlank() }

    if (hasNoblimDebugSigning) {
        signingConfigs {
            create("noblimDebug") {
                storeFile = file(noblimKeystorePath!!)
                storePassword = noblimStorePassword!!
                keyAlias = noblimKeyAlias!!
                keyPassword = noblimKeyPassword!!
            }
        }
    }

    buildTypes {
        debug {
            // Keep the Firebase-registered applicationId in debug builds as well.
            versionNameSuffix = "-debug"
            if (hasNoblimDebugSigning) {
                signingConfig = signingConfigs.getByName("noblimDebug")
            }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Release signing stays in protected CI secrets, never in source control.
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    androidTestImplementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.activity:activity-compose:1.10.0")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("com.squareup.okhttp3:okhttp:4.12.0")

    // Firebase: user authentication and per-user cloud conversation storage.
    implementation(platform("com.google.firebase:firebase-bom:33.7.0"))
    implementation("com.google.android.gms:play-services-auth:21.3.0")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.9.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    testImplementation("junit:junit:4.13.2")
}
