package com.ktune.shared.youtube

import com.ktune.shared.i18n.tr
import com.ktune.shared.model.AccountInfo
import com.ktune.shared.model.CollectionChunk
import com.ktune.shared.model.CollectionKind
import com.ktune.shared.model.CollectionPage
import com.ktune.shared.model.HomeSection
import com.ktune.shared.model.MusicItem
import com.ktune.shared.model.Song
import kotlinx.serialization.json.JsonElement

/** YouTube Music（WEB_REMIX）のレスポンスを、アプリ用のモデルに変換する。 */
internal object Parsers {
    private val durationPattern = Regex("""^\d{1,2}(:\d{2}){1,2}$""")
    private const val ARTIST_PAGE = "MUSIC_PAGE_TYPE_ARTIST"
    private const val CHANNEL_PAGE = "MUSIC_PAGE_TYPE_USER_CHANNEL"
    private const val ALBUM_PAGE = "MUSIC_PAGE_TYPE_ALBUM"
    private val ARTIST_PAGES = setOf(ARTIST_PAGE, CHANNEL_PAGE)

    // ---------- ホーム ----------

    fun home(root: JsonElement): List<HomeSection> =
        root.findAll("musicCarouselShelfRenderer").mapNotNull { shelf ->
            val title = shelf.findFirst("musicCarouselShelfBasicHeaderRenderer")?.get("title").text
                ?: return@mapNotNull null
            val items = shelf["contents"].array.mapNotNull(::item)
            if (items.isEmpty()) null else HomeSection(title, items)
        }

    // ---------- 検索 ----------

    fun search(root: JsonElement): List<HomeSection> {
        val sections = mutableListOf<HomeSection>()
        // 「上位の検索結果」カード（アーティストなら、その人気曲も一緒に入っている）
        root.findAll("musicCardShelfRenderer").firstOrNull()?.let { card ->
            val top = cardItem(card)
            val topArtist = (top as? MusicItem.CollectionItem)?.takeIf { it.kind == CollectionKind.Artist }?.title
            val rest = card["contents"].array.mapNotNull(::item).map { item ->
                if (item is MusicItem.SongItem && item.song.artists.isBlank() && topArtist != null) {
                    MusicItem.SongItem(item.song.copy(artists = topArtist))
                } else item
            }
            val items = listOfNotNull(top) + rest
            if (items.isNotEmpty()) sections += HomeSection(card["header"]?.findFirst("title").text ?: tr("上位の検索結果", "Top result", "أفضل نتيجة", "Plej bona rezulto"), items)
        }
        // 種類ごとの棚（以前の形式）
        root.findAll("musicShelfRenderer").forEach { shelf ->
            val items = shelf["contents"].array.mapNotNull(::item)
            if (items.isNotEmpty()) sections += HomeSection(shelf["title"].text.orEmpty(), items)
        }
        // 1件ずつ並ぶ形式（2025年以降）
        val loose = root.findAll("itemSectionRenderer").flatMap { it["contents"].array.mapNotNull(::item) }
        if (loose.isNotEmpty()) sections += HomeSection(tr("検索結果", "Results", "النتائج", "Rezultoj"), loose.distinctBy { it.key })
        return sections
    }

    private val MusicItem.key: String
        get() = when (this) {
            is MusicItem.SongItem -> song.videoId
            is MusicItem.CollectionItem -> browseId
        }

    fun searchSuggestions(root: JsonElement): List<String> =
        root.findAll("searchSuggestionRenderer").mapNotNull { it["suggestion"].text }.distinct()

    private fun cardItem(card: JsonElement): MusicItem? {
        val title = card["title"].text ?: return null
        val subtitle = card["subtitle"].text.orEmpty()
        val thumbnail = card["thumbnail"].bestThumbnail()
        val nav = card["title"]?.get("runs")?.get(0)?.get("navigationEndpoint") ?: card["onTap"]
        nav?.findFirst("watchEndpoint")?.get("videoId").str?.let { videoId ->
            return MusicItem.SongItem(Song(videoId, title, subtitle.split(" • ").getOrElse(1) { subtitle }, thumbnailUrl = thumbnail))
        }
        val browse = nav?.findFirst("browseEndpoint") ?: return null
        val browseId = browse["browseId"].str ?: return null
        return MusicItem.CollectionItem(browseId, title, subtitle, thumbnail, kindOf(browse))
    }

    // ---------- ライブラリ ----------

    fun libraryPlaylists(root: JsonElement): List<MusicItem.CollectionItem> =
        root.findAll("musicTwoRowItemRenderer").mapNotNull { twoRow(it) as? MusicItem.CollectionItem }

    // ---------- プレイリスト / アルバム / アーティスト ----------

    fun collection(root: JsonElement): CollectionPage {
        val header = HEADER_KEYS.firstNotNullOfOrNull { root.findFirst(it) }
        val title = header?.get("title").text.orEmpty()
        val subtitle = listOfNotNull(
            header?.get("straplineTextOne").text,
            header?.get("subtitle").text,
            header?.get("secondSubtitle").text,
        ).joinToString(" • ")
        val thumbnail = header?.bestThumbnail()

        // 自分のプレイリストには「おすすめ」の棚も混ざるので、本体の棚を優先する
        val playlistShelf = root.findFirst("musicPlaylistShelfRenderer")
        val shelf = playlistShelf ?: root.findFirst("musicShelfRenderer") ?: root
        val albumArtist = header?.get("straplineTextOne").text
        // アルバムの画面なら、曲のアルバム名にアルバムの題名を入れる
        val albumTitle = title.takeIf { header != null && playlistShelf == null }
        val items = shelf.findAll("musicResponsiveListItemRenderer")
        val songs = items.mapNotNull { listItemSong(it) }
            .map { song ->
                // アルバムの曲は個別のサムネイルやアーティスト名を持たないことがある
                song.copy(
                    thumbnailUrl = song.thumbnailUrl ?: thumbnail,
                    artists = song.artists.ifBlank { albumArtist.orEmpty() },
                    album = song.album ?: albumTitle,
                )
            }
        return CollectionPage(
            title, subtitle, thumbnail, songs, continuation(shelf),
            // 自分のプレイリストは、編集できる見出し（musicEditablePlaylistDetailHeaderRenderer）で届く
            editable = root.findFirst("musicEditablePlaylistDetailHeaderRenderer") != null,
            setVideoIds = setVideoIds(items),
        )
    }

    /** 続きの読み込み（continuation）レスポンスから曲を取り出す。 */
    fun collectionContinuation(root: JsonElement): CollectionChunk {
        val items = root.findAll("musicResponsiveListItemRenderer")
        return CollectionChunk(items.mapNotNull { listItemSong(it) }, continuation(root), setVideoIds(items))
    }

    /** プレイリストの中での曲の ID（playlistSetVideoId）。曲ID → setVideoId。 */
    private fun setVideoIds(items: List<JsonElement>): Map<String, String> =
        items.mapNotNull { r ->
            val data = r["playlistItemData"] ?: return@mapNotNull null
            val videoId = data["videoId"].str ?: return@mapNotNull null
            val setVideoId = data["playlistSetVideoId"].str ?: return@mapNotNull null
            videoId to setVideoId
        }.toMap()

    fun continuation(root: JsonElement): String? =
        root.findFirst("continuationCommand")?.get("token").str
            ?: root.findFirst("nextContinuationData")?.get("continuation").str

    // ---------- 次に再生（ラジオ） ----------

    /** ミックスリストの名前（再生キューの見出し）。 */
    fun watchQueueTitle(root: JsonElement): String? =
        root.findFirst("playlistPanelRenderer")?.get("title").text?.takeIf { it.isNotBlank() }

    /** ミックスリストの続きを取るためのトークン。 */
    fun watchQueueContinuation(root: JsonElement): String? =
        root.findFirst("nextRadioContinuationData")?.get("continuation").str
            ?: root.findFirst("nextContinuationData")?.get("continuation").str

    fun watchQueue(root: JsonElement): List<Song> =
        root.findAll("playlistPanelVideoRenderer").mapNotNull { r ->
            val videoId = r["videoId"].str ?: return@mapNotNull null
            Song(
                videoId = videoId,
                title = r["title"].text.orEmpty(),
                artists = r["shortBylineText"].text ?: r["longBylineText"].text.orEmpty(),
                durationText = r["lengthText"].text,
                thumbnailUrl = r["thumbnail"].bestThumbnail(),
            )
        }

    // ---------- アカウント ----------

    fun account(root: JsonElement): AccountInfo? {
        val header = root.findFirst("activeAccountHeaderRenderer") ?: return null
        return AccountInfo(
            name = header["accountName"].text ?: return null,
            email = header["email"].text ?: header["channelHandle"].text,
            photoUrl = header["accountPhoto"].bestThumbnail(),
        )
    }

    // ---------- 個々のアイテム ----------

    private fun item(element: JsonElement): MusicItem? {
        element["musicTwoRowItemRenderer"]?.let { return twoRow(it) }
        element["musicResponsiveListItemRenderer"]?.let { r ->
            listItemSong(r)?.let { return MusicItem.SongItem(it) }
            return listItemCollection(r)
        }
        return null
    }

    private fun twoRow(r: JsonElement): MusicItem? {
        val title = r["title"].text ?: return null
        val subtitle = r["subtitle"].text.orEmpty()
        val thumbnail = r["thumbnailRenderer"].bestThumbnail()
        val nav = r["navigationEndpoint"]
        nav["watchEndpoint"]?.get("videoId").str?.let { videoId ->
            return MusicItem.SongItem(
                Song(videoId = videoId, title = title, artists = subtitle, thumbnailUrl = thumbnail),
            )
        }
        val browse = nav["browseEndpoint"] ?: return null
        val browseId = browse["browseId"].str ?: return null
        return MusicItem.CollectionItem(browseId, title, subtitle, thumbnail, kindOf(browse))
    }

    private fun listItemSong(r: JsonElement): Song? {
        val videoId = r["playlistItemData"]?.get("videoId").str
            ?: r["overlay"]?.findFirst("watchEndpoint")?.get("videoId").str
            ?: return null
        val columns = r["flexColumns"].array.map { it.findFirst("text") }
        val title = columns.getOrNull(0).text ?: return null
        val runs = columns.drop(1).flatMap { it?.get("runs").array }

        val artistRuns = runs.filter { pageTypeOf(it) in ARTIST_PAGES }
        val artists = if (artistRuns.isNotEmpty()) {
            artistRuns.joinToString(", ") { it["text"].str.orEmpty() }
        } else {
            // 「曲 • アーティスト • 3:21」のような形式から、それらしい部分を取る
            columns.getOrNull(1).text.orEmpty()
                .split(" • ").map { it.trim() }
                .filterNot { durationPattern.matches(it) || it in TYPE_LABELS }
                .firstOrNull()
                .orEmpty()
        }
        val album = runs.firstOrNull { pageTypeOf(it) == ALBUM_PAGE }?.get("text").str
        val duration = r["fixedColumns"].array.firstOrNull()?.findFirst("text").text
            ?: runs.mapNotNull { it["text"].str }.firstOrNull { durationPattern.matches(it.trim()) }

        return Song(
            videoId = videoId,
            title = title,
            artists = artists,
            album = album,
            durationText = duration,
            thumbnailUrl = r["thumbnail"].bestThumbnail(),
        )
    }

    private fun listItemCollection(r: JsonElement): MusicItem.CollectionItem? {
        val browse = r["navigationEndpoint"]?.get("browseEndpoint") ?: return null
        val browseId = browse["browseId"].str ?: return null
        val columns = r["flexColumns"].array.map { it.findFirst("text") }
        return MusicItem.CollectionItem(
            browseId = browseId,
            title = columns.getOrNull(0).text ?: return null,
            subtitle = columns.getOrNull(1).text.orEmpty(),
            thumbnailUrl = r["thumbnail"].bestThumbnail(),
            kind = kindOf(browse),
        )
    }

    private fun pageTypeOf(run: JsonElement): String? =
        run["navigationEndpoint"]?.get("browseEndpoint")?.findFirst("pageType").str

    private fun kindOf(browse: JsonElement): CollectionKind =
        when (browse.findFirst("pageType").str) {
            "MUSIC_PAGE_TYPE_PLAYLIST" -> CollectionKind.Playlist
            ALBUM_PAGE, "MUSIC_PAGE_TYPE_AUDIOBOOK" -> CollectionKind.Album
            ARTIST_PAGE, CHANNEL_PAGE -> CollectionKind.Artist
            else -> if (browse["browseId"].str?.startsWith("VL") == true) CollectionKind.Playlist else CollectionKind.Other
        }

    /** 検索結果の「曲 • 3:05」のような、種類を表すだけの文字。アーティスト名と間違えないよう除く。 */
    private val TYPE_LABELS = setOf(
        "曲", "動画", "アルバム", "シングル", "EP", "アーティスト", "プレイリスト", "エピソード", "ポッドキャスト",
        "Song", "Video", "Album", "Single", "Artist", "Playlist", "Episode", "Podcast",
    )

    private val HEADER_KEYS = listOf(
        "musicResponsiveHeaderRenderer",
        "musicDetailHeaderRenderer",
        "musicImmersiveHeaderRenderer",
        "musicVisualHeaderRenderer",
        "musicHeaderRenderer",
    )
}
