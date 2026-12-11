import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.jvm)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.compose)
}

dependencies {
    implementation(project(":ui"))
    implementation(compose.desktop.currentOs)
    implementation(libs.coroutines.swing)
    implementation(libs.vlcj)
}

compose.desktop {
    application {
        mainClass = "net.reiga7953.otonaru.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "otonaru"
            // suggestRuntimeModules の結果 + HTTPS (ECDHE) 用の jdk.crypto.ec
            modules("java.instrument", "java.management", "jdk.unsupported", "jdk.crypto.ec")
            packageVersion = version.toString()
            windows { iconFile.set(project.file("icons/icon.ico")) }
            macOS {
                bundleID = "net.reiga7953.otonaru"
                iconFile.set(project.file("icons/icon.icns"))
            }
            linux { iconFile.set(project.file("src/main/resources/icon.png")) }
        }
    }
}
