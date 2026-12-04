# K-tune2

Android向けの、シンプルな YouTube Music クライアントです。
Kotlin Multiplatform + Compose Multiplatform で作っていて、将来的にPC版にも対応する予定です。

> [!NOTE]
> 個人開発の非公式アプリです。Google / YouTube とは関係ありません。
> YouTube の非公開APIを使っているため、仕様変更で動かなくなることがあります。

## できること

- YouTube Music アカウントへのログイン（アプリ内のWebViewでGoogleにログイン）
- ホーム（おすすめ）の表示
- ライブラリのプレイリスト一覧
- プレイリスト・アルバムの曲一覧と再生（シャッフル対応）
- 1曲から始まるラジオ再生
- バックグラウンド再生、通知・ロック画面からの操作（Media3）

## 構成

| モジュール | 内容 |
|---|---|
| `shared` | Android・PC共通。YouTube Music との通信、全画面のUI（Compose Multiplatform） |
| `androidApp` | Android専用。再生サービス（Media3 / ExoPlayer）、ログイン画面、ログイン情報の保存 |

主なライブラリ：

- [InnerTubeX](https://github.com/MetrolistGroup/innertubex) — YouTube の InnerTube API 通信と再生URLの解決
- Media3（ExoPlayer, MediaSession）
- Ktor, kotlinx.serialization, Coil 3

## ビルド

必要なもの：Android Studio（JDK 21 同梱）、Android SDK（compileSdk 37.2）

```powershell
.\gradlew.bat :androidApp:assembleRelease
```

APK は `androidApp/build/outputs/apk/release/` に出力されます（R8で最適化済み）。

## 未対応

- 検索、アーティストページ、歌詞、ダウンロード
- SABR 方式のストリーム（この方式しか返らない曲は再生できないことがあります）
- PC版のアプリ本体（共通部分のターゲットのみ用意済み）

## ライセンス

[GPL-3.0](LICENSE)

GPL-3.0 で公開されている InnerTubeX を使っているため、このアプリも GPL-3.0 です。
