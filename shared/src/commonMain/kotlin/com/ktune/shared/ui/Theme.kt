package com.ktune.shared.ui

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import com.ktune.shared.i18n.I18n
import com.ktune.shared.settings.AccentColor
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.ThemeMode

/** 再生位置のバー（シークバー・ミニプレイヤーの進み具合）の色。 */
val LocalSeekBarColor = staticCompositionLocalOf { Color.Unspecified }

fun AccentColor.color(dark: Boolean): Color = Color(if (dark) onDark else onLight)

/** ダークかライトか、ハイライトカラーから配色を作る。 */
fun ktuneColorScheme(dark: Boolean, accent: AccentColor = AccentColor.Pink): ColorScheme {
    val primary = accent.color(dark)
    return if (dark) {
        val background = Color(0xFF0E0E10)
        val surfaceVariant = Color(0xFF26262B)
        darkColorScheme(
            primary = primary,
            onPrimary = Color(0xFF14080B),
            primaryContainer = lerp(background, primary, 0.35f),
            onPrimaryContainer = Color(0xFFF5F0F2),
            secondaryContainer = lerp(surfaceVariant, primary, 0.14f),
            background = background,
            surface = background,
            surfaceVariant = surfaceVariant,
            surfaceContainer = Color(0xFF18181B),
        )
    } else {
        val background = Color(0xFFFAFAFB)
        val surfaceVariant = Color(0xFFE6E6EB)
        lightColorScheme(
            primary = primary,
            onPrimary = Color.White,
            primaryContainer = lerp(Color.White, primary, 0.2f),
            onPrimaryContainer = Color(0xFF1C1B1F),
            secondaryContainer = lerp(surfaceVariant, primary, 0.14f),
            background = background,
            surface = background,
            surfaceVariant = surfaceVariant,
            onSurfaceVariant = Color(0xFF5A5A63),
            surfaceContainer = Color(0xFFF0F0F3),
        )
    }
}

/** これまでの見た目（ダーク・ピンク）。ログイン画面などテーマを受け取らない所で使う。 */
val KtuneDarkColors: ColorScheme = ktuneColorScheme(dark = true)

/** 設定とシステムの状態から、ダークで表示するかを決める。 */
@Composable
fun Settings.isDarkTheme(): Boolean = when (themeMode) {
    ThemeMode.System -> isSystemInDarkTheme()
    ThemeMode.Dark -> true
    ThemeMode.Light -> false
}

/** 設定にしたがって配色とシークバーの色を決め、中身に適用する。 */
@Composable
fun KtuneTheme(settings: Settings, content: @Composable () -> Unit) {
    val dark = settings.isDarkTheme()
    val scheme = remember(dark, settings.accentColor) { ktuneColorScheme(dark, settings.accentColor) }
    val seekColor = (settings.seekBarColor ?: settings.accentColor).color(dark)
    // アラビア語は右から左に並べる
    val direction = if (I18n.language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    MaterialTheme(colorScheme = scheme) {
        CompositionLocalProvider(LocalSeekBarColor provides seekColor, LocalLayoutDirection provides direction, content = content)
    }
}

/**
 * 右から左の言語でも、左から右のままにする部分（シークバー・再生ボタン・左右のバランスなど）。
 * 時間の流れや左右の耳は、言語によって向きが変わらないため。
 */
@Composable
fun ForceLtr(content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr, content = content)
}
