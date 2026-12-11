plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "app.otonaru.android"
    compileSdk = 36

    defaultConfig {
        applicationId = "app.otonaru"
        minSdk = 26
        targetSdk = 36
        versionName = version.toString()
        // SemVer → versionCode: MAJOR*10000 + MINOR*100 + PATCH
        versionCode = versionName!!.substringBefore('-').split('.').map(String::toInt)
            .let { (major, minor, patch) -> major * 10_000 + minor * 100 + patch }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(libs.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
}
