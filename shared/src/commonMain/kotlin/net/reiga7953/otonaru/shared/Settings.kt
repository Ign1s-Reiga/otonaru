package net.reiga7953.otonaru.shared

import kotlinx.serialization.Serializable

enum class ThemeMode { SYSTEM, LIGHT, DARK }

/** 端末ごとの設定。`<configDir>/settings.json` に保存する。 */
@Serializable
data class Settings(
    val theme: ThemeMode = ThemeMode.SYSTEM,
)
