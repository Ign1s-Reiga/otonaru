plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

android {
    namespace = "net.reiga7953.otonaru.android"
    compileSdk { version = release(37) { minorApiLevel = 1 } } // Compose 1.13 / Coil 3.7 が 37.1 以上を要求

    defaultConfig {
        applicationId = "net.reiga7953.otonaru"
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

    // 更新インストールできるよう、リリースは Secrets の固定鍵（PKCS12、alias: otonaru）で署名する。
    // 鍵の無い環境（ローカル・フォーク）ではデバッグ鍵で代用する
    val keystore = providers.environmentVariable("ANDROID_KEYSTORE").orNull
    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = providers.environmentVariable("ANDROID_KEYSTORE_PASSWORD").get()
                keyAlias = "otonaru"
                keyPassword = storePassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs["debug"]
            // shortcut: R8 で縮小した APK を実機検証していないので無効。サイズが問題になったら有効化して実機で確認する
            isMinifyEnabled = false
        }
    }
}

dependencies {
    implementation(project(":ui"))
    implementation(libs.activity.compose)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
}
