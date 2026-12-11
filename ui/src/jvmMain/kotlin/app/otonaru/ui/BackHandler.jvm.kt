package app.otonaru.ui

import androidx.compose.runtime.Composable

// デスクトップはトップバーの戻るボタンのみ
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
