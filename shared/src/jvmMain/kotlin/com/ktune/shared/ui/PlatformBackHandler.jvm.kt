package com.ktune.shared.ui

import androidx.compose.runtime.Composable

// PC版では戻るボタンをUI上に出すので、ここでは何もしない
@Composable
actual fun PlatformBackHandler(enabled: Boolean, onBack: () -> Unit) = Unit
