# otonaru

asmr.one を視聴する Kotlin Multiplatform アプリ（iOS / Android / Desktop）。

```sh
./gradlew :desktopApp:run           # Desktop（VLC 3.x が必要）
./gradlew :androidApp:installDebug  # Android（Android SDK が必要）
./iosApp/generate.sh                # iOS（Mac + Xcode 26 + XcodeGen）
./gradlew :shared:jvmTest           # テスト
```
