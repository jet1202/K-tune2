package com.ktune.shared.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Source
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ktune.shared.AppInfo
import com.ktune.shared.player.VolumeLeveler
import com.ktune.shared.session.SavedAccount
import com.ktune.shared.settings.AccentColor
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.settings.SeekSecondsChoices
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.SourceIds
import com.ktune.shared.settings.StreamQuality
import com.ktune.shared.settings.ThemeMode
import com.ktune.shared.settings.lyricsSourceOrder
import com.ktune.shared.settings.songSourceLabel
import com.ktune.shared.settings.songSourceOrder
import kotlin.math.abs
import kotlin.math.roundToInt

/** 「アカウントの管理」画面。 */
@Composable
fun AccountScreen(
    accounts: List<SavedAccount>,
    activeId: String?,
    onSwitch: (String) -> Unit,
    onAddAccount: () -> Unit,
    onLogout: (String) -> Unit,
    contentPadding: PaddingValues,
) {
    var confirmLogout by remember { mutableStateOf<SavedAccount?>(null) }
    // 使用中のアカウントを先頭に
    val ordered = accounts.sortedBy { if (it.id == activeId) 0 else 1 }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        if (accounts.isEmpty()) {
            item {
                Text(
                    "ログインしていません。ログインすると、ライブラリや自分向けのおすすめが使えます。",
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        }
        items(ordered, key = { it.id }) { saved ->
            val active = saved.id == activeId
            Row(
                Modifier.fillMaxWidth().clickable(enabled = !active) { onSwitch(saved.id) }.padding(horizontal = 16.dp, vertical = 12.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AccountAvatar(saved.info, if (active) 56.dp else 44.dp)
                Spacer(Modifier.width(16.dp))
                Column(Modifier.weight(1f)) {
                    Text(saved.info?.name ?: "アカウント", style = MaterialTheme.typography.titleMedium, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal)
                    saved.info?.email?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall) }
                    Text(
                        if (active) "使用中" else "タップして切り替え",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (active) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = { confirmLogout = saved }) {
                    Icon(Icons.AutoMirrored.Filled.Logout, contentDescription = "ログアウト")
                }
            }
        }
        if (accounts.isNotEmpty()) item { HorizontalDivider() }
        item { SettingsRow("アカウントを追加", icon = Icons.Default.PersonAdd, onClick = onAddAccount) }
    }

    confirmLogout?.let { target ->
        ConfirmDialog(
            title = "${target.info?.name ?: "このアカウント"} からログアウトしますか？",
            text = "このアプリに保存したログイン情報を消します。ダウンロードした曲やアプリ内のプレイリストは消えません。",
            confirmLabel = "ログアウト",
            onConfirm = { onLogout(target.id) },
            onDismiss = { confirmLogout = null },
        )
    }
}

/** 設定画面。 */
@Composable
fun SettingsScreen(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
    equalizerAvailable: Boolean,
    onOpenEqualizer: () -> Unit,
    onOpenLyricsSources: () -> Unit,
    onOpenSongSources: () -> Unit,
    onOpenLicenses: () -> Unit,
    appVersion: String,
    contentPadding: PaddingValues,
    downloadSummary: String? = null,
    onDeleteAllDownloads: (() -> Unit)? = null,
    discordAvailable: Boolean = false,
    onCheckUpdate: (() -> Unit)? = null,
) {
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    val dark = settings.isDarkTheme()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { SettingsHeader("音質") }
        QualityTarget.entries.forEach { target ->
            item {
                SettingsRow(
                    target.label,
                    summary = target.get(settings).label + (target.note?.let { "（$it）" } ?: ""),
                    icon = target.icon,
                    onClick = { dialog = SettingsDialog.Quality(target) },
                )
            }
        }

        item { SettingsHeader("取得元") }
        item {
            SettingsRow(
                "曲の取得元",
                summary = settings.songSourceOrder.filter { it.enabled }.joinToString(" → ") { settings.songSourceLabel(it.id) }.ifBlank { "すべてオフ" },
                icon = Icons.Default.Source,
                onClick = onOpenSongSources,
            )
        }
        item {
            SettingsRow(
                "歌詞の取得元",
                summary = settings.lyricsSourceOrder.filter { it.enabled }.joinToString(" → ") { SourceIds.lyricsLabel(it.id) }.ifBlank { "すべてオフ" } +
                    if (settings.preferSyncedLyrics) "（同期歌詞を優先）" else "",
                icon = Icons.Default.Lyrics,
                onClick = onOpenLyricsSources,
            )
        }

        item { SettingsHeader("音声") }
        item {
            SwitchRow(
                "音量の正規化",
                summary = "曲ごとの音量の差をそろえて、どの曲も同じくらいの大きさで再生します",
                icon = Icons.Default.GraphicEq,
                checked = settings.normalizeVolume,
                onCheckedChange = { v -> onChange { it.copy(normalizeVolume = v) } },
            )
        }
        item {
            SwitchRow(
                "音量を一定にする",
                summary = "1曲の中で、小さい所を持ち上げ、大きい所を抑えて、音量の変化を少なくします。小さい音で聞くときや、周りがうるさいときに向いています",
                icon = Icons.Default.Compress,
                checked = settings.stableVolume,
                onCheckedChange = { v -> onChange { it.copy(stableVolume = v) } },
            )
        }
        if (settings.stableVolume) {
            item {
                // 動かしている間は画面だけ変え、指を離したら保存する
                var strength by remember(settings.stableVolumeStrength) {
                    mutableStateOf(settings.stableVolumeStrength.coerceIn(0.1f, VolumeLeveler.MAX_AMOUNT))
                }
                Column(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 8.dp)) {
                    Text(
                        "強さ: ${(strength * 100).roundToInt()}%" + if ((strength * 100).roundToInt() == (VolumeLeveler.DEFAULT_AMOUNT * 100).roundToInt()) "（標準）" else "",
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    ValueSlider(
                        value = strength,
                        onValueChange = { strength = (it * 10).roundToInt() / 10f },
                        onValueChangeFinished = { onChange { s -> s.copy(stableVolumeStrength = strength) } },
                        valueRange = 0.1f..VolumeLeveler.MAX_AMOUNT,
                        steps = 8,
                    )
                    Text(
                        "弱くすると曲の抑揚が多く残り、強くすると音量の差がより小さくなります",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        item {
            SettingsRow(
                "イコライザー・バランス",
                summary = listOf(
                    when {
                        !equalizerAvailable -> "イコライザーはこの端末では使えません"
                        settings.equalizerEnabled -> "イコライザー: オン"
                        else -> "イコライザー: オフ"
                    },
                    "バランス: ${balanceLabel(settings.balance)}",
                ).joinToString("　"),
                icon = Icons.Default.Equalizer,
                onClick = onOpenEqualizer,
            )
        }
        item {
            SettingsRow("出力", summary = "モノラルにすると、左右の音を混ぜて両耳から同じ音を出します", icon = Icons.Default.Headphones)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth().padding(start = 56.dp, end = 16.dp, bottom = 8.dp)) {
                listOf(false to "ステレオ", true to "モノラル").forEachIndexed { i, (mono, label) ->
                    SegmentedButton(
                        selected = settings.mono == mono,
                        onClick = { onChange { it.copy(mono = mono) } },
                        shape = SegmentedButtonDefaults.itemShape(i, 2),
                    ) { Text(label, maxLines = 1) }
                }
            }
        }

        if (downloadSummary != null) {
            item { SettingsHeader("ダウンロード") }
            item {
                SwitchRow(
                    "Wi-Fi のときだけダウンロード",
                    summary = "モバイルデータのときは、Wi-Fi につながるまで待ちます",
                    icon = Icons.Default.Wifi,
                    checked = settings.downloadWifiOnly,
                    onCheckedChange = { v -> onChange { it.copy(downloadWifiOnly = v) } },
                )
            }
            item {
                SettingsRow(
                    "ダウンロードした曲をすべて削除",
                    summary = downloadSummary,
                    icon = Icons.Default.DeleteOutline,
                    onClick = onDeleteAllDownloads?.let { { dialog = SettingsDialog.DeleteDownloads } },
                )
            }
        }

        if (discordAvailable) {
            item { SettingsHeader("Discord") }
            item {
                SwitchRow(
                    "再生中の曲を Discord に表示",
                    summary = "Discord のプロフィールに「〇〇を聴いています」と出します。一時停止すると消えます",
                    icon = Icons.Default.Share,
                    checked = settings.discordPresence,
                    onCheckedChange = { v -> onChange { it.copy(discordPresence = v) } },
                )
            }
        }

        item { SettingsHeader("テーマ") }
        item {
            SettingsRow("テーマ", summary = settings.themeMode.label, icon = Icons.Default.Contrast, onClick = { dialog = SettingsDialog.Theme })
        }
        item {
            SettingsRow(
                "ハイライトカラー",
                summary = settings.accentColor.label,
                icon = Icons.Default.Palette,
                onClick = { dialog = SettingsDialog.PickColor(ColorTarget.Accent) },
                trailing = { ColorDot(settings.accentColor.color(dark), selected = false) },
            )
        }
        item {
            val seek = settings.seekBarColor
            SettingsRow(
                "シークバーの色",
                summary = seek?.label ?: "ハイライトカラーと同じ",
                icon = Icons.Default.LinearScale,
                onClick = { dialog = SettingsDialog.PickColor(ColorTarget.SeekBar) },
                trailing = { ColorDot((seek ?: settings.accentColor).color(dark), selected = false) },
            )
        }

        item { SettingsHeader("再生画面") }
        item {
            SwitchRow(
                "巻き戻し・早送りボタン",
                summary = "再生画面の前の曲・次の曲ボタンの外側に表示します",
                icon = Icons.Default.FastForward,
                checked = settings.seekButtons,
                onCheckedChange = { v -> onChange { it.copy(seekButtons = v) } },
            )
        }
        if (settings.seekButtons) {
            item {
                SettingsRow("巻き戻す秒数", summary = "${settings.seekBackSeconds}秒", icon = Icons.Default.FastRewind, onClick = { dialog = SettingsDialog.SeekSeconds(forward = false) })
            }
            item {
                SettingsRow("早送りする秒数", summary = "${settings.seekForwardSeconds}秒", icon = Icons.Default.FastForward, onClick = { dialog = SettingsDialog.SeekSeconds(forward = true) })
            }
        }

        item { SettingsHeader("情報") }
        item { SettingsRow("バージョン", summary = appVersion) }
        item {
            SwitchRow(
                "新しいバージョンを通知",
                summary = "起動したときに GitHub を見て、新しいバージョンがあれば知らせます",
                checked = settings.checkUpdates,
                onCheckedChange = { v -> onChange { it.copy(checkUpdates = v) } },
            )
        }
        if (onCheckUpdate != null) item { SettingsRow("今すぐ確認", summary = "新しいバージョンがあるか調べます", onClick = onCheckUpdate) }
        item { SettingsRow("ソースコード", summary = AppInfo.SOURCE_URL.removePrefix("https://") + "（GPL-3.0）") }
        item { SettingsRow("オープンソースライセンス", summary = "使っているライブラリとそのライセンス", onClick = onOpenLicenses) }
    }

    val close = { dialog = null }
    when (val d = dialog) {
        null -> {}
        is SettingsDialog.Quality -> ChoiceDialog(
            title = "${d.target.label}の音質",
            options = StreamQuality.entries,
            selected = d.target.get(settings),
            label = { it.label },
            description = { it.description },
            onSelect = { q -> onChange { d.target.set(it, q) } },
            onDismiss = close,
        )
        SettingsDialog.DeleteDownloads -> ConfirmDialog(
            title = "ダウンロードした曲をすべて削除しますか？",
            text = "$downloadSummary を削除します。ダウンロード中の曲も中止します。",
            confirmLabel = "削除",
            onConfirm = { onDeleteAllDownloads?.invoke() },
            onDismiss = close,
        )
        is SettingsDialog.SeekSeconds -> ChoiceDialog(
            title = if (d.forward) "早送りする秒数" else "巻き戻す秒数",
            options = SeekSecondsChoices,
            selected = if (d.forward) settings.seekForwardSeconds else settings.seekBackSeconds,
            label = { "${it}秒" },
            onSelect = { sec -> onChange { if (d.forward) it.copy(seekForwardSeconds = sec) else it.copy(seekBackSeconds = sec) } },
            onDismiss = close,
        )
        SettingsDialog.Theme -> ChoiceDialog(
            title = "テーマ",
            options = ThemeMode.entries,
            selected = settings.themeMode,
            label = { it.label },
            onSelect = { mode -> onChange { it.copy(themeMode = mode) } },
            onDismiss = close,
        )
        is SettingsDialog.PickColor -> {
            val accent = d.target == ColorTarget.Accent
            ColorPickerDialog(
                title = if (accent) "ハイライトカラー" else "シークバーの色",
                selected = if (accent) settings.accentColor else settings.seekBarColor,
                dark = dark,
                // シークバーは「ハイライトカラーと同じ」も選べる
                sameAsAccent = if (accent) null else settings.accentColor,
                onPick = { color ->
                    onChange { if (accent) it.copy(accentColor = color ?: it.accentColor) else it.copy(seekBarColor = color) }
                    close()
                },
                onDismiss = close,
            )
        }
    }
}

/** 設定画面から開くダイアログ。 */
private sealed interface SettingsDialog {
    data class Quality(val target: QualityTarget) : SettingsDialog
    data object DeleteDownloads : SettingsDialog
    data class SeekSeconds(val forward: Boolean) : SettingsDialog
    data object Theme : SettingsDialog
    data class PickColor(val target: ColorTarget) : SettingsDialog
}

private enum class ColorTarget { Accent, SeekBar }

@Composable
private fun ColorDot(color: Color, selected: Boolean, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Box(
        modifier.size(size).clip(CircleShape).background(color)
            .then(if (selected) Modifier.border(3.dp, MaterialTheme.colorScheme.onSurface, CircleShape) else Modifier),
        contentAlignment = Alignment.Center,
    ) {
        if (selected) Icon(Icons.Default.Check, contentDescription = null, tint = if (color.luminance() > 0.5f) Color.Black else Color.White, modifier = Modifier.size(size / 2))
    }
}

/** 色を丸いボタンで並べて選ぶダイアログ。[sameAsAccent] があれば「ハイライトカラーと同じ」も出す。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ColorPickerDialog(
    title: String,
    selected: AccentColor?,
    dark: Boolean,
    sameAsAccent: AccentColor?,
    onPick: (AccentColor?) -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            Column {
                if (sameAsAccent != null) {
                    Row(
                        Modifier.fillMaxWidth().clickable { onPick(null) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = selected == null, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text("ハイライトカラーと同じ", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        ColorDot(sameAsAccent.color(dark), selected = false)
                    }
                    Spacer(Modifier.height(8.dp))
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AccentColor.entries.forEach { c ->
                        Column(
                            Modifier.width(56.dp).clickable { onPick(c) },
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            ColorDot(c.color(dark), selected = selected == c, size = 44.dp)
                            Text(c.label, style = MaterialTheme.typography.labelSmall, maxLines = 1)
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text("閉じる") } },
    )
}

private enum class QualityTarget(val label: String, val icon: ImageVector, val note: String? = null) {
    Wifi("Wi-Fi", Icons.Default.Wifi),
    Mobile("モバイルデータ", Icons.Default.SignalCellularAlt),
    Download("ダウンロード", Icons.Default.Download);

    fun get(s: Settings): StreamQuality = when (this) {
        Wifi -> s.qualityWifi
        Mobile -> s.qualityMobile
        Download -> s.qualityDownload
    }

    fun set(s: Settings, q: StreamQuality): Settings = when (this) {
        Wifi -> s.copy(qualityWifi = q)
        Mobile -> s.copy(qualityMobile = q)
        Download -> s.copy(qualityDownload = q)
    }
}

/** イコライザー画面。 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EqualizerScreen(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
    /** 保存せずに変える（スライダーを動かしているあいだ）。指を離したら [onChange] で保存する。 */
    onPreview: ((Settings) -> Settings) -> Unit,
    info: EqualizerInfo?,
    contentPadding: PaddingValues,
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        if (info == null) {
            item {
                Text(
                    "この端末ではイコライザーを使えません",
                    modifier = Modifier.fillMaxWidth().padding(32.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            equalizerItems(settings, onChange, onPreview, info)
        }
        balanceItems(settings, onChange, onPreview)
    }
}

private fun LazyListScope.balanceItems(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
    onPreview: ((Settings) -> Settings) -> Unit,
) {
    item { SettingsHeader("バランス") }
    item {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("左", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(24.dp))
            ValueSlider(
                value = settings.balance,
                onValueChange = { v -> onPreview { it.copy(balance = (v * 20).roundToInt() / 20f) } },
                onValueChangeFinished = { onChange { it } },
                valueRange = -1f..1f,
                modifier = Modifier.weight(1f),
            )
            Text("右", style = MaterialTheme.typography.labelLarge, textAlign = TextAlign.End, modifier = Modifier.width(24.dp))
        }
    }
    item {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                balanceLabel(settings.balance),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
            )
            OutlinedButton(onClick = { onChange { it.copy(balance = 0f) } }, enabled = settings.balance != 0f) { Text("中央に戻す") }
        }
    }
}

/** バランスの表示。例: 「中央」「右 30%」（反対側をどれだけ小さくしたか）。 */
fun balanceLabel(balance: Float): String {
    val percent = (abs(balance) * 100).roundToInt()
    return when {
        percent == 0 -> "中央"
        balance < 0 -> "左 $percent%"
        else -> "右 $percent%"
    }
}

@OptIn(ExperimentalLayoutApi::class)
private fun LazyListScope.equalizerItems(
    settings: Settings,
    onChange: ((Settings) -> Settings) -> Unit,
    onPreview: ((Settings) -> Settings) -> Unit,
    info: EqualizerInfo,
) {
    val bands = info.bandFrequencies.size
    val levels = settings.equalizerLevels.takeIf { it.size == bands } ?: List(bands) { 0 }
    val enabled = settings.equalizerEnabled
    item {
        SwitchRow(
            "イコライザーを使う",
            checked = enabled,
            onCheckedChange = { v -> onChange { it.copy(equalizerEnabled = v) } },
        )
    }
    item { SettingsHeader("プリセット") }
    item {
        FlowRow(
            Modifier.fillMaxWidth().padding(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            info.presetNames.forEachIndexed { i, name ->
                FilterChip(
                    selected = settings.equalizerPreset == i,
                    enabled = enabled,
                    onClick = { onChange { it.copy(equalizerPreset = i, equalizerLevels = info.presetLevels(i)) } },
                    label = { Text(name) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = MaterialTheme.colorScheme.primary,
                        selectedLabelColor = MaterialTheme.colorScheme.onPrimary,
                    ),
                )
            }
        }
    }
    item { SettingsHeader("調整") }
    itemsIndexed(info.bandFrequencies) { i, hz ->
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatHz(hz), style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(64.dp))
            ValueSlider(
                value = levels[i].toFloat(),
                onValueChange = { v ->
                    onPreview { s ->
                        val current = s.equalizerLevels.takeIf { it.size == bands } ?: List(bands) { 0 }
                        s.copy(equalizerLevels = current.toMutableList().also { it[i] = v.roundToInt() }, equalizerPreset = -1)
                    }
                },
                onValueChangeFinished = { onChange { it } },
                valueRange = info.levelRange.first.toFloat()..info.levelRange.last.toFloat(),
                enabled = enabled,
                modifier = Modifier.weight(1f),
            )
            Text(
                formatDb(levels[i]),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(56.dp),
            )
        }
    }
    item {
        OutlinedButton(
            onClick = { onChange { it.copy(equalizerLevels = List(bands) { 0 }, equalizerPreset = -1) } },
            enabled = enabled,
            modifier = Modifier.padding(16.dp),
        ) { Text("フラットに戻す") }
    }
}

private fun formatHz(hz: Int): String = if (hz >= 1000) {
    val k = hz / 1000.0
    if (k == k.toInt().toDouble()) "${k.toInt()}kHz" else "${(k * 10).roundToInt() / 10.0}kHz"
} else "${hz}Hz"

private fun formatDb(millibels: Int): String = signedDb(millibels / 100.0, compact = true)

@Composable
fun SettingsHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp),
    )
}

/** スイッチの付いた設定の行。行のどこを押しても切り替わる。 */
@Composable
fun SwitchRow(
    title: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    summary: String? = null,
    icon: ImageVector? = null,
) {
    SettingsRow(
        title,
        summary = summary,
        icon = icon,
        onClick = { onCheckedChange(!checked) },
        trailing = { Switch(checked = checked, onCheckedChange = onCheckedChange) },
    )
}

@Composable
fun SettingsRow(
    title: String,
    summary: String? = null,
    icon: ImageVector? = null,
    onClick: (() -> Unit)? = null,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth()
            .let { if (onClick != null) it.clickable(onClick = onClick) else it }
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, null)
            Spacer(Modifier.width(16.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            summary?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        if (trailing != null) {
            Spacer(Modifier.width(12.dp))
            trailing()
        }
    }
}
