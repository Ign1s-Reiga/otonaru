# otonaru

asmr.one（Kikoeru 互換 API）を視聴するための Kotlin Multiplatform クライアント。

| ターゲット | UI | 再生 |
|---|---|---|
| iOS 26+ | SwiftUI + Liquid Glass | AVPlayer（バックグラウンド再生 / ロック画面操作） |
| Android 8.0+ | Compose Material 3（暖色テーマ） | Media3 `MediaSessionService`（バックグラウンド再生 / 通知操作） |
| Desktop (Windows / macOS / Linux) | Compose Material 3 | vlcj（要 VLC 3.x） |

共通ロジック（API・aria2 風の分割ダウンローダー）は `shared/` にあります。

## 構成

```
shared/      KMP: API クライアント, モデル, 分割ダウンローダー (android / jvm / ios)
ui/          Compose Multiplatform: Android と Desktop 共通の MD3 画面
androidApp/  Android アプリ (Media3)
desktopApp/  デスクトップアプリ (vlcj)
iosApp/      SwiftUI アプリ (XcodeGen)
```

## ビルド

JDK 17 以上が必要です。

### Desktop

```sh
./gradlew :desktopApp:run
```

再生には [VLC 3.x](https://www.videolan.org/)（64bit）のインストールが必要です。ダウンロード先は `~/Music/otonaru`。

### Android

Android SDK（compileSdk 36）を入れ、`local.properties` に `sdk.dir` を書くか `ANDROID_HOME` を設定してから:

```sh
./gradlew :androidApp:installDebug
```

### iOS（Mac + Xcode 26 が必要）

```sh
brew install xcodegen
./iosApp/generate.sh
open iosApp/Otonaru.xcodeproj
```

Kotlin の `Shared.framework` は Xcode のビルド前スクリプトで自動生成されます。

### テスト

```sh
./gradlew :shared:jvmTest
```

## ダウンロード

aria2 と同じ方式（HTTP Range による分割並列取得・`.partN` からのレジューム・リトライ）を
`shared/` の `SegmentedDownloader` に純 Kotlin で実装しています。外部バイナリに頼らないため
iOS でも同じコードが動きます。保存先は作品ごとに `<root>/<作品ID>/` で、作品情報とトラック一覧も
保存するのでオフラインでも詳細画面と再生が使えます。

## 開発ルール

- コミット / PR タイトル: [Conventional Commits](https://www.conventionalcommits.org/)
- バージョン: [Semantic Versioning](https://semver.org/)。`gradle.properties` の `otonaru.version` が唯一の値
- ブランチ: 機能ごとに `<type>/<hyphenated-abstract>`（例 `feat/segmented-downloader`）
