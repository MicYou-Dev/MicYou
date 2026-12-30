<div align="center">

  <h1>MicYou</h1>

  <img src="./img/app_icon.png" width="128" height="128" />

  <br>

  <a href="https://hellogithub.com/repository/LanRhyme/MicYou" target="_blank"><img src="https://abroad.hellogithub.com/v1/widgets/recommend.svg?rid=14f1a7bc70dc4b3daa2b4668200286e3&claim_uid=9B3umTywnclH56q&theme=neutral" alt="Featured｜HelloGitHub" style="width: 250px; height: 54px;" width="250" height="54" /></a>
  <a href="https://trendshift.io/repositories/25451" target="_blank"><img src="https://trendshift.io/api/badge/repositories/25451" alt="LanRhyme%2FMicYou | Trendshift" style="width: 250px; height: 55px;" width="250" height="55" /></a>

  <a href="./README_zh-cn.md">简体中文</a> | <a href="./README_zh-tw.md">繁體中文</a> | <a href="./README.md">English</a> | <b>日本語</b>

  <a href="https://aur.archlinux.org/packages/micyou-bin"><img alt="AUR Version" src="https://img.shields.io/aur/version/micyou-bin?logo=archlinux&label=micyou-bin"></a>
  <a href="https://qm.qq.com/q/V16hPpWPKO"><img alt="QQ" src="https://img.shields.io/badge/QQ-995452107-12B7F5?style=flat&logo=qq&logoColor=white"></a>
  <a href="https://t.me/MicYouChannel"><img alt="TG" src="https://img.shields.io/badge/Telegram-@MicYouChannel-2CA5E0?style=flat&logo=telegram&logoColor=white"></a>

  <h6>開発者を支援する</h6>

  <a href="https://afdian.com/a/LanRhyme" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/afdian-@LanRhyme-946ce6?style=for-the-badge&logo=afdian&logoColor=white" alt="afdian"></a>

  Wi-Fi、USB、または Web 経由でスマートフォンを PC マイクとして使用できます。

  Android / [iOS](https://github.com/MicYou-Dev/MicYou-iOS) · Windows / Linux / macOS · GUI / CLI / TUI

</div>

## 主な機能

- **多様な接続方式**：Android（Wi-Fi / USB ADB）、[iOS](https://github.com/MicYou-Dev/MicYou-iOS)（Wi-Fi / USB）、QR コードでモバイルブラウザから直接接続できる Web モードに対応します。
- **デスクトップ形態**：Windows / Linux / macOS で、GUI、軽量な CLI（`micyou-cli`）、インタラクティブな TUI（`micyou-tui`）を共通設定で利用できます。
- **音声処理チェーン**：PureVox AI ノイズ抑制、RNNoise、AEC7 エコーキャンセル、残響除去、10 バンド EQ、ゲイン、AGC、VAD を自由に並び替えられます。
- **仮想マイク出力**：Windows（インストーラー同梱の Steam Streaming Microphone）、Linux（PipeWire）、macOS（BlackHole）に対応します。
- **リアルタイム監視**：音量レベル、スペクトラム、ビットレート、レイテンシ、ジッター、パケットロス、バッファ状況を確認でき、ミュートやローカルモニタリングを切り替えられます。
- **モバイルのハンズフリー操作**：Android では起動時の自動接続、切断時の自動再接続、クイック設定タイル、画面端に格納できるフローティングミュートボタンを利用できます。
- **カスタマイズ**：Material 3 テーマ（ライト/ダーク、システムアクセント色、テーマライブラリ、カスタム CSS）、デスクトップのポケットモード、トレイ操作、多言語対応を備えています。
- **プラグイン対応**：Native / WASM デュアルランタイム、内蔵プラグインマーケット、起動時のバックグラウンド更新確認により、カスタム DSP ノード、サウンドパッド、UI パネルを追加できます（[プラグインドキュメント](docs/plugins/README.md)）。

## スクリーンショット

### Android アプリ

|                        メイン画面                        |                           設定                            |
|:---------------------------------------------------------:|:-------------------------------------------------------------:|
| <img src="img/android_screenshot_main.png" width="300" /> | <img src="img/android_screenshot_settings.png" width="300" /> |

### デスクトップアプリ

|                     メイン画面                      |                          設定                           |
|:----------------------------------------------------:|:-----------------------------------------------------------:|
| <img src="img/desktop_screenshot.png" width="480" /> | <img src="img/desktop_screenshot_settings.png" width="480" /> |

## クイックスタート

1. [GitHub Releases](https://github.com/MicYou-Dev/MicYou/releases) からデスクトップ版パッケージと Android APK をダウンロードします。iOS は [MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS/releases/latest) から IPA を入手してください（[インストール手順](https://micyou.top/en/docs/how-to-install-in-ios)）。
2. [クイックスタートガイド](https://micyou.top/en/docs/quick-start)に従って仮想マイクを設定します。
3. 接続方法を選択します。
   - **Wi-Fi**：スマートフォンと PC を同じ LAN に接続し、Wi-Fi を選択します（自動検出または IP 手動入力）。
   - **USB**：USB ケーブルで接続し、USB を選択します（Android は USB デバッグを有効化、Windows で iOS を使う場合は iTunes が必要です）。
   - **Web**：デスクトップで Web を選択し、モバイルブラウザで QR コードを読み取ります。
4. ストリーミングを開始し、通話・ゲーム・録音アプリで仮想マイクを入力デバイスとして選択します。

### 関連ドキュメント

- [ドキュメントとトラブルシューティング](https://micyou.top/en/docs/quick-start)
- [プラグインシステムドキュメント](docs/plugins/README.md)
- [プライベートネットワーク経由の Web モード](docs/web-private-networks.md) · [Web Origin ポリシー](docs/web-origins.md)
- [Android 互換ビルドガイド (API 21+)](docs/android-compat.md)

## 技術スタック

- **Android**：Kotlin、Jetpack Compose、Material 3
- **iOS**：Swift、SwiftUI（[MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS)）
- **デスクトップ**：Tauri 2、Rust（`micyou-core`、`micyou-audio`、`micyou-infer`、`micyou-plugin`）、Vue 3、Vite、Tailwind CSS

## 貢献

バグ報告、機能提案、翻訳、プルリクエストを歓迎します。詳しくは [CONTRIBUTING.md](./CONTRIBUTING.md) をご覧ください。

## コントリビューター

<a href="https://github.com/MicYou-Dev/MicYou/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=MicYou-Dev/MicYou" />
</a>

## スター履歴

<a href="https://www.star-history.com/?repos=micyou-dev%2Fmicyou&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=micyou-dev/micyou&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=micyou-dev/micyou&type=date&theme=light&legend=top-left" />
   <img alt="スター履歴チャート" src="https://api.star-history.com/chart?repos=micyou-dev/micyou&type=date&legend=top-left" />
 </picture>
</a>

## 謝辞

- [AEC7](https://github.com/a2heng/lightweight-aec-48k) と [PureVox](https://github.com/a2heng/lightweight-denoise-48k) を公開している [a2heng](https://github.com/a2heng)
- ミラーを提供している [HeRNET Open Source Software Mirror](https://mirrors.ha.edu.cn/) および [CQU Open Source Software Mirror](https://mirrors.cqu.edu.cn/)
- 更新ダウンロードを高速化している [MirrorChyan](https://mirrorchyan.com/en/get-start)
- すべての[コントリビューター](https://github.com/MicYou-Dev/MicYou/graphs/contributors)

## ライセンス

[GNU General Public License v3.0 with MicYou Plugin Exception](./LICENSE)
