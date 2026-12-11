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

## 開発ルール

- コミット / PR タイトル: [Conventional Commits](https://www.conventionalcommits.org/)
- バージョン: [Semantic Versioning](https://semver.org/)。`gradle.properties` の `otonaru.version` が唯一の値
- ブランチ: 機能ごとに `<type>/<hyphenated-abstract>`（例 `feat/segmented-downloader`）
