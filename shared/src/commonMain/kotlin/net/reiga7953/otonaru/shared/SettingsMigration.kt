package net.reiga7953.otonaru.shared

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

internal const val SETTINGS_FILE_NAME = "settings.json"

/**
 * 旧版が別の場所に置いた設定ファイルを [toDir] へ移す。
 * 移動先に既にあれば上書きしない。失敗しても起動は止めない（旧ファイルは残り、設定は初期値から始まる）。
 */
fun moveLegacySettings(fromDir: String, toDir: String) {
    val from = Path(fromDir, SETTINGS_FILE_NAME)
    val to = Path(toDir, SETTINGS_FILE_NAME)
    if (!SystemFileSystem.exists(from) || SystemFileSystem.exists(to)) return
    runCatching {
        SystemFileSystem.createDirectories(Path(toDir))
        SystemFileSystem.atomicMove(from, to)
    }
}
