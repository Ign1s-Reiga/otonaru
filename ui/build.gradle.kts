import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.android.kmp.library)
}

kotlin {
    android {
        namespace = "net.reiga7953.otonaru.ui"
        compileSdk { version = release(37) { minorApiLevel = 1 } } // Compose 1.13 / Coil 3.7 が 37.1 以上を要求
        minSdk = 26
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }
    jvm {
        compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
    }

    sourceSets {
        commonMain.dependencies {
            api(project(":shared"))
            api(libs.compose.material3)
            implementation(libs.compose.icons)
            implementation(libs.coil.compose)
            implementation(libs.coil.ktor)
        }
        androidMain.dependencies { implementation(libs.activity.compose) }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
        }
    }
}
