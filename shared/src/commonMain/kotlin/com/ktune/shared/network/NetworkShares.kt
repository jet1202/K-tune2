package com.ktune.shared.network

import com.ktune.shared.model.Song
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.Serializable

/**
 * SMB（Windows の共有フォルダや NAS）の接続先。パスワードはここには入れず、別に暗号化して保存する。
 * @param path 共有の中で最初に開くフォルダ（"" なら共有のいちばん上）
 * @param guest ユーザー名なし（ゲスト・匿名）で接続する
 */
@Serializable
data class SmbServer(
    val id: String,
    val name: String,
    val host: String,
    val share: String,
    val path: String = "",
    val port: Int = 445,
    val username: String = "",
    val domain: String = "",
    val guest: Boolean = false,
) {
    /** 画面に出す場所（\\host\share\path）。 */
    val displayPath: String
        get() = "\\\\" + host + "\\" + share + (if (path.isBlank()) "" else "\\" + path.replace('/', '\\'))
}

/** 共有フォルダの中の1項目。[path] は共有のいちばん上からの位置（"/" 区切り）。 */
data class SmbEntry(
    val name: String,
    val path: String,
    val isDirectory: Boolean,
    val size: Long,
)

/** 共有フォルダへの接続。プラットフォームごとに実装する（Android では smbj）。 */
interface NetworkShares {
    val servers: StateFlow<List<SmbServer>>

    /** 接続先を保存する。[password] が null なら、保存済みのパスワードをそのまま使う。 */
    fun save(server: SmbServer, password: String?)

    fun remove(id: String)

    /** 接続できるか試す。できなければ理由を投げる。 */
    suspend fun test(server: SmbServer, password: String?)

    /** フォルダの中身（フォルダが先、名前順）。読めなければ理由を投げる。 */
    suspend fun list(serverId: String, path: String): List<SmbEntry>

    /** 再生できるファイルか（拡張子で判断）。 */
    fun isAudio(name: String): Boolean = AUDIO_EXTENSIONS.any { name.lowercase().endsWith(".$it") }

    companion object {
        val AUDIO_EXTENSIONS = listOf("mp3", "m4a", "aac", "flac", "ogg", "oga", "opus", "wav", "wma", "mka", "webm", "alac", "aiff", "aif")
    }
}

/**
 * 共有フォルダの曲を、再生キューに入れられる [Song] として表す。
 * 曲 ID は "smb:<接続先ID>:<パス>"。
 */
object SmbSongs {
    private const val PREFIX = "smb:"

    fun isSmb(videoId: String): Boolean = videoId.startsWith(PREFIX)

    fun id(serverId: String, path: String) = "$PREFIX$serverId:$path"

    /** 曲 ID から（接続先ID, パス）を取り出す。 */
    fun parse(videoId: String): Pair<String, String>? {
        if (!isSmb(videoId)) return null
        val rest = videoId.removePrefix(PREFIX)
        val sep = rest.indexOf(':').takeIf { it > 0 } ?: return null
        return rest.substring(0, sep) to rest.substring(sep + 1)
    }

    fun song(server: SmbServer, entry: SmbEntry): Song {
        val folder = entry.path.substringBeforeLast('/', "").substringAfterLast('/')
        return Song(
            videoId = id(server.id, entry.path),
            title = entry.name.substringBeforeLast('.'),
            artists = folder.ifBlank { server.name },
            album = server.name,
        )
    }
}
