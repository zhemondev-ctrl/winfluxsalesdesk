plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}
android {
    namespace = "space.trendflux.winflux.agent"
    compileSdk = 35
    defaultConfig {
        applicationId = "space.trendflux.winflux.agent"
        minSdk = 26
        targetSdk = 35
        versionCode = 45
        versionName = "3.0.15"
    }
    // The company signing key, when the build is given one (GitHub secrets; never in the repo).
    // With the same key every build installs over the last; without it the build tools make a
    // throwaway key and the previous app must be uninstalled first.
    val companyKey = System.getenv("WINFLUX_KEYSTORE").orEmpty()
    if (companyKey.isNotBlank()) signingConfigs.create("company") {
        storeFile = file(companyKey)
        storePassword = System.getenv("WINFLUX_KEYSTORE_PASSWORD")
        keyAlias = System.getenv("WINFLUX_KEY_ALIAS")
        keyPassword = System.getenv("WINFLUX_KEY_PASSWORD")
    }
    buildTypes {
        debug { if (companyKey.isNotBlank()) signingConfig = signingConfigs.getByName("company") }
        release {
            isMinifyEnabled = false
            if (companyKey.isNotBlank()) signingConfig = signingConfigs.getByName("company")
        }
    }
    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    testOptions { unitTests.isReturnDefaultValues = true }
}
dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-core")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")
    testImplementation("junit:junit:4.13.2")
    // The phone has org.json built in; plain unit tests need the real library.
    testImplementation("org.json:json:20240303")
}
