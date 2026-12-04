plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.ktune.android"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.ktune.android"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "0.6.0"
    }

    buildTypes {
        release {
            // R8で最適化・軽量化する（デバッグ版より起動や画面表示が速い）
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // 正式な署名鍵ができるまでは、v0.1.x と同じデバッグ用の鍵で署名する（上書きインストールできるように）
            signingConfig = signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    packaging {
        resources {
            excludes += setOf("/META-INF/{AL2.0,LGPL2.1}", "/META-INF/INDEX.LIST", "/META-INF/io.netty.versions.properties")
        }
    }
}

kotlin {
    jvmToolchain(21)
}

dependencies {
    implementation(project(":shared"))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.core.ktx)
    implementation(libs.media3.exoplayer)
    implementation(libs.media3.session)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.compose.material.icons)
    implementation(libs.kotlinx.coroutines.guava)
    implementation(libs.androidx.mediarouter)
    // SMB（Windows の共有フォルダ・NAS）への接続。Apache-2.0
    implementation(libs.smbj)
}
