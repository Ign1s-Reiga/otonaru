# otonaru

asmr.one を視聴する Kotlin Multiplatform アプリ（iOS / Android / Desktop）。

```sh
./gradlew :desktopApp:run           # Desktop（VLC 3.x を入れるか ./desktopApp/fetch-vlc.sh を先に実行。配布物は libvlc 同梱）
./gradlew :androidApp:installDebug  # Android（Android SDK が必要）
./iosApp/generate.sh                # iOS（Mac + Xcode 26 + XcodeGen）
./gradlew :shared:jvmTest           # テスト
```

ソースは MIT License です。デスクトップ版の配布物は vlcj（GPL v3）と libvlc を含むため GPL v3 の条件で配布します（[THIRD_PARTY_NOTICES](desktopApp/appResources/common/THIRD_PARTY_NOTICES.txt)）。
