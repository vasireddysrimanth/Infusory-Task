plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.example.modelviewer"
    compileSdk = 34
    defaultConfig {
        applicationId = "com.example.modelviewer"
        minSdk = 24; targetSdk = 34; versionCode = 1; versionName = "1.0"
        ndk { abiFilters += listOf("armeabi-v7a", "arm64-v8a") }
    }
    // Debug key keeps the APK installable. Use your own keystore if you prefer.
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
    androidResources { noCompress += "glb" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    kotlinOptions { jvmTarget = "17" }
}
dependencies {
    implementation("com.google.android.filament:filament-android:1.51.6")
    implementation("com.google.android.filament:gltfio-android:1.51.6")
}
