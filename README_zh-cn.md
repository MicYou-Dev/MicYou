<div align="center">

  <h1>MicYou</h1>

  <img src="./img/app_icon.png" width="128" height="128" />

  <br>

  <a href="https://hellogithub.com/repository/LanRhyme/MicYou" target="_blank"><img src="https://abroad.hellogithub.com/v1/widgets/recommend.svg?rid=14f1a7bc70dc4b3daa2b4668200286e3&claim_uid=9B3umTywnclH56q&theme=neutral" alt="Featured｜HelloGitHub" style="width: 250px; height: 54px;" width="250" height="54" /></a>
  <a href="https://trendshift.io/repositories/25451" target="_blank"><img src="https://trendshift.io/api/badge/repositories/25451" alt="LanRhyme%2FMicYou | Trendshift" style="width: 250px; height: 55px;" width="250" height="55" /></a>

  <b>简体中文</b> | <a href="./README_zh-tw.md">繁體中文</a> | <a href="./README.md">English</a> | <a href="./README_ja.md">日本語</a>

  <a href="https://aur.archlinux.org/packages/micyou-bin"><img alt="AUR Version" src="https://img.shields.io/aur/version/micyou-bin?logo=archlinux&label=micyou-bin"></a>
  <a href="https://qm.qq.com/q/V16hPpWPKO"><img alt="QQ" src="https://img.shields.io/badge/QQ-995452107-12B7F5?style=flat&logo=qq&logoColor=white"></a>
  <a href="https://t.me/MicYouChannel"><img alt="TG" src="https://img.shields.io/badge/Telegram-@MicYouChannel-2CA5E0?style=flat&logo=telegram&logoColor=white"></a>

  <h6>赞助支持</h6>

  <a href="https://afdian.com/a/LanRhyme" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/爱发电-@LanRhyme-946ce6?style=for-the-badge&logo=afdian&logoColor=white" alt="爱发电"></a>

  通过 Wi-Fi、USB 或 Web 将手机用作电脑麦克风。

  Android / [iOS](https://github.com/MicYou-Dev/MicYou-iOS) · Windows / Linux / macOS · GUI / CLI / TUI

</div>

## 主要功能

- **多种连接方式**：支持 Android（Wi-Fi / USB ADB）、[iOS](https://github.com/MicYou-Dev/MicYou-iOS)（Wi-Fi / USB），以及扫码即连的浏览器 Web 模式。
- **多形态桌面端**：支持 Windows、Linux 和 macOS，提供 GUI、低占用 CLI（`micyou-cli`）与交互式 TUI（`micyou-tui`），共用同一套配置。
- **可编排音频处理链**：内置 PureVox AI 降噪、RNNoise、AEC7 声学回声消除、去混响、10 段均衡器、增益、自动增益 (AGC) 与人声检测 (VAD)。
- **虚拟麦克风输出**：支持 Windows（安装包内置 Steam Streaming Microphone）、Linux（PipeWire）与 macOS（BlackHole）。
- **实时状态监测**：查看实时电平、频谱、比特率、延迟、抖动、丢包率与缓冲状态，随时开关静音或本地监听。
- **移动端便捷控制**：Android 支持启动自动连接、断线自动重连、快捷设置磁贴，以及可拖动并贴边收起的静音悬浮按钮。
- **外观与交互**：Material 3 深浅色主题、系统强调色、主题库、自定义 CSS、桌面袖珍模式、系统托盘控制与多语言支持。
- **插件系统**：支持 Native 与 WASM 双运行时、内置插件市场、启动后台更新检查，可扩展自定义 DSP 节点、音效板与面板（见 [插件文档](docs/plugins/README.md)）。

## 软件截图

### Android 客户端

|                             主界面                             |                               设置                               |
|:--------------------------------------------------------------:|:----------------------------------------------------------------:|
| <img src="img/android_screenshot_main_zh-cn.png" width="300" /> | <img src="img/android_screenshot_settings_zh-cn.png" width="300" /> |

### 桌面端

|                         主界面                          |                              设置                               |
|:-------------------------------------------------------:|:---------------------------------------------------------------:|
| <img src="img/desktop_screenshot_zh-cn.png" width="480" /> | <img src="img/desktop_screenshot_settings_zh-cn.png" width="480" /> |

## 快速开始

1. 从 [GitHub Releases](https://github.com/MicYou-Dev/MicYou/releases) 下载对应系统的桌面端安装包与 Android APK；iOS 请从 [MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS/releases/latest) 获取 IPA（[安装说明](https://micyou.top/docs/how-to-install-in-ios)）。
2. 参考[快速开始指南](https://micyou.top/docs/quick-start)配置对应平台的虚拟麦克风。
3. 选择连接方式：
   - **Wi-Fi**：手机与电脑接入同一局域网并选择 Wi-Fi 模式（支持自动发现或手动输入 IP）。
   - **USB**：使用数据线连接并选择 USB 模式（Android 需开启 USB 调试；iOS 在 Windows 上需安装 iTunes）。
   - **Web**：桌面端选择 Web 模式，手机浏览器扫码即可使用。
4. 开始传输，在通话、游戏或录音软件中选择虚拟麦克风作为输入设备。

### 更多文档

- [使用文档与故障排查](https://micyou.top/docs/quick-start)
- [插件系统文档](docs/plugins/README.md)
- [跨内网使用 Web 模式](docs/web-private-networks.md) · [Web Origin 策略](docs/web-origins.md)
- [Android 低版本兼容构建指南 (API 21+)](docs/android-compat.md)

## 技术栈

- **Android**：Kotlin、Jetpack Compose、Material 3
- **iOS**：Swift、SwiftUI（[MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS)）
- **桌面端**：Tauri 2、Rust（`micyou-core`、`micyou-audio`、`micyou-infer`、`micyou-plugin`）、Vue 3、Vite、Tailwind CSS

## 贡献指南

欢迎提交 Bug 报告、功能建议、翻译或代码 PR，详见 [CONTRIBUTING_zh-cn.md](./CONTRIBUTING_zh-cn.md)。

## 贡献者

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

## 致谢

- [a2heng](https://github.com/a2heng) 开源 [AEC7](https://github.com/a2heng/lightweight-aec-48k) 与 [PureVox](https://github.com/a2heng/lightweight-denoise-48k)
- [河南省教育科研网开源软件镜像站](https://mirrors.ha.edu.cn/) 与 [重庆大学开源软件镜像站](https://mirrors.cqu.edu.cn/) 提供镜像服务
- [Mirror 酱](https://mirrorchyan.com/zh/get-start) 提供更新下载加速服务
- 所有[贡献者](https://github.com/MicYou-Dev/MicYou/graphs/contributors)

## 许可证

[GNU General Public License v3.0 附带 MicYou Plugin Exception](./LICENSE)
