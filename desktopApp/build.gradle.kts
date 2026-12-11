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
        mainClass = "app.otonaru.desktop.MainKt"
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "otonaru"
            // suggestRuntimeModules の結果 + HTTPS (ECDHE) 用の jdk.crypto.ec
            modules("java.instrument", "java.management", "jdk.unsupported", "jdk.crypto.ec")
            // shortcut: jpackage は MSI/DMG で MAJOR >= 1 を要求する。1.0.0 リリースまでは run のみで使う
            packageVersion = version.toString()
        }
    }
}
