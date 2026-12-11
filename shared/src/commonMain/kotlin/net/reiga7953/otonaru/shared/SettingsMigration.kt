package net.reiga7953.otonaru.shared

import kotlinx.io.files.Path
import kotlinx.io.files.SystemFileSystem

internal const val SETTINGS_FILE_NAME = "settings.json"

/**
 * 設定を置くディレクトリを決める。旧版の場所 [legacyDir] にだけ設定があれば [preferredDir] へ移す。
 * 移動先に既にあれば上書きしない。移せなかったときは旧版の場所を使い続け、設定やログインを失わない。
 */
fun settingsDir(legacyDir: String, preferredDir: String): String {
    val from = Path(legacyDir, SETTINGS_FILE_NAME)
    val to = Path(preferredDir, SETTINGS_FILE_NAME)
    if (!SystemFileSystem.exists(from) || SystemFileSystem.exists(to)) return preferredDir
    return try {
        SystemFileSystem.createDirectories(Path(preferredDir))
        SystemFileSystem.atomicMove(from, to)
        preferredDir
    } catch (e: Exception) {
        legacyDir
    }
}
