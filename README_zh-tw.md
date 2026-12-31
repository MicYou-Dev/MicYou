<div align="center">

  <h1>MicYou</h1>

  <img src="./img/app_icon.png" width="128" height="128" />

  <br>

  <a href="https://hellogithub.com/repository/LanRhyme/MicYou" target="_blank"><img src="https://abroad.hellogithub.com/v1/widgets/recommend.svg?rid=14f1a7bc70dc4b3daa2b4668200286e3&claim_uid=9B3umTywnclH56q&theme=neutral" alt="Featured｜HelloGitHub" style="width: 250px; height: 54px;" width="250" height="54" /></a>
  <a href="https://trendshift.io/repositories/25451" target="_blank"><img src="https://trendshift.io/api/badge/repositories/25451" alt="LanRhyme%2FMicYou | Trendshift" style="width: 250px; height: 55px;" width="250" height="55" /></a>

  <a href="./README_zh-cn.md">简体中文</a> | <b>繁體中文</b> | <a href="./README.md">English</a> | <a href="./README_ja.md">日本語</a>

  <a href="https://aur.archlinux.org/packages/micyou-bin"><img alt="AUR Version" src="https://img.shields.io/aur/version/micyou-bin?logo=archlinux&label=micyou-bin"></a>
  <a href="https://qm.qq.com/q/V16hPpWPKO"><img alt="QQ" src="https://img.shields.io/badge/QQ-995452107-12B7F5?style=flat&logo=qq&logoColor=white"></a>
  <a href="https://t.me/MicYouChannel"><img alt="TG" src="https://img.shields.io/badge/Telegram-@MicYouChannel-2CA5E0?style=flat&logo=telegram&logoColor=white"></a>

  <h6>贊助支持</h6>

  <a href="https://afdian.com/a/LanRhyme" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/愛發電-@LanRhyme-946ce6?style=for-the-badge&logo=afdian&logoColor=white" alt="愛發電"></a>

  透過 Wi-Fi、USB 或 Web 將手機用作電腦麥克風。

  Android / [iOS](https://github.com/MicYou-Dev/MicYou-iOS) · Windows / Linux / macOS · GUI / CLI / TUI

</div>

## 主要功能

- **多種連線方式**：支援 Android（Wi-Fi / USB ADB）、[iOS](https://github.com/MicYou-Dev/MicYou-iOS)（Wi-Fi / USB），以及掃描 QR Code 即連的瀏覽器 Web 模式。
- **多形態桌面端**：支援 Windows、Linux 與 macOS，提供 GUI、低資源占用 CLI（`micyou-cli`）與互動式 TUI（`micyou-tui`），共用同一套設定。
- **可編排音訊處理鏈**：內建 PureVox AI 降噪、RNNoise、AEC7 聲學回音消除、去混響、10 段等化器、增益、自動增益 (AGC) 與語音偵測 (VAD)。
- **虛擬麥克風輸出**：支援 Windows（安裝程式內建 Steam Streaming Microphone）、Linux（PipeWire）與 macOS（BlackHole）。
- **即時狀態監測**：檢視即時音量、頻譜、位元率、延遲、抖動、封包遺失率與緩衝狀態，隨時切換靜音或本機監聽。
- **行動端便捷控制**：Android 支援啟動自動連線、斷線自動重連、快速設定圖磚，以及可拖曳並貼邊收合的靜音懸浮按鈕。
- **外觀與互動**：Material 3 深淺色主題、系統強調色、主題庫、自訂 CSS、桌面袖珍模式、系統匣控制與多語言介面。
- **外掛系統**：支援 Native 與 WASM 雙執行時期、內建外掛市場、啟動背景更新檢查，可擴充自訂 DSP 節點、音效板與面板（見 [外掛文件](docs/plugins/README.md)）。

## 軟體截圖

### Android 客戶端

|                             主畫面                             |                               設定                               |
|:--------------------------------------------------------------:|:----------------------------------------------------------------:|
| <img src="img/android_screenshot_main_zh-tw.png" width="300" /> | <img src="img/android_screenshot_settings_zh-tw.png" width="300" /> |

### 桌面端

|                         主畫面                          |                              設定                               |
|:-------------------------------------------------------:|:---------------------------------------------------------------:|
| <img src="img/desktop_screenshot_zh-tw.png" width="480" /> | <img src="img/desktop_screenshot_settings_zh-tw.png" width="480" /> |

## 快速開始

1. 從 [GitHub Releases](https://github.com/MicYou-Dev/MicYou/releases) 下載對應作業系統的桌面端安裝套件與 Android APK；iOS 請從 [MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS/releases/latest) 取得 IPA（[安裝說明](https://micyou.top/zh-TW/docs/how-to-install-in-ios)）。
2. 參考[快速開始指南](https://micyou.top/zh-TW/docs/quick-start)設定對應平台的虛擬麥克風。
3. 選擇連線方式：
   - **Wi-Fi**：手機與電腦接入同一區域網路並選擇 Wi-Fi 模式（支援自動探索或手動輸入 IP）。
   - **USB**：使用傳輸線連接並選擇 USB 模式（Android 需啟用 USB 偵錯；iOS 在 Windows 上需安裝 iTunes）。
   - **Web**：桌面端選擇 Web 模式，手機瀏覽器掃描 QR Code 即可使用。
4. 開始傳輸，在通話、遊戲或錄音軟體中選擇虛擬麥克風作為輸入裝置。

### 更多文件

- [使用文件與疑難排解](https://micyou.top/zh-TW/docs/quick-start)
- [外掛系統文件](docs/plugins/README.md)
- [跨內網使用 Web 模式](docs/web-private-networks.md) · [Web Origin 政策](docs/web-origins.md)
- [Android 舊版本相容構建指南 (API 21+)](docs/android-compat.md)

## 技術堆疊

- **Android**：Kotlin、Jetpack Compose、Material 3
- **iOS**：Swift、SwiftUI（[MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS)）
- **桌面端**：Tauri 2、Rust（`micyou-core`、`micyou-audio`、`micyou-infer`、`micyou-plugin`）、Vue 3、Vite、Tailwind CSS

## 貢獻指南

歡迎提交 Bug 回報、功能建議、翻譯或程式碼 PR，詳見 [CONTRIBUTING_zh-tw.md](./CONTRIBUTING_zh-tw.md)。

## 貢獻者

<a href="https://github.com/MicYou-Dev/MicYou/graphs/contributors">
  <img src="https://contrib.rocks/image?repo=MicYou-Dev/MicYou" />
</a>

## Star History

<a href="https://www.star-history.com/?repos=micyou-dev%2Fmicyou&type=date&legend=top-left">
 <picture>
   <source media="(prefers-color-scheme: dark)" srcset="https://api.star-history.com/chart?repos=micyou-dev/micyou&type=date&theme=dark&legend=top-left" />
   <source media="(prefers-color-scheme: light)" srcset="https://api.star-history.com/chart?repos=micyou-dev/micyou&type=date&theme=light&legend=top-left" />
   <img alt="Star History Chart" src="https://api.star-history.com/chart?repos=micyou-dev/micyou&type=date&legend=top-left" />
 </picture>
</a>

## 致謝

- [a2heng](https://github.com/a2heng) 開源 [AEC7](https://github.com/a2heng/lightweight-aec-48k) 與 [PureVox](https://github.com/a2heng/lightweight-denoise-48k)
- [河南省教育科研網開源軟體鏡像站](https://mirrors.ha.edu.cn/) 與 [重慶大學開源軟體鏡像站](https://mirrors.cqu.edu.cn/) 提供鏡像服務
- [Mirror 醬](https://mirrorchyan.com/zh/get-start) 提供更新下載加速服務
- 所有[貢獻者](https://github.com/MicYou-Dev/MicYou/graphs/contributors)

## 許可證

[GNU General Public License v3.0 附帶 MicYou Plugin Exception](./LICENSE)
