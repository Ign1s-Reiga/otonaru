package net.reiga7953.otonaru.shared

import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 端末ごとの設定。`<configDir>/settings.json` に保存する。 */
@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val userName: String? = null,
    // shortcut: トークンは平文で保存（置き場所はアプリ専用の非公開領域）。端末の共有が懸念になったら Keychain / Keystore に移す
    val token: String? = null,
)
