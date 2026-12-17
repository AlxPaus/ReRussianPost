plugins {
    id("com.android.application")
    kotlin("plugin.compose")
}

android {
    namespace = "ru.posttrack.mobile"
    compileSdk = 36
    defaultConfig {
        applicationId = "ru.posttrack.mobile"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
    }
    buildFeatures { compose = true }
}

dependencies {
    implementation(project(":"))
    implementation("androidx.activity:activity-compose:1.12.3")
}
