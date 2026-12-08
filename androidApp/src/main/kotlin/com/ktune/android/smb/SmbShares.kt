package com.ktune.android.smb

import android.content.Context
import android.security.keystore.KeyGenParameterSpec
import android.security.keystore.KeyProperties
import android.util.Base64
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
import com.ktune.shared.i18n.tr
import com.ktune.shared.network.NetworkShares
import com.ktune.shared.network.SmbEntry
import com.ktune.shared.network.SmbServer
import com.ktune.shared.util.decodeOrNull
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.security.KeyStore
import java.util.EnumSet
import java.util.concurrent.TimeUnit
import javax.crypto.Cipher
import javax.crypto.KeyGenerator
import javax.crypto.SecretKey
import javax.crypto.spec.GCMParameterSpec

/**
 * SMB（Windows の共有フォルダ・NAS）への接続。smbj（SMB2/SMB3）を使う。
 * 接続先の一覧はアプリ専用の領域に保存し、パスワードは Android Keystore の鍵で暗号化して保存する。
 */
class SmbShares(context: Context) : NetworkShares {
    private val prefs = context.getSharedPreferences("smb", Context.MODE_PRIVATE)
    private val json = Json { ignoreUnknownKeys = true }
    private val secrets = SecretBox()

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
            prefs.edit().putString(KEY_PASSWORD + server.id, if (password.isEmpty()) "" else secrets.encrypt(password)).apply()
        }
        saveServers(_servers.value.filterNot { it.id == server.id } + server)
        close(server.id)
    }

    override fun remove(id: String) {
        saveServers(_servers.value.filterNot { it.id == id })
        prefs.edit().remove(KEY_PASSWORD + id).apply()
        close(id)
    }

    private fun saveServers(list: List<SmbServer>) {
        _servers.value = list
        prefs.edit().putString(KEY_SERVERS, json.encodeToString(ListSerializer(SmbServer.serializer()), list)).apply()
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
        val server = server(serverId) ?: error(tr("接続先が見つかりません", "Server entry not found", "لم يُعثر على الخادم المسجّل", "Servila ero ne trovita"))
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
        error(tr("接続できませんでした", "Couldn't connect", "تعذّر الاتصال", "Ne eblis konekti"))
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
                ?: error(tr("「${server.share}」はフォルダの共有ではありません", "\"${server.share}\" isn't a folder share", "«${server.share}» ليس مشاركة مجلد", "„${server.share}“ ne estas dosieruja komunaĵo"))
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
        prefs.getString(KEY_PASSWORD + serverId, null)?.takeIf { it.isNotEmpty() }?.let { runCatching { secrets.decrypt(it) }.getOrNull() }.orEmpty()

    private fun load(): List<SmbServer> =
        json.decodeOrNull(ListSerializer(SmbServer.serializer()), prefs.getString(KEY_SERVERS, null)).orEmpty()

    private fun toSmbPath(path: String) = path.trim('/').replace('/', '\\')

    private companion object {
        const val KEY_SERVERS = "servers"
        const val KEY_PASSWORD = "password_"
    }
}

/** Android Keystore の鍵（端末の外に出せない）で、文字列を暗号化する。 */
private class SecretBox {
    private val alias = "ktune_smb_passwords"

    private fun key(): SecretKey {
        val ks = KeyStore.getInstance("AndroidKeyStore").apply { load(null) }
        (ks.getKey(alias, null) as? SecretKey)?.let { return it }
        val generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore")
        generator.init(
            KeyGenParameterSpec.Builder(alias, KeyProperties.PURPOSE_ENCRYPT or KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .build(),
        )
        return generator.generateKey()
    }

    fun encrypt(text: String): String {
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key()) }
        val data = cipher.iv + cipher.doFinal(text.toByteArray())
        return Base64.encodeToString(data, Base64.NO_WRAP)
    }

    fun decrypt(encoded: String): String {
        val data = Base64.decode(encoded, Base64.NO_WRAP)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply {
            init(Cipher.DECRYPT_MODE, key(), GCMParameterSpec(128, data, 0, 12))
        }
        return String(cipher.doFinal(data, 12, data.size - 12))
    }
}
