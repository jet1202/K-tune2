package com.ktune.desktop.storage

import java.io.File

/** アプリのデータを置く場所（OS ごとの決まった場所）。 */
object AppDirs {
    private val os = System.getProperty("os.name").lowercase()
    val isWindows = os.contains("win")
    val isMac = os.contains("mac")

    val data: File by lazy {
        val home = System.getProperty("user.home")
        val dir = when {
            isWindows -> File(System.getenv("APPDATA") ?: File(home, "AppData/Roaming").path, "K-tune2")
            isMac -> File(home, "Library/Application Support/K-tune2")
            else -> File(System.getenv("XDG_DATA_HOME")?.takeIf { it.isNotBlank() } ?: "$home/.local/share", "k-tune2")
        }
        dir.apply { mkdirs() }
    }

    fun dir(name: String): File = File(data, name).apply { mkdirs() }
}
