# K-tune2

Android と PC（Windows・Mac・Linux）向けの、シンプルな YouTube Music クライアントです。
Kotlin Multiplatform + Compose Multiplatform で作っていて、画面と機能は Android 版と PC 版で共通です。

> [!NOTE]
> 個人開発の非公式アプリです。Google / YouTube とは関係ありません。
> YouTube の非公開APIを使っているため、仕様変更で動かなくなることがあります。

## できること

- YouTube Music アカウントへのログイン（アプリ内のWebViewでGoogleにログイン）。複数のアカウントを保存して切り替えられる
- ホーム（おすすめ）の表示
- 曲・アルバム・プレイリスト・アーティストの検索（入力候補つき）
- ライブラリのプレイリスト一覧、プレイリストのピン止め
- プレイリスト・アルバムの再生／シャッフル再生、曲を選ぶとそこから最後までを再生
- 曲・プレイリストの「次に再生」「再生キューに追加」、曲の情報
- 再生キューの並べ替え・削除・シャッフル・全削除・重複している曲の削除、1曲リピート
- キューの最後まで再生したら「停止」「キューを繰り返す」「似た曲を続けて再生」を選べる
- 再生デバイス（スピーカー・Bluetooth など）の切り替え
- 音質の設定（Wi-Fi・モバイルデータで別々に「高音質／自動／低音質」）
- 音量の正規化（曲ごとの音量の差をそろえる）
- 音量を一定にする（1曲の中で小さい所を持ち上げ、大きい所を抑えて、音量の変化を少なくする。強さはスライダーで調整）
- イコライザー（プリセットと各バンドの調整）、左右のバランス、ステレオ／モノラルの切り替え
- 再生中の曲の「詳細」（音質・正規化した量・出力の状態など）
- テーマ（ダーク・ライト・システムの設定に従う）、ハイライトカラーとシークバーの色の変更
- 再生画面の巻き戻し・早送りボタン（秒数・表示の有無は設定で変更）
- 曲・プレイリストのダウンロード（Wi-Fi のときだけにもできる）、ダウンロードした曲のオフライン再生（ライブラリの「ローカル」タブ）
- 再生中の曲の歌詞（同期歌詞を再生位置に合わせて表示、行を押すとそこへ移動）
- 歌詞の取得元（LRCLIB / YouTube Music / lrc.red / KuGou）の順番・オンオフの設定。どこから取った歌詞かは「詳細」に表示
- 曲の取得元の順番・オンオフの設定：YouTube Music（音源）、YouTube（MV）、アドオン（音声を返すサーバーの URL を登録）。MV の曲の音源版や、音源の曲の MV 版も自動で探す
- NAS や Windows の共有フォルダ（SMB2 / SMB3）に接続して、フォルダをたどって音声ファイルを再生（ライブラリの「ローカル」タブ。ゲスト接続にも対応、パスワードは端末内で暗号化して保存。[smbj](https://github.com/hierynomus/smbj) を使用）
- 再生中の曲（動画）の YouTube のコメント
- アプリ内のプレイリスト（作成・名前の変更・削除、曲の追加・並べ替え・削除）。曲やプレイリストのメニューの「プレイリストに追加」から追加でき、ライブラリの「ローカル」タブに並ぶ
- バックグラウンド再生、通知・ロック画面からの操作（Media3）
- 設定の「オープンソースライセンス」で、使っているライブラリとそのライセンスを表示
- 新しいバージョンのお知らせ（起動したときに GitHub のリリースを確認。「この版は通知しない」も選べる。設定でオフにできる）

### PC版

上の機能は PC 版でも同じように使えます。PC 版ならではの点：

- ログインは普段使いのブラウザで行う。ブラウザで YouTube Music にログインし、開発者ツールでコピーした Cookie をアプリに貼り付ける（手順はログイン画面に表示。残りの値はアプリが自動で読む）
- 音声は FFmpeg（同梱）でデコードし、正規化・音量の一定化・イコライザー・バランス・モノラルはアプリ内で処理する。イコライザーのバンドとプリセットは Android の標準と同じ
- 再生デバイスは、PC の音声出力の一覧から選ぶ
- 窓を閉じても再生中ならタスクトレイに残って再生を続ける。トレイのメニューから再生・一時停止・曲送り
- キーボードのメディアキー（再生・一時停止、次の曲、前の曲）で操作できる（Windows・Linux。Mac は対象外）
- Discord Rich Presence：再生中の曲を Discord のプロフィールに「〇〇を聴いています」と出す（曲名・アーティスト・ジャケット・残り時間、YouTube Music で開くボタンと GitHub のページを開くボタン）。一時停止すると消える。設定でオフにできる
- ログイン情報と共有フォルダのパスワードは暗号化して保存（Windows は鍵を DPAPI で保護）
- 「Wi-Fi のときだけダウンロード」は PC では関係なく、いつもダウンロードする。音質は Wi-Fi の設定を使う
- データの保存先：Windows は `%APPDATA%\K-tune2`、Mac は `~/Library/Application Support/K-tune2`、Linux は `~/.local/share/k-tune2`

## 構成

| モジュール | 内容 |
|---|---|
| `shared` | Android・PC共通。YouTube Music との通信、全画面のUI（Compose Multiplatform） |
| `androidApp` | Android専用。再生サービス（Media3 / ExoPlayer）、ログイン画面、ログイン情報の保存 |
| `desktopApp` | PC専用。再生エンジン（FFmpeg + Java Sound）、Cookie でのログイン、保存・暗号化、トレイ、メディアキー、Discord Rich Presence |

主なライブラリ：

- [InnerTubeX](https://github.com/MetrolistGroup/innertubex) — YouTube の InnerTube API 通信と再生URLの解決
- Media3（ExoPlayer, MediaSession）
- PC版：JavaCV（FFmpeg）、JNA、JNativeHook
- Ktor, kotlinx.serialization, Coil 3

## ビルド

必要なもの：Android Studio（JDK 21 同梱）、Android SDK（compileSdk 37.2）

```powershell
.\gradlew.bat :androidApp:assembleRelease
```

APK は `androidApp/build/outputs/apk/release/` に出力されます（R8で最適化済み）。

### PC版

JDK 17 以上（Android Studio 同梱の JDK でよい）があれば、そのまま起動できます。

```powershell
.\gradlew.bat :desktopApp:run
```

配布用のインストーラーは、それぞれの OS の上でビルドします（同梱する FFmpeg がビルドした OS 用になるため）。
インストーラーを作るには `jpackage` を含む JDK 17 以上（[Temurin](https://adoptium.net) など）が必要です。Android Studio に同梱の JDK には `jpackage` が無いので、`JAVA_HOME` をそちらの JDK に向けてください。

| OS | コマンド | 出力 |
|---|---|---|
| Windows | `.\gradlew.bat :desktopApp:packageMsi` | `desktopApp/build/compose/binaries/main/msi/` |
| Mac | `./gradlew :desktopApp:packageDmg` | `desktopApp/build/compose/binaries/main/dmg/` |
| Linux | `./gradlew :desktopApp:packageDeb` | `desktopApp/build/compose/binaries/main/deb/` |

## 未対応

- コメントの返信の表示、コメントの投稿
- SABR 方式のストリーム（この方式しか返らない曲は再生できないことがあります）
- PC版：Mac のメディアキー、OS のメディア操作パネル（Windows の音量フライアウトなど）への表示

## ライセンス

[GPL-3.0](LICENSE)

GPL-3.0 で公開されている InnerTubeX を使っているため、このアプリも GPL-3.0 です。
