package com.ktune.desktop.storage

import com.sun.jna.platform.win32.Crypt32Util
import java.io.File
import java.nio.file.Files
import java.nio.file.attribute.PosixFilePermissions
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * パスワードやログイン情報の暗号化（AES-GCM）。
 * 鍵はアプリのデータの場所に置く。Windows では鍵そのものを OS の仕組み（DPAPI）で、
 * ログイン中のユーザーにしか戻せない形にしてから保存する。Mac・Linux では本人だけが読めるファイルにする。
 */
class Secrets(private val keyFile: File = File(AppDirs.data, "secret.key")) {
    private val random = SecureRandom()
    private val key: SecretKeySpec by lazy { SecretKeySpec(loadOrCreateKey(), "AES") }

    fun encrypt(plain: String): String {
        val iv = ByteArray(12).also(random::nextBytes)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding").apply { init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv)) }
        return Base64.getEncoder().encodeToString(iv + cipher.doFinal(plain.encodeToByteArray()))
    }

    fun decryptOrNull(encoded: String): String? = runCatching {
        val bytes = Base64.getDecoder().decode(encoded)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
            .apply { init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, bytes, 0, 12)) }
        cipher.doFinal(bytes, 12, bytes.size - 12).decodeToString()
    }.getOrNull()

    private fun loadOrCreateKey(): ByteArray {
        if (keyFile.exists()) {
            val stored = keyFile.readBytes()
            return if (AppDirs.isWindows) Crypt32Util.cryptUnprotectData(stored) else stored
        }
        val fresh = ByteArray(32).also(random::nextBytes)
        keyFile.parentFile?.mkdirs()
        keyFile.writeBytes(if (AppDirs.isWindows) Crypt32Util.cryptProtectData(fresh) else fresh)
        if (!AppDirs.isWindows) {
            runCatching { Files.setPosixFilePermissions(keyFile.toPath(), PosixFilePermissions.fromString("rw-------")) }
        }
        return fresh
    }
}
