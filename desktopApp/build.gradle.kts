import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    alias(libs.plugins.kotlin.multiplatform)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

/** FFmpeg などのネイティブライブラリは、ビルドしている OS の分だけを入れる（配布物は OS ごとに作る）。 */
val nativePlatform: String = run {
    val os = System.getProperty("os.name").lowercase()
    val arch = System.getProperty("os.arch").lowercase()
    val cpu = if (arch == "aarch64" || arch == "arm64") "arm64" else "x86_64"
    when {
        os.contains("win") -> "windows-$cpu"
        os.contains("mac") -> "macosx-$cpu"
        else -> "linux-$cpu"
    }
}

kotlin {
    jvmToolchain(21)
    jvm()

    sourceSets {
        jvmTest.dependencies {
            implementation(kotlin("test"))
        }
        jvmMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.kotlinx.coroutines.swing)
            implementation(libs.kotlinx.serialization.json)
            implementation(libs.ktor.client.okhttp)
            implementation(libs.compose.material.icons)
            implementation(libs.reorderable)
            implementation(libs.smbj)
            implementation(libs.jna.platform)
            implementation(libs.jnativehook)
            implementation(libs.kcef)
            // FFmpeg（音声のデコード）。JavaCV のうち FFmpeg の部分だけを使う
            implementation(libs.javacv.get().toString()) { isTransitive = false }
            implementation(libs.javacpp)
            implementation(libs.ffmpeg)
            implementation("${libs.javacpp.get()}:$nativePlatform")
            implementation("${libs.ffmpeg.get()}:$nativePlatform")
        }
    }
}

compose.desktop {
    application {
        mainClass = "com.ktune.desktop.MainKt"
        jvmArgs += listOf(
            // アプリ内ブラウザ（KCEF）が AWT の内部を使う
            "--add-opens=java.desktop/sun.awt=ALL-UNNAMED",
            "--add-opens=java.desktop/java.awt.peer=ALL-UNNAMED",
        )
        // Mac だけにある部分（ほかの OS で指定すると警告が出る。配布用は各 OS でビルドする）
        if (nativePlatform.startsWith("macosx")) {
            jvmArgs += listOf(
                "--add-opens=java.desktop/sun.lwawt=ALL-UNNAMED",
                "--add-opens=java.desktop/sun.lwawt.macosx=ALL-UNNAMED",
            )
        }
        nativeDistributions {
            targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
            packageName = "K-tune2"
            packageVersion = "0.11.0"
            description = "YouTube Music client"
            vendor = "K-tune2"
            licenseFile.set(rootProject.file("LICENSE"))
            modules("java.instrument", "java.management", "java.naming", "java.net.http", "java.security.jgss", "java.sql", "jdk.crypto.ec", "jdk.unsupported")
            windows {
                menu = true
                shortcut = true
                dirChooser = true
                menuGroup = "K-tune2"
                upgradeUuid = "6f1c9d52-3c0e-4d6b-9a57-2b8f0f7e4a31"
                iconFile.set(project.file("icons/icon.ico"))
            }
            macOS {
                bundleID = "com.ktune.desktop"
                iconFile.set(project.file("icons/icon.icns"))
            }
            linux {
                iconFile.set(project.file("icons/icon.png"))
            }
        }
        buildTypes.release.proguard {
            isEnabled.set(false)
        }
    }
}
