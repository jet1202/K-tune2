package com.ktune.shared.youtube

import com.ktune.shared.model.AccountInfo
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

    // ---------- ホーム ----------

    fun home(root: JsonElement): List<HomeSection> =
        root.findAll("musicCarouselShelfRenderer").mapNotNull { shelf ->
            val title = shelf.findFirst("musicCarouselShelfBasicHeaderRenderer")?.get("title").text
                ?: return@mapNotNull null
            val items = shelf["contents"].array.mapNotNull(::item)
            if (items.isEmpty()) null else HomeSection(title, items)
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
        val shelf = root.findFirst("musicPlaylistShelfRenderer")
            ?: root.findFirst("musicShelfRenderer")
            ?: root
        val albumArtist = header?.get("straplineTextOne").text
        val songs = shelf.findAll("musicResponsiveListItemRenderer").mapNotNull { listItemSong(it) }
            .map { song ->
                // アルバムの曲は個別のサムネイルやアーティスト名を持たないことがある
                song.copy(
                    thumbnailUrl = song.thumbnailUrl ?: thumbnail,
                    artists = song.artists.ifBlank { albumArtist.orEmpty() },
                    album = song.album ?: title.takeIf { header != null && root.findFirst("musicPlaylistShelfRenderer") == null },
                )
            }
        return CollectionPage(title, subtitle, thumbnail, songs, continuation(shelf))
    }

    /** 続きの読み込み（continuation）レスポンスから曲を取り出す。 */
    fun collectionContinuation(root: JsonElement): Pair<List<Song>, String?> {
        val songs = root.findAll("musicResponsiveListItemRenderer").mapNotNull { listItemSong(it) }
        return songs to continuation(root)
    }

    fun continuation(root: JsonElement): String? =
        root.findFirst("continuationCommand")?.get("token").str
            ?: root.findFirst("nextContinuationData")?.get("continuation").str

    // ---------- 次に再生（ラジオ） ----------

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

        val artistRuns = runs.filter { pageTypeOf(it) in setOf(ARTIST_PAGE, CHANNEL_PAGE) }
        val artists = if (artistRuns.isNotEmpty()) {
            artistRuns.joinToString(", ") { it["text"].str.orEmpty() }
        } else {
            // 「曲 • アーティスト • 3:21」のような形式から、それらしい部分を取る
            columns.getOrNull(1).text.orEmpty()
                .split(" • ").filterNot { durationPattern.matches(it.trim()) }
                .let { parts -> if (parts.size > 1) parts.drop(1).firstOrNull() ?: parts.first() else parts.firstOrNull() }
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

    private val HEADER_KEYS = listOf(
        "musicResponsiveHeaderRenderer",
        "musicDetailHeaderRenderer",
        "musicImmersiveHeaderRenderer",
        "musicVisualHeaderRenderer",
        "musicHeaderRenderer",
    )
}
