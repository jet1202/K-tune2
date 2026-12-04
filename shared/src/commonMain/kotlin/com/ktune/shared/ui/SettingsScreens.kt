package com.ktune.shared.ui

import com.ktune.shared.player.VolumeLeveler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Compress
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.LinearScale
import androidx.compose.material.icons.filled.Palette
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.unit.Dp
import com.ktune.shared.settings.AccentColor
import com.ktune.shared.settings.ThemeMode

import com.ktune.shared.session.SavedAccount
import androidx.compose.material3.IconButton
import androidx.compose.foundation.lazy.items

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Logout
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Equalizer
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.FastRewind
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.SignalCellularAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Slider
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.settings.EqualizerInfo
import com.ktune.shared.settings.SeekSecondsChoices
import com.ktune.shared.settings.Settings
import com.ktune.shared.settings.StreamQuality
import com.ktune.shared.settings.SourceIds
import com.ktune.shared.settings.lyricsSourceOrder
import com.ktune.shared.settings.songSourceLabel
import com.ktune.shared.settings.songSourceOrder
import androidx.compose.material.icons.filled.Lyrics
import androidx.compose.material.icons.filled.Source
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
        AlertDialog(
            onDismissRequest = { confirmLogout = null },
            title = { Text("${target.info?.name ?: "このアカウント"} からログアウトしますか？") },
            text = { Text("このアプリに保存したログイン情報を消します。ダウンロードした曲やアプリ内のプレイリストは消えません。") },
            confirmButton = { TextButton(onClick = { confirmLogout = null; onLogout(target.id) }) { Text("ログアウト") } },
            dismissButton = { TextButton(onClick = { confirmLogout = null }) { Text("キャンセル") } },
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
) {
    var picking by remember { mutableStateOf<QualityTarget?>(null) }
    var confirmDeleteDownloads by remember { mutableStateOf(false) }
    var pickingSeek by remember { mutableStateOf<Boolean?>(null) } // true: 早送り, false: 巻き戻し
    var pickingTheme by remember { mutableStateOf(false) }
    var pickingColor by remember { mutableStateOf<ColorTarget?>(null) }
    val dark = settings.isDarkTheme()

    LazyColumn(Modifier.fillMaxSize(), contentPadding = contentPadding) {
        item { SettingsHeader("音質") }
        QualityTarget.entries.forEach { target ->
            item {
                SettingsRow(
                    target.label,
                    summary = target.get(settings).label + (target.note?.let { "（$it）" } ?: ""),
                    icon = target.icon,
                    onClick = { picking = target },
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
            SettingsRow(
                "音量の正規化",
                summary = "曲ごとの音量の差をそろえて、どの曲も同じくらいの大きさで再生します",
                icon = Icons.Default.GraphicEq,
                onClick = { onChange { it.copy(normalizeVolume = !it.normalizeVolume) } },
                trailing = {
                    Switch(checked = settings.normalizeVolume, onCheckedChange = { v -> onChange { it.copy(normalizeVolume = v) } })
                },
            )
        }
        item {
            SettingsRow(
                "音量を一定にする",
                summary = "1曲の中で、小さい所を持ち上げ、大きい所を抑えて、音量の変化を少なくします。小さい音で聞くときや、周りがうるさいときに向いています",
                icon = Icons.Default.Compress,
                onClick = { onChange { it.copy(stableVolume = !it.stableVolume) } },
                trailing = {
                    Switch(checked = settings.stableVolume, onCheckedChange = { v -> onChange { it.copy(stableVolume = v) } })
                },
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
                    Slider(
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
                SettingsRow(
                    "Wi-Fi のときだけダウンロード",
                    summary = "モバイルデータのときは、Wi-Fi につながるまで待ちます",
                    icon = Icons.Default.Wifi,
                    onClick = { onChange { it.copy(downloadWifiOnly = !it.downloadWifiOnly) } },
                    trailing = { Switch(checked = settings.downloadWifiOnly, onCheckedChange = { v -> onChange { it.copy(downloadWifiOnly = v) } }) },
                )
            }
            item {
                SettingsRow(
                    "ダウンロードした曲をすべて削除",
                    summary = downloadSummary,
                    icon = Icons.Default.DeleteOutline,
                    onClick = onDeleteAllDownloads?.let { { confirmDeleteDownloads = true } },
                )
            }
        }

        item { SettingsHeader("テーマ") }
        item {
            SettingsRow("テーマ", summary = settings.themeMode.label, icon = Icons.Default.Contrast, onClick = { pickingTheme = true })
        }
        item {
            SettingsRow(
                "ハイライトカラー",
                summary = settings.accentColor.label,
                icon = Icons.Default.Palette,
                onClick = { pickingColor = ColorTarget.Accent },
                trailing = { ColorDot(settings.accentColor.color(dark), selected = false) },
            )
        }
        item {
            val seek = settings.seekBarColor
            SettingsRow(
                "シークバーの色",
                summary = seek?.label ?: "ハイライトカラーと同じ",
                icon = Icons.Default.LinearScale,
                onClick = { pickingColor = ColorTarget.SeekBar },
                trailing = { ColorDot((seek ?: settings.accentColor).color(dark), selected = false) },
            )
        }

        item { SettingsHeader("再生画面") }
        item {
            SettingsRow(
                "巻き戻し・早送りボタン",
                summary = "再生画面の前の曲・次の曲ボタンの外側に表示します",
                icon = Icons.Default.FastForward,
                onClick = { onChange { it.copy(seekButtons = !it.seekButtons) } },
                trailing = { Switch(checked = settings.seekButtons, onCheckedChange = { v -> onChange { it.copy(seekButtons = v) } }) },
            )
        }
        if (settings.seekButtons) {
            item {
                SettingsRow("巻き戻す秒数", summary = "${settings.seekBackSeconds}秒", icon = Icons.Default.FastRewind, onClick = { pickingSeek = false })
            }
            item {
                SettingsRow("早送りする秒数", summary = "${settings.seekForwardSeconds}秒", icon = Icons.Default.FastForward, onClick = { pickingSeek = true })
            }
        }

        item { SettingsHeader("情報") }
        item { SettingsRow("バージョン", summary = appVersion) }
        item { SettingsRow("ソースコード", summary = "github.com/jet1202/K-tune2（GPL-3.0）") }
        item { SettingsRow("オープンソースライセンス", summary = "使っているライブラリとそのライセンス", onClick = onOpenLicenses) }
    }

    picking?.let { target ->
        AlertDialog(
            onDismissRequest = { picking = null },
            title = { Text("${target.label}の音質") },
            text = {
                Column {
                    StreamQuality.entries.forEach { q ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onChange { target.set(it, q) }; picking = null }.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = target.get(settings) == q, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Column {
                                Text(q.label, style = MaterialTheme.typography.bodyLarge)
                                Text(q.description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { picking = null }) { Text("閉じる") } },
        )
    }
    if (confirmDeleteDownloads) {
        AlertDialog(
            onDismissRequest = { confirmDeleteDownloads = false },
            title = { Text("ダウンロードした曲をすべて削除しますか？") },
            text = { Text("$downloadSummary を削除します。ダウンロード中の曲も中止します。") },
            confirmButton = {
                TextButton(onClick = { confirmDeleteDownloads = false; onDeleteAllDownloads?.invoke() }) { Text("削除") }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteDownloads = false }) { Text("キャンセル") } },
        )
    }
    pickingSeek?.let { forward -> SeekSecondsDialog(forward, settings, onChange, onDismiss = { pickingSeek = null }) }
    if (pickingTheme) {
        AlertDialog(
            onDismissRequest = { pickingTheme = false },
            title = { Text("テーマ") },
            text = {
                Column {
                    ThemeMode.entries.forEach { mode ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onChange { it.copy(themeMode = mode) }; pickingTheme = false }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            RadioButton(selected = settings.themeMode == mode, onClick = null)
                            Spacer(Modifier.width(12.dp))
                            Text(mode.label, style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { pickingTheme = false }) { Text("閉じる") } },
        )
    }
    pickingColor?.let { target ->
        ColorPickerDialog(
            title = if (target == ColorTarget.Accent) "ハイライトカラー" else "シークバーの色",
            selected = if (target == ColorTarget.Accent) settings.accentColor else settings.seekBarColor,
            dark = dark,
            // シークバーは「ハイライトカラーと同じ」も選べる
            sameAsAccent = if (target == ColorTarget.SeekBar) settings.accentColor else null,
            onPick = { color ->
                onChange { if (target == ColorTarget.Accent) it.copy(accentColor = color ?: it.accentColor) else it.copy(seekBarColor = color) }
                pickingColor = null
            },
            onDismiss = { pickingColor = null },
        )
    }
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

@Composable
private fun SeekSecondsDialog(forward: Boolean, settings: Settings, onChange: ((Settings) -> Settings) -> Unit, onDismiss: () -> Unit) {
    val current = if (forward) settings.seekForwardSeconds else settings.seekBackSeconds
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (forward) "早送りする秒数" else "巻き戻す秒数") },
        text = {
            Column {
                SeekSecondsChoices.forEach { sec ->
                    Row(
                        Modifier.fillMaxWidth().clickable {
                            onChange { if (forward) it.copy(seekForwardSeconds = sec) else it.copy(seekBackSeconds = sec) }
                            onDismiss()
                        }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        RadioButton(selected = current == sec, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Text("${sec}秒", style = MaterialTheme.typography.bodyLarge)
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
            equalizerItems(settings, onChange, info)
        }
        balanceItems(settings, onChange)
    }
}

private fun LazyListScope.balanceItems(settings: Settings, onChange: ((Settings) -> Settings) -> Unit) {
    item { SettingsHeader("バランス") }
    item {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("左", style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(24.dp))
            Slider(
                value = settings.balance,
                onValueChange = { v -> onChange { it.copy(balance = (v * 20).roundToInt() / 20f) } },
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
private fun LazyListScope.equalizerItems(settings: Settings, onChange: ((Settings) -> Settings) -> Unit, info: EqualizerInfo) {
    val bands = info.bandFrequencies.size
    val levels = settings.equalizerLevels.takeIf { it.size == bands } ?: List(bands) { 0 }
    val enabled = settings.equalizerEnabled
        item {
            SettingsRow(
                "イコライザーを使う",
                onClick = { onChange { it.copy(equalizerEnabled = !it.equalizerEnabled) } },
                trailing = { Switch(checked = enabled, onCheckedChange = { v -> onChange { it.copy(equalizerEnabled = v) } }) },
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
                Slider(
                    value = levels[i].toFloat(),
                    onValueChange = { v ->
                        onChange { s ->
                            val current = s.equalizerLevels.takeIf { it.size == bands } ?: List(bands) { 0 }
                            s.copy(equalizerLevels = current.toMutableList().also { it[i] = v.roundToInt() }, equalizerPreset = -1)
                        }
                    },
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

private fun formatDb(millibels: Int): String {
    val db = millibels / 100.0
    val rounded = (abs(db) * 10).roundToInt() / 10.0
    return when {
        millibels > 0 -> "+${rounded}dB"
        millibels < 0 -> "-${rounded}dB"
        else -> "0dB"
    }
}

@Composable
fun SettingsHeader(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 16.dp, top = 24.dp, bottom = 4.dp),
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
