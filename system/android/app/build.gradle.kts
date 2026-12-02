plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
val apiBase = providers.gradleProperty("rbApiBase").orElse("https://example.invalid").get()
android {
 namespace = "com.rbentregas.operacao"
 compileSdk = 36
 defaultConfig { applicationId = "com.rbentregas.operacao"; minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "0.1-dev"; buildConfigField("String", "API_BASE", "\"$apiBase\"") }
 buildFeatures { buildConfig = true }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
dependencies {
 implementation("androidx.core:core-ktx:1.17.0")
 implementation("androidx.activity:activity-ktx:1.11.0")
 implementation("androidx.camera:camera-core:1.5.3")
 implementation("androidx.camera:camera-camera2:1.5.3")
 implementation("androidx.camera:camera-lifecycle:1.5.3")
 implementation("androidx.camera:camera-view:1.5.3")
 implementation("com.google.mlkit:text-recognition:16.0.1")
 implementation("com.google.mlkit:barcode-scanning:17.3.0")
 implementation("androidx.work:work-runtime-ktx:2.12.0")
}
