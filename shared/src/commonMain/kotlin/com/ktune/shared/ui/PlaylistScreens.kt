package com.ktune.shared.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.PlaylistAdd
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ktune.shared.i18n.tr
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song
import com.ktune.shared.model.SongSort
import com.ktune.shared.storage.LocalPlaylist
import com.ktune.shared.storage.LocalPlaylistStore
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState

/** プレイリストの名前を入力するダイアログ（新規作成・名前の変更）。 */
@Composable
fun PlaylistNameDialog(
    title: String,
    confirmLabel: String,
    initial: String = "",
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    // 変更のときは名前全体を選んでおき、そのまま打ち直せるようにする
    var field by remember { mutableStateOf(TextFieldValue(initial, TextRange(0, initial.length))) }
    val name = field.text
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = field,
                onValueChange = { field = it },
                label = { Text(tr("プレイリストの名前", "Playlist name", "اسم القائمة", "Nomo de la ludlisto")) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth().focusRequester(focus),
            )
        },
        confirmButton = { TextButton(onClick = { onConfirm(name.trim()) }, enabled = name.isNotBlank()) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text(tr("キャンセル", "Cancel", "إلغاء", "Nuligi")) } },
    )
}

/** 曲をどのプレイリストに追加するか選ぶダイアログ。新しいプレイリストも作れる。 */
@Composable
fun AddToPlaylistDialog(
    songCount: Int,
    playlists: List<LocalPlaylist>,
    onAdd: (LocalPlaylist) -> Unit,
    onCreate: (String) -> Unit,
    onDismiss: () -> Unit,
    /** 追加できる YouTube Music のプレイリスト（自分のもの）。 */
    remotePlaylists: List<MusicItem.CollectionItem> = emptyList(),
    onAddRemote: (MusicItem.CollectionItem) -> Unit = {},
) {
    var creating by remember { mutableStateOf(playlists.isEmpty()) }
    if (creating) {
        PlaylistNameDialog(
            title = tr("新しいプレイリスト", "New playlist", "قائمة جديدة", "Nova ludlisto"),
            confirmLabel = tr("作成して追加", "Create and add", "إنشاء وإضافة", "Krei kaj aldoni"),
            onConfirm = onCreate,
            onDismiss = { if (playlists.isEmpty()) onDismiss() else creating = false },
        )
        return
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (songCount == 1) tr("プレイリストに追加", "Add to playlist", "إضافة إلى قائمة", "Aldoni al ludlisto") else tr("${songCount}曲をプレイリストに追加", "Add to playlist", "إضافة إلى قائمة", "Aldoni al ludlisto")) },
        text = {
            LazyColumn(Modifier.heightIn(max = 360.dp)) {
                item {
                    Row(
                        Modifier.fillMaxWidth().clickable { creating = true }.padding(vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Default.Add, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(16.dp))
                        Text(tr("新しいプレイリスト", "New playlist", "قائمة جديدة", "Nova ludlisto"), color = MaterialTheme.colorScheme.primary, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                items(playlists, key = { it.id }) { p ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onAdd(p) }.padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        PlaylistArtwork(p, 40)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(p.name, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Text(tr("${p.songs.size}曲", "${p.songs.size} songs", "الأغاني: ${p.songs.size}", "${p.songs.size} kantoj"), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
                if (remotePlaylists.isNotEmpty()) {
                    item {
                        Text(
                            "YouTube Music",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 16.dp, bottom = 4.dp),
                        )
                    }
                    items(remotePlaylists, key = { "yt-${it.browseId}" }) { p ->
                        Row(
                            Modifier.fillMaxWidth().clickable { onAddRemote(p) }.padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Artwork(p.thumbnailUrl, 40.dp, shape = RoundedCornerShape(5.dp))
                            Spacer(Modifier.width(12.dp))
                            Column(Modifier.weight(1f)) {
                                Text(p.title, style = MaterialTheme.typography.bodyLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                if (p.subtitle.isNotBlank()) {
                                    Text(p.subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = { TextButton(onClick = onDismiss) { Text(tr("キャンセル", "Cancel", "إلغاء", "Nuligi")) } },
    )
}

/** プレイリストの画像：最初の曲のジャケット。曲がなければアイコン。 */
@Composable
fun PlaylistArtwork(playlist: LocalPlaylist, sizeDp: Int) {
    val first = playlist.songs.firstOrNull()
    if (first != null) {
        Artwork(first.thumbnailUrl, sizeDp.dp, shape = RoundedCornerShape((sizeDp / 8).dp))
    } else {
        Surface(
            color = MaterialTheme.colorScheme.surfaceVariant,
            shape = RoundedCornerShape((sizeDp / 8).dp),
            modifier = Modifier.size(sizeDp.dp),
        ) {
            Box(contentAlignment = Alignment.Center) {
                Icon(
                    Icons.AutoMirrored.Filled.QueueMusic,
                    null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size((sizeDp / 2).dp),
                )
            }
        }
    }
}

/** ライブラリに並べるプレイリストの行。 */
@Composable
fun LocalPlaylistRow(playlist: LocalPlaylist, onClick: () -> Unit) {
    TwoLineRow(
        title = playlist.name,
        subtitle = tr("プレイリスト・${playlist.songs.size}曲", "Playlist · ${playlist.songs.size} songs", "قائمة · الأغاني: ${playlist.songs.size}", "Ludlisto · ${playlist.songs.size} kantoj"),
        onClick = onClick,
        artwork = { PlaylistArtwork(playlist, 56) },
    )
}

/**
 * アプリ内のプレイリストの画面。曲は左のつまみで並べ替えられ、メニューから削除できる。
 */
@Composable
fun LocalPlaylistScreen(
    playlist: LocalPlaylist,
    currentVideoId: String?,
    onPlay: (songs: List<Song>, startIndex: Int, shuffle: Boolean) -> Unit,
    sort: SongSort,
    onSortChange: (SongSort) -> Unit,
    onMove: (from: Int, to: Int) -> Unit,
    onRemove: (index: Int) -> Unit,
    contentPadding: PaddingValues,
    /** 右上のメニューの「並べ替え」で入る、手で並べ替える状態か。 */
    reordering: Boolean = false,
) {
    // 並べ替え中は画面の中だけで動かし、指を離したときに保存する
    var songs by remember { mutableStateOf(playlist.songs) }
    var dragFrom by remember { mutableStateOf<Int?>(null) }
    LaunchedEffect(playlist.songs) { if (dragFrom == null) songs = playlist.songs }
    // 手で並べ替えられるのは、並べ替えの状態で「デフォルト」（並べてある順）で表示しているときだけ
    val reorderable = reordering && sort == SongSort.Default
    val shown = if (sort == SongSort.Default) songs else remember(playlist.songs, sort) { sort.apply(playlist.songs) }
    val listState = rememberLazyListState()
    val reorderState = rememberReorderableLazyListState(listState) { from, to ->
        // 先頭の1行（見出し）の分だけずれる
        songs = songs.toMutableList().apply { add(to.index - 1, removeAt(from.index - 1)) }
    }

    LazyColumn(state = listState, contentPadding = contentPadding, modifier = Modifier.fillMaxSize()) {
        item(key = "header") {
            Column(Modifier.fillMaxWidth().padding(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                PlaylistArtwork(playlist, 200)
                Spacer(Modifier.height(12.dp))
                Text(playlist.name, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
                Text(
                    tr("アプリ内のプレイリスト・${songs.size}曲", "In-app playlist · ${songs.size} songs", "قائمة داخل التطبيق · الأغاني: ${songs.size}", "Ludlisto en la aplikaĵo · ${songs.size} kantoj"),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.height(12.dp))
                PlayShuffleButtons(
                    onPlay = { onPlay(shown, 0, false) },
                    onShuffle = { onPlay(shown, 0, true) },
                    enabled = shown.isNotEmpty(),
                    trailing = if (shown.size > 1 && !reordering) ({ SongSortButton(sort, SongSort.playlistOptions, onSortChange) }) else null,
                )
                if (reordering) ReorderHint(loading = false)
                ListDownloadProgress(shown, Modifier.padding(horizontal = 8.dp, vertical = 4.dp))
            }
        }
        if (songs.isEmpty()) {
            item(key = "empty") {
                Text(
                    tr("まだ曲がありません。曲のメニューから「プレイリストに追加」を選んでください。", "No songs yet. Choose \"Add to playlist\" from a song's menu.", "لا توجد أغانٍ بعد. اختر «إضافة إلى قائمة» من قائمة الأغنية.", "Ankoraŭ neniuj kantoj. Elektu „Aldoni al ludlisto“ en la menuo de kanto."),
                    modifier = Modifier.fillMaxWidth().padding(24.dp),
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        itemsIndexed(shown, key = { _, s -> s.videoId }) { index, song ->
            ReorderableItem(reorderState, key = song.videoId, enabled = reorderable) { isDragging ->
                Surface(color = if (isDragging) MaterialTheme.colorScheme.surfaceVariant else MaterialTheme.colorScheme.surface) {
                    SongRow(
                        song,
                        onClick = { onPlay(shown, index, false) },
                        isCurrent = song.videoId == currentVideoId,
                        // 並べ替えて表示しているときは、保存されている順番での位置で消す
                        onRemoveFromPlaylist = {
                            val stored = playlist.songs.indexOfFirst { it.videoId == song.videoId }
                            if (stored >= 0) onRemove(stored)
                        },
                        leading = if (reorderable) {
                            {
                                DragHandle(
                                    onDragStarted = { dragFrom = index },
                                    onDragStopped = {
                                        val from = dragFrom
                                        val to = songs.indexOfFirst { it.videoId == song.videoId }
                                        dragFrom = null
                                        if (from != null && to >= 0 && from != to) onMove(from, to)
                                    },
                                    modifier = Modifier.padding(end = 8.dp),
                                )
                            }
                        } else null,
                    )
                }
            }
        }
    }
}

/** 右上のメニューの「並べ替え」。 */
internal fun reorderLabel(): String = tr("並べ替え", "Reorder", "إعادة الترتيب", "Reordigi")

/** 手で並べ替えている間、一覧の上に出す説明。[loading] なら、全曲の読み込みを待っていることを知らせる。 */
@Composable
fun ReorderHint(loading: Boolean) {
    Text(
        if (loading) tr("全曲を読み込んでいます…", "Loading all songs…", "جارٍ تحميل كل الأغاني…", "Ŝargante ĉiujn kantojn…")
        else tr("つまみをドラッグして並べ替え、右上の「完了」で終わります", "Drag the handles to reorder, then tap \"Done\" at the top right", "اسحب المقابض لإعادة الترتيب، ثم انقر «تم» في الأعلى", "Trenu la tenilojn por reordigi, poste tuŝu „Farite“ supre dekstre"),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.primary,
        textAlign = TextAlign.Center,
        modifier = Modifier.padding(top = 8.dp),
    )
}

/** アプリ内のプレイリスト画面の右上のメニュー。 */
@Composable
fun LocalPlaylistMenuButton(
    hasSongs: Boolean,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onDownloadAll: (() -> Unit)?,
    onRename: () -> Unit,
    onDelete: () -> Unit,
    onReorder: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    IconButton(onClick = { open = true }) { Icon(Icons.Default.MoreVert, contentDescription = tr("メニュー", "Menu", "القائمة", "Menuo")) }
    DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
        if (hasSongs) {
            MenuItem(tr("次に再生", "Play next", "تشغيل التالي", "Ludi poste"), Icons.AutoMirrored.Filled.PlaylistPlay) { open = false; onPlayNext() }
            MenuItem(tr("再生キューに追加", "Add to queue", "إضافة إلى قائمة التشغيل", "Aldoni al la vico"), Icons.AutoMirrored.Filled.PlaylistAdd) { open = false; onAddToQueue() }
            onDownloadAll?.let { download -> MenuItem(tr("すべてダウンロード", "Download all", "تنزيل الكل", "Elŝuti ĉiujn"), Icons.Default.Download) { open = false; download() } }
        }
        onReorder?.let { reorder -> MenuItem(reorderLabel(), Icons.Default.SwapVert) { open = false; reorder() } }
        MenuItem(tr("名前を変更", "Rename", "إعادة التسمية", "Renomi"), Icons.Default.Edit) { open = false; onRename() }
        MenuItem(tr("プレイリストを削除", "Delete playlist", "حذف القائمة", "Forigi la ludliston"), Icons.Default.Delete) { open = false; onDelete() }
    }
}

/** アプリ内のプレイリストのダイアログ（曲の追加・作成・名前の変更・削除）のうち、どれを出しているか。 */
@Stable
class PlaylistDialogState {
    /** プレイリストに追加しようとしている曲。 */
    var adding by mutableStateOf<List<Song>?>(null)
    var creating by mutableStateOf(false)
    /** 名前を変えようとしているプレイリストの ID。 */
    var renaming by mutableStateOf<String?>(null)
    /** 削除しようとしているプレイリストの ID。 */
    var deleting by mutableStateOf<String?>(null)
}

/** [PlaylistDialogState] にしたがって、プレイリストのダイアログを出す。 */
@Composable
fun PlaylistDialogs(
    state: PlaylistDialogState,
    store: LocalPlaylistStore,
    onMessage: (String) -> Unit,
    /** 新しく作ったプレイリストを開く。 */
    onCreated: (id: String) -> Unit,
    /** 削除する直前に呼ぶ（開いていれば閉じる）。 */
    onDeleted: (id: String) -> Unit,
    /** 追加先に出す YouTube Music のプレイリスト。 */
    remotePlaylists: List<MusicItem.CollectionItem> = emptyList(),
    /** YouTube Music のプレイリストに曲を追加する（結果の知らせは呼ぶ側で出す）。 */
    onAddRemote: (MusicItem.CollectionItem, List<Song>) -> Unit = { _, _ -> },
) {
    val playlists by store.playlists.collectAsState()
    state.adding?.let { songs ->
        AddToPlaylistDialog(
            songCount = songs.size,
            playlists = playlists,
            onAdd = { p ->
                val added = store.addSongs(p.id, songs)
                state.adding = null
                onMessage(
                    when {
                        added == 0 -> tr("「${p.name}」にはすでに入っています", "Already in \"${p.name}\"", "موجودة مسبقًا في «${p.name}»", "Jam en „${p.name}“")
                        songs.size == 1 -> tr("「${p.name}」に追加しました", "Added to \"${p.name}\"", "أُضيفت إلى «${p.name}»", "Aldonita al „${p.name}“")
                        else -> tr("「${p.name}」に${added}曲を追加しました", "Added ${added} songs to \"${p.name}\"", "أُضيفت الأغاني (${added}) إلى «${p.name}»", "Aldonis ${added} kantojn al „${p.name}“")
                    },
                )
            },
            onCreate = { name ->
                store.create(name, songs)
                state.adding = null
                onMessage(tr("プレイリスト「$name」を作成しました", "Created playlist \"$name\"", "أُنشئت القائمة «$name»", "Kreis la ludliston „$name“"))
            },
            onDismiss = { state.adding = null },
            remotePlaylists = remotePlaylists,
            onAddRemote = { p ->
                state.adding = null
                onAddRemote(p, songs)
            },
        )
    }
    if (state.creating) {
        PlaylistNameDialog(
            title = tr("新しいプレイリスト", "New playlist", "قائمة جديدة", "Nova ludlisto"),
            confirmLabel = tr("作成", "Create", "إنشاء", "Krei"),
            onConfirm = { name ->
                state.creating = false
                onCreated(store.create(name))
            },
            onDismiss = { state.creating = false },
        )
    }
    state.renaming?.let { id ->
        PlaylistNameDialog(
            title = tr("名前を変更", "Rename", "إعادة التسمية", "Renomi"),
            confirmLabel = tr("変更", "Rename", "إعادة التسمية", "Renomi"),
            initial = store.get(id)?.name.orEmpty(),
            onConfirm = { name -> store.rename(id, name); state.renaming = null },
            onDismiss = { state.renaming = null },
        )
    }
    state.deleting?.let { id ->
        ConfirmDialog(
            title = tr("「${store.get(id)?.name.orEmpty()}」を削除しますか？", "Delete \"${store.get(id)?.name.orEmpty()}\"?", "حذف «${store.get(id)?.name.orEmpty()}»؟", "Ĉu forigi „${store.get(id)?.name.orEmpty()}“?"),
            text = tr("プレイリストを削除しても、ダウンロードした曲は消えません。", "Deleting the playlist doesn't delete downloaded songs.", "حذف القائمة لا يحذف الأغاني المنزّلة.", "Forigo de la ludlisto ne forigas elŝutitajn kantojn."),
            confirmLabel = tr("削除", "Delete", "حذف", "Forigi"),
            onConfirm = {
                onDeleted(id)
                store.delete(id)
                onMessage(tr("プレイリストを削除しました", "Playlist deleted", "حُذفت القائمة", "Ludlisto forigita"))
            },
            onDismiss = { state.deleting = null },
        )
    }
}
