package com.ktune.shared.youtube

import com.ktune.shared.i18n.tr
import com.ktune.shared.lyrics.LyricLine
import com.ktune.shared.lyrics.Lyrics
import com.ktune.shared.model.Comment
import com.ktune.shared.model.CommentPage
import kotlinx.serialization.json.JsonElement

/** 歌詞とコメントのレスポンスを読み取る。 */
internal object ExtraParsers {

    // ---------- 歌詞（YouTube Music） ----------

    /** 再生画面の「歌詞」タブの browseId（MPLYt…）を探す。歌詞がない曲では null。 */
    fun lyricsBrowseId(next: JsonElement): String? =
        next.findAll("browseEndpoint").firstNotNullOfOrNull { e ->
            e["browseId"].str?.takeIf { it.startsWith("MPLY") }
        }

    fun lyrics(browse: JsonElement): Lyrics? {
        val shelf = browse.findFirst("musicDescriptionShelfRenderer") ?: return null
        val text = shelf["description"].text?.takeIf { it.isNotBlank() } ?: return null
        val footer = shelf["footer"].text?.removePrefix("Source: ")?.removePrefix("出典: ")
        return Lyrics(
            lines = text.lines().map { LyricLine(null, it.trim()) },
            synced = false,
            source = listOfNotNull("YouTube Music", footer).joinToString(" ・ "),
            details = listOfNotNull(
                tr("取得元", "Source", "المصدر", "Fonto") to "YouTube Music",
                footer?.let { tr("歌詞の提供", "Lyrics provided by", "الكلمات مقدَّمة من", "Kantoteksto de") to it },
            ),
        )
    }

    // ---------- コメント（YouTube） ----------

    /** 動画ページから、コメント欄を読み込むためのトークンを探す。コメントがオフなら null。 */
    fun commentsToken(next: JsonElement): String? {
        // 「comment-item-section」の中の続きトークン
        next.findAll("itemSectionRenderer").forEach { section ->
            if (section["sectionIdentifier"].str == "comment-item-section") {
                section.findFirst("continuationCommand")?.get("token").str?.let { return it }
            }
        }
        // エンゲージメントパネル（スマホ版の配置）から探す
        next.findAll("engagementPanelSectionListRenderer").forEach { panel ->
            if (panel["panelIdentifier"].str?.contains("comment") == true) {
                panel.findFirst("continuationCommand")?.get("token").str?.let { return it }
            }
        }
        return null
    }

    fun comments(root: JsonElement): CommentPage {
        // 新しい形式: 本文などは frameworkUpdates の中にまとめて入っている
        val entities = root.findAll("commentEntityPayload").associateBy { it["key"].str }

        val items = mutableListOf<Comment>()
        root.findAll("commentThreadRenderer").forEach { thread ->
            // 新しい形式
            thread.findFirst("commentViewModel")?.let { vm ->
                val inner = vm["commentViewModel"] ?: vm
                val key = inner["commentKey"].str
                val entity = entities[key] ?: return@let
                val props = entity["properties"]
                val author = entity["author"]
                val toolbar = entity["toolbar"]
                items += Comment(
                    id = props["commentId"].str ?: key.orEmpty(),
                    author = author["displayName"].str.orEmpty(),
                    authorPhotoUrl = author["avatarThumbnailUrl"].str,
                    text = props["content"]["content"].str.orEmpty(),
                    publishedTime = props["publishedTime"].str.orEmpty(),
                    likeCount = toolbar["likeCountNotliked"].str?.trim()?.takeIf { it.isNotEmpty() && it != "0" },
                    replyCount = toolbar["replyCount"].str?.trim()?.takeIf { it.isNotEmpty() && it != "0" },
                    isPinned = inner["pinnedText"] != null,
                    isCreator = author["isCreator"].str == "true",
                )
                return@forEach
            }
            // 古い形式
            val r = thread.findFirst("commentRenderer") ?: return@forEach
            items += Comment(
                id = r["commentId"].str.orEmpty(),
                author = r["authorText"].text.orEmpty(),
                authorPhotoUrl = r["authorThumbnail"].bestThumbnail(),
                text = r["contentText"].text.orEmpty(),
                publishedTime = r["publishedTimeText"].text.orEmpty(),
                likeCount = r["voteCount"].text?.takeIf { it.isNotBlank() },
                replyCount = r["replyCount"].str?.takeIf { it != "0" },
                isPinned = r["pinnedCommentBadge"] != null,
                isCreator = r["authorIsChannelOwner"].str == "true",
            )
        }

        // 最後の continuationItemRenderer が「もっと読み込む」。返信の続きは除く
        val next = root.findAll("continuationItemRenderer")
            .lastOrNull()
            ?.findFirst("continuationCommand")?.get("token").str
        val total = root.findFirst("commentsHeaderRenderer")?.get("countText").text
        return CommentPage(items.distinctBy { it.id }, next, total)
    }
}
