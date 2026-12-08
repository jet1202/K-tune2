package com.ktune.shared.ui

import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Sort
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderColors
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.SliderState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.SongSort
import sh.calvin.reorderable.ReorderableCollectionItemScope

/**
 * 1行の文字。幅に収まらないときだけ、少し待ってから横に流して全体を見せる（収まるときは動かない）。
 * 文字が変わったら（曲が替わったら）最初から流し直す。
 */
@Composable
fun MarqueeText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
) {
    key(text) {
        Text(
            text,
            modifier = modifier.basicMarquee(iterations = Int.MAX_VALUE, initialDelayMillis = 1_500, repeatDelayMillis = 2_000),
            style = style,
            color = color,
            fontWeight = fontWeight,
            maxLines = 1,
        )
    }
}

/** 曲一覧の上の「再生」「シャッフル」ボタン。[trailing] はその右に並べる（並べ替えのボタンなど）。 */
@Composable
fun PlayShuffleButtons(
    onPlay: () -> Unit,
    onShuffle: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        Button(onClick = onPlay, enabled = enabled) {
            Icon(Icons.Default.PlayArrow, contentDescription = null)
            Spacer(Modifier.size(4.dp))
            Text(tr("再生", "Play", "تشغيل", "Ludi"))
        }
        FilledTonalButton(onClick = onShuffle, enabled = enabled) {
            Icon(Icons.Default.Shuffle, contentDescription = null)
            Spacer(Modifier.size(4.dp))
            Text(tr("シャッフル", "Shuffle", "ترتيب عشوائي", "Miksi"))
        }
        trailing?.invoke()
    }
}

/**
 * 曲一覧の並べ方を選ぶアイコンのボタン。押すと [options] を出す。
 * 最初の選択肢（元の並び）以外を選んでいるときは、アイコンを色付きにして知らせる。
 */
@Composable
fun SongSortButton(sort: SongSort, options: List<SongSort>, onChange: (SongSort) -> Unit, modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        IconButton(onClick = { open = true }) {
            Icon(
                Icons.AutoMirrored.Filled.Sort,
                contentDescription = tr("並べ替え：${sort.label}", "Sort: ${sort.label}", "الترتيب: ${sort.label}", "Ordigo: ${sort.label}"),
                tint = if (sort != options.first()) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            Text(
                tr("並べ替え", "Sort by", "الترتيب حسب", "Ordigi laŭ"),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            )
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(option.label) },
                    onClick = { open = false; onChange(option) },
                    trailingIcon = if (option == sort) {
                        { Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary) }
                    } else null,
                )
            }
        }
    }
}

/** 画像と2行の文字（題名と説明）の行。プレイリストや共有フォルダの一覧に使う。 */
@Composable
fun TwoLineRow(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    artwork: @Composable () -> Unit,
    titleColor: Color = Color.Unspecified,
    trailing: (@Composable () -> Unit)? = null,
) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick)
            .padding(start = 16.dp, end = if (trailing != null) 4.dp else 16.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        artwork()
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, color = titleColor, maxLines = 1, overflow = TextOverflow.Ellipsis, style = MaterialTheme.typography.bodyLarge)
            if (subtitle.isNotEmpty()) {
                Text(
                    subtitle,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        trailing?.invoke()
    }
}

/** 一覧の画像の代わりに出す、アイコン入りの四角。 */
@Composable
fun IconTile(icon: ImageVector, container: Color, tint: Color = MaterialTheme.colorScheme.onSurface, size: Int = 56) {
    Surface(color = container, shape = RoundedCornerShape((size / 8).dp), modifier = Modifier.size(size.dp)) {
        Box(contentAlignment = Alignment.Center) { Icon(icon, null, tint = tint) }
    }
}

/** メニューの1項目。 */
@Composable
fun MenuItem(text: String, icon: ImageVector, onClick: () -> Unit) {
    DropdownMenuItem(text = { Text(text) }, leadingIcon = { Icon(icon, null) }, onClick = onClick)
}

/**
 * 並べ替えのつまみ。押さえて動かすと並べ替えられる。
 * [onDragStopped] は指を離したときに呼ぶ（そこで並べ替えを保存する）。
 */
@Composable
fun ReorderableCollectionItemScope.DragHandle(
    onDragStarted: () -> Unit,
    onDragStopped: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Icon(
        Icons.Default.DragHandle,
        contentDescription = tr("並べ替え", "Reorder", "إعادة الترتيب", "Reordigi"),
        tint = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.draggableHandle(onDragStarted = { onDragStarted() }, onDragStopped = onDragStopped).then(modifier),
    )
}

/**
 * 値を外から渡すスライダー。動かすと [onValueChange] に新しい値が届くので、それを [value] に戻して使う。
 * [steps] があれば、その刻みに合わせた値が届く。指を離したら [onValueChangeFinished] を呼ぶ。
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ValueSlider(
    value: Float,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    valueRange: ClosedFloatingPointRange<Float> = 0f..1f,
    steps: Int = 0,
    onValueChangeFinished: (() -> Unit)? = null,
    colors: SliderColors = SliderDefaults.colors(),
) {
    val state = remember(steps, valueRange) { SliderState(value, steps, valueRange) }
    // 動かしている間以外は、渡された値に合わせる（再生位置のように外で変わる値のため）
    if (!state.isDragging && state.value != value) state.value = value
    val latestChange by rememberUpdatedState(onValueChange)
    Slider(
        state = state,
        onValueChange = { latestChange(it) },
        modifier = modifier,
        enabled = enabled,
        onValueChangeFinished = onValueChangeFinished,
        colors = colors,
    )
}
