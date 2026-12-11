import SwiftUI
import UIKit

/// Android 版と同じ Material 3 暖色スキーム（シード #8F4C38）から、iOS で使う役割だけを抜き出したもの。
/// 背景・文字色・素材はシステム標準に任せ（ダークモード、コントラスト強調、Liquid Glass に追従）、
/// MD3 の色はアクセントとコンテナにだけ使う。
enum Palette {
    static let primary = Color(light: 0x8F4C38, dark: 0xFFB5A0)
    static let primaryContainer = Color(light: 0xFFDBD1, dark: 0x723523)
    static let secondaryContainer = Color(light: 0xFFDBD1, dark: 0x5D4037)
    static let onSecondaryContainer = Color(light: 0x2C150F, dark: 0xFFDBD1)
    static let tertiary = Color(light: 0x6C5D2F, dark: 0xD8C58D)
    static let surfaceContainer = Color(light: 0xFCEAE5, dark: 0x271D1B)
}

private extension Color {
    init(light: UInt32, dark: UInt32) {
        self.init(uiColor: UIColor { $0.userInterfaceStyle == .dark ? UIColor(rgb: dark) : UIColor(rgb: light) })
    }
}

private extension UIColor {
    convenience init(rgb: UInt32) {
        self.init(
            red: CGFloat(rgb >> 16 & 0xFF) / 255,
            green: CGFloat(rgb >> 8 & 0xFF) / 255,
            blue: CGFloat(rgb & 0xFF) / 255,
            alpha: 1
        )
    }
}
