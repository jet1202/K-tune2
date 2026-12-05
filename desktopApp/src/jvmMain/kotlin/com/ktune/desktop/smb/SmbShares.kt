package com.ktune.desktop.smb

import com.hierynomus.msdtyp.AccessMask
import com.hierynomus.msfscc.FileAttributes
import com.hierynomus.mssmb2.SMB2CreateDisposition
import com.hierynomus.mssmb2.SMB2ShareAccess
import com.hierynomus.smbj.SMBClient
import com.hierynomus.smbj.SmbConfig
import com.hierynomus.smbj.auth.AuthenticationContext
import com.hierynomus.smbj.connection.Connection
import com.hierynomus.smbj.session.Session
import com.hierynomus.smbj.share.DiskShare
import com.hierynomus.smbj.share.File
import com.ktune.desktop.storage.Secrets
import com.ktune.shared.network.NetworkShares
import com.ktune.shared.network.SmbEntry
import com.ktune.shared.network.SmbServer
import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.decodeOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.util.EnumSet
import java.util.concurrent.TimeUnit

/**
 * SMB（Windows の共有フォルダ・NAS）への接続。smbj（SMB2/SMB3）を使う。
 * 接続先の一覧はアプリのデータの場所に保存し、パスワードは [Secrets] で暗号化して保存する（Android 版と同じ作り）。
 */
class SmbShares(private val store: KeyValueStore, private val secrets: Secrets) : NetworkShares {
    private val json = Json { ignoreUnknownKeys = true }

    private val _servers = MutableStateFlow(load())
    override val servers: StateFlow<List<SmbServer>> = _servers.asStateFlow()

    private val client = SMBClient(
        SmbConfig.builder()
            .withTimeout(20, TimeUnit.SECONDS)
            .withSoTimeout(30, TimeUnit.SECONDS)
            .build(),
    )

    /** 接続先ごとに、つないだ共有を使い回す。 */
    private class Open(val connection: Connection, val session: Session, val share: DiskShare)
    private val opened = mutableMapOf<String, Open>()

    override fun save(server: SmbServer, password: String?) {
        if (password != null) {
            store.putString(KEY_PASSWORD + server.id, if (password.isEmpty()) "" else secrets.encrypt(password))
        }
        saveServers(_servers.value.filterNot { it.id == server.id } + server)
        close(server.id)
    }

    override fun remove(id: String) {
        saveServers(_servers.value.filterNot { it.id == id })
        store.putString(KEY_PASSWORD + id, null)
        close(id)
    }

    private fun saveServers(list: List<SmbServer>) {
        _servers.value = list
        store.putString(KEY_SERVERS, json.encodeToString(ListSerializer(SmbServer.serializer()), list))
    }

    override suspend fun test(server: SmbServer, password: String?) = withContext(Dispatchers.IO) {
        val pw = password ?: passwordOf(server.id)
        val open = connect(server, pw)
        try {
            open.share.list(toSmbPath(server.path))
            Unit
        } finally {
            runCatching { open.connection.close() }
        }
    }

    override suspend fun list(serverId: String, path: String): List<SmbEntry> = withContext(Dispatchers.IO) {
        withShareBlocking(serverId) { share ->
            share.list(toSmbPath(path))
                .filter { it.fileName != "." && it.fileName != ".." }
                .filterNot { it.fileAttributes and FileAttributes.FILE_ATTRIBUTE_HIDDEN.value != 0L }
                .map { info ->
                    SmbEntry(
                        name = info.fileName,
                        path = if (path.isBlank()) info.fileName else "$path/${info.fileName}",
                        isDirectory = info.fileAttributes and FileAttributes.FILE_ATTRIBUTE_DIRECTORY.value != 0L,
                        size = info.endOfFile,
                    )
                }
                .sortedWith(compareBy<SmbEntry>({ !it.isDirectory }, { it.name.lowercase() }))
        }
    }

    /** 再生用に、ファイルを読み取り専用で開く。 */
    fun openFile(serverId: String, path: String): File = withShareBlocking(serverId) { share ->
        share.openFile(
            toSmbPath(path),
            EnumSet.of(AccessMask.GENERIC_READ),
            null,
            SMB2ShareAccess.ALL,
            SMB2CreateDisposition.FILE_OPEN,
            null,
        )
    }

    fun server(id: String): SmbServer? = _servers.value.firstOrNull { it.id == id }

    /** つないだ共有で処理する。切れていたら1回だけつなぎ直す。 */
    @Synchronized
    private fun <T> withShareBlocking(serverId: String, block: (DiskShare) -> T): T {
        val server = server(serverId) ?: error("接続先が見つかりません")
        repeat(2) { attempt ->
            val open = opened[serverId]?.takeIf { it.connection.isConnected }
                ?: connect(server, passwordOf(serverId)).also { opened[serverId] = it }
            try {
                return block(open.share)
            } catch (e: Exception) {
                close(serverId)
                if (attempt == 1 || e is com.hierynomus.mssmb2.SMBApiException) throw e
            }
        }
        error("接続できませんでした")
    }

    private fun connect(server: SmbServer, password: String): Open {
        val connection = client.connect(server.host.trim(), server.port)
        try {
            val session = if (server.guest || server.username.isBlank()) {
                // ゲストで入れなければ、匿名で試す
                runCatching { connection.authenticate(AuthenticationContext.guest()) }
                    .getOrElse { connection.authenticate(AuthenticationContext.anonymous()) }
            } else {
                connection.authenticate(AuthenticationContext(server.username.trim(), password.toCharArray(), server.domain.trim().ifBlank { null }))
            }
            val share = session.connectShare(server.share.trim()) as? DiskShare
                ?: error("「${server.share}」はフォルダの共有ではありません")
            return Open(connection, session, share)
        } catch (e: Exception) {
            runCatching { connection.close() }
            throw e
        }
    }

    @Synchronized
    private fun close(serverId: String) {
        opened.remove(serverId)?.let { runCatching { it.connection.close() } }
    }

    private fun passwordOf(serverId: String): String =
        store.getString(KEY_PASSWORD + serverId)?.takeIf { it.isNotEmpty() }?.let(secrets::decryptOrNull).orEmpty()

    private fun load(): List<SmbServer> =
        json.decodeOrNull(ListSerializer(SmbServer.serializer()), store.getString(KEY_SERVERS)).orEmpty()

    private fun toSmbPath(path: String) = path.trim('/').replace('/', '\\')

    private companion object {
        const val KEY_SERVERS = "servers"
        const val KEY_PASSWORD = "password_"
    }
}
