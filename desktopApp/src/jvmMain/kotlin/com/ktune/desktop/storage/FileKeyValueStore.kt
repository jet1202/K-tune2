package com.ktune.desktop.storage

import com.ktune.shared.storage.KeyValueStore
import com.ktune.shared.util.decodeOrNull
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.File
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 値を JSON ファイル1つに保存する（Android の SharedPreferences の代わり）。
 * 書き込みは一時ファイルに書いてから置き換えるので、途中で止まっても壊れない。
 */
class FileKeyValueStore(private val file: File) : KeyValueStore {
    private val values: MutableMap<String, String> =
        json.decodeOrNull(serializer, file.takeIf { it.exists() }?.readText())?.toMutableMap() ?: mutableMapOf()

    @Synchronized
    override fun getString(key: String): String? = values[key]

    @Synchronized
    override fun putString(key: String, value: String?) {
        if (values[key] == value) return
        if (value == null) values.remove(key) else values[key] = value
        save()
    }

    @Synchronized
    fun keys(): Set<String> = values.keys.toSet()

    @Synchronized
    fun clear() {
        values.clear()
        save()
    }

    private fun save() {
        file.parentFile?.mkdirs()
        val temp = File(file.parentFile, file.name + ".tmp")
        temp.writeText(json.encodeToString(serializer, values))
        Files.move(temp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.ATOMIC_MOVE)
    }

    private companion object {
        val json = Json { ignoreUnknownKeys = true }
        val serializer = MapSerializer(String.serializer(), String.serializer())
    }
}

/** 値を暗号化して保存する（ログイン情報など）。 */
class EncryptedKeyValueStore(private val inner: KeyValueStore, private val secrets: Secrets) : KeyValueStore {
    override fun getString(key: String): String? = inner.getString(key)?.let(secrets::decryptOrNull)

    override fun putString(key: String, value: String?) = inner.putString(key, value?.let(secrets::encrypt))
}
