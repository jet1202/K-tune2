package com.ktune.desktop.storage

import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.decodeOrNull
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/**
 * 値を JSON ファイル1つに保存する（Android の SharedPreferences の代わり）。
 * 読み書きはメモリ上で行い、ファイルへは少し待ってまとめて、別のスレッドで書く（スライダーを動かしても重くならない）。
 * 書き込みは一時ファイルに書いてから置き換えるので、途中で止まっても壊れない。終了時には書き残しを書き出す。
 */
class FileKeyValueStore(private val file: File) : KeyValueStore {
    private val values: MutableMap<String, String> =
        json.decodeOrNull(serializer, file.takeIf { it.exists() }?.readText())?.toMutableMap() ?: mutableMapOf()
    private var saveScheduled = false

    @Synchronized
    override fun getString(key: String): String? = values[key]

    @Synchronized
    override fun putString(key: String, value: String?) {
        if (values[key] == value) return
        if (value == null) values.remove(key) else values[key] = value
        if (!saveScheduled) {
            saveScheduled = true
            unsaved += this
            writer.schedule(::flush, SAVE_DELAY_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** 書き残しがあればファイルに書く。 */
    fun flush() {
        val text = synchronized(this) {
            if (!saveScheduled) return
            saveScheduled = false
            unsaved -= this
            json.encodeToString(serializer, values)
        }
        // 同じファイルへの書き込みが重ならないように、ファイルごとに順番に書く
        synchronized(file) {
            file.parentFile?.mkdirs()
            val temp = File(file.parentFile, file.name + ".tmp")
            temp.writeText(text)
            Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
        }
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = MapSerializer(String.serializer(), String.serializer())
        const val SAVE_DELAY_MS = 300L

        val writer: ScheduledExecutorService = Executors.newSingleThreadScheduledExecutor { r ->
            Thread(r, "ktune-store").apply { isDaemon = true }
        }

        /** まだファイルに書いていないもの。終了するときに書き出す。 */
        val unsaved: MutableSet<FileKeyValueStore> = ConcurrentHashMap.newKeySet()

        init {
            Runtime.getRuntime().addShutdownHook(Thread { unsaved.toList().forEach { runCatching { it.flush() } } })
        }
    }
}

/** 値を暗号化して保存する（ログイン情報など）。 */
class EncryptedKeyValueStore(private val inner: KeyValueStore, private val secrets: Secrets) : KeyValueStore {
    override fun getString(key: String): String? = inner.getString(key)?.let(secrets::decryptOrNull)

    override fun putString(key: String, value: String?) = inner.putString(key, value?.let(secrets::encrypt))
}
