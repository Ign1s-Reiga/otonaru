#!/bin/sh
# 配布物に同梱する libvlc を取ってきて appResources/<os>/vlc に置く（CI 用。手元でも Git Bash / macOS で動く）。
# Linux はディストリビューションの VLC を使うので同梱しない。
set -eu
VLC_VERSION=3.0.24
# VideoLAN 公式の .sha256 の値。ミラーから取ったファイルが改ざん・破損していたら同梱せずに止める
WIN64_SHA256=fcf30850371ad10c9373cc4f0f4501e7dee49e3e9ae9f20c72fb2661a1ca6323
MAC_ARM64_SHA256=64a89d93cdd30b0e97131743e246373db82d6826ea882d265d46d74b136da2b7
# 取得元は公式。遅い環境では VLC_MIRROR で公式ミラーに差し替えられる
BASE="${VLC_MIRROR:-https://download.videolan.org/pub/videolan/vlc}/$VLC_VERSION"
cd "$(dirname "$0")"
tmp=$(mktemp -d)
trap 'rm -rf "$tmp"' EXIT

verify() {
    actual=$({ command -v sha256sum >/dev/null && sha256sum "$1"; } || shasum -a 256 "$1")
    actual=${actual%% *}
    if [ "$actual" != "$2" ]; then
        echo "SHA-256 が一致しません: $1 ($actual)" >&2
        exit 1
    fi
}

case "$(uname -s)" in
MINGW* | MSYS* | CYGWIN*)
    dest=appResources/windows-x64/vlc
    curl -fsSL --retry 3 --retry-all-errors -o "$tmp/vlc.zip" "$BASE/win64/vlc-$VLC_VERSION-win64.zip"
    verify "$tmp/vlc.zip" "$WIN64_SHA256"
    # Git for Windows に unzip が無い環境（GitHub Actions など）では 7-Zip で展開する
    if command -v unzip >/dev/null; then unzip -q "$tmp/vlc.zip" -d "$tmp"; else 7z x -y -o"$tmp" "$tmp/vlc.zip" >/dev/null; fi
    src="$tmp/vlc-$VLC_VERSION"
    rm -rf "$dest" && mkdir -p "$dest"
    cp "$src/libvlc.dll" "$src/libvlccore.dll" "$src/COPYING.txt" "$dest/"
    cp -R "$src/plugins" "$dest/plugins"
    ;;
Darwin)
    dest=appResources/macos-arm64/vlc
    curl -fsSL --retry 3 --retry-all-errors -o "$tmp/vlc.dmg" "$BASE/macosx/vlc-$VLC_VERSION-arm64.dmg"
    verify "$tmp/vlc.dmg" "$MAC_ARM64_SHA256"
    mkdir -p "$tmp/mnt"
    hdiutil attach -nobrowse -readonly -mountpoint "$tmp/mnt" "$tmp/vlc.dmg" >/dev/null
    app="$tmp/mnt/VLC.app/Contents"
    rm -rf "$dest" && mkdir -p "$dest"
    cp -R "$app/MacOS/lib" "$dest/lib"
    cp -R "$app/MacOS/plugins" "$dest/plugins"
    find "$app" -maxdepth 3 -name 'COPYING*' -exec cp {} "$dest/" \;
    hdiutil detach "$tmp/mnt" >/dev/null
    ;;
*)
    echo "Linux はシステムの VLC を使うので同梱しない"
    exit 0
    ;;
esac

# 音声の再生に使わない GUI・映像・字幕・配信出力系のプラグインは外して軽くする
# （Windows のみ。macOS はプラグインが平置きで名前から判別しにくいので外さない）
for dir in gui video_output video_filter video_splitter video_chroma visualization d3d9 d3d11 \
    text_renderer spu stream_out access_output mux services_discovery; do
    rm -rf "$dest/plugins/$dir"
done
# 一部を外したので、プラグイン一覧のキャッシュは起動時に作り直させる
rm -f "$dest/plugins/plugins.dat"
echo "libvlc $VLC_VERSION -> $dest ($(du -sh "$dest" | cut -f1))"
