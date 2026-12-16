# otonaru

asmr.one を視聴する Kotlin Multiplatform アプリ（iOS / Android / Desktop）。

```sh
./gradlew :desktopApp:run           # Desktop（VLC 3.x を入れるか ./desktopApp/fetch-vlc.sh を先に実行。配布物は libvlc 同梱）
./gradlew :androidApp:installDebug  # Android（Android SDK が必要）
./iosApp/generate.sh                # iOS（Mac + Xcode 26 + XcodeGen）
./gradlew :shared:jvmTest           # テスト
```

## ローカルサーバー

設定の「ローカルサーバー」に URL を入れると、asmr.one と同じ形の API を持つ手元のサーバー（[Kikoeru](https://github.com/Number178/kikoeru-express) など）の作品がダウンロードタブに並び、再生とダウンロードができます。使うのは次の 4 つで、ログインは不要なものに限ります。

| エンドポイント | 応答 |
|---|---|
| `GET /api/works?page=1` | `{"works": [{"id": 1, "title": "…"}], "pagination": {"currentPage": 1, "pageSize": 12, "totalCount": 1}}` |
| `GET /api/tracks/{id}` | `[{"type": "folder", "title": "…", "children": [{"type": "audio", "title": "…", "hash": "1/0", "mediaStreamUrl": "/api/media/stream/1/0"}]}]` |
| `GET /api/workInfo/{id}` か `GET /api/work/{id}` | `works` の 1 件と同じ形（再生画面から作品ページを開くとき） |
| `GET /api/cover/{id}` | カバー画像（作品に `mainCoverUrl` があれば不要） |

作品の `id` は整数で、`id` と `title` 以外の項目は省けます。`pagination` が無ければ 1 回の応答で全部とみなします。URL は絶対でも `/` からのパスでもかまいません。iOS の http は IP アドレスか `.local` の名前だけで使えます。

ソースは MIT License です。デスクトップ版の配布物は vlcj（GPL v3）と libvlc を含むため GPL v3 の条件で配布します（[THIRD_PARTY_NOTICES](desktopApp/appResources/common/THIRD_PARTY_NOTICES.txt)）。
