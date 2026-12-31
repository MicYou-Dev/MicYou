<div align="center">

  <h1>MicYou</h1>

  <img src="./img/app_icon.png" width="128" height="128" />

  <br>

  <a href="https://hellogithub.com/repository/LanRhyme/MicYou" target="_blank"><img src="https://abroad.hellogithub.com/v1/widgets/recommend.svg?rid=14f1a7bc70dc4b3daa2b4668200286e3&claim_uid=9B3umTywnclH56q&theme=neutral" alt="Featured｜HelloGitHub" style="width: 250px; height: 54px;" width="250" height="54" /></a>
  <a href="https://trendshift.io/repositories/25451" target="_blank"><img src="https://trendshift.io/api/badge/repositories/25451" alt="LanRhyme%2FMicYou | Trendshift" style="width: 250px; height: 55px;" width="250" height="55" /></a>

  <a href="./README_zh-cn.md">简体中文</a> | <a href="./README_zh-tw.md">繁體中文</a> | <b>English</b> | <a href="./README_ja.md">日本語</a>

  <a href="https://aur.archlinux.org/packages/micyou-bin"><img alt="AUR Version" src="https://img.shields.io/aur/version/micyou-bin?logo=archlinux&label=micyou-bin"></a>
  <a href="https://qm.qq.com/q/V16hPpWPKO"><img alt="QQ" src="https://img.shields.io/badge/QQ-995452107-12B7F5?style=flat&logo=qq&logoColor=white"></a>
  <a href="https://t.me/MicYouChannel"><img alt="TG" src="https://img.shields.io/badge/Telegram-@MicYouChannel-2CA5E0?style=flat&logo=telegram&logoColor=white"></a>

  <h6>Support Me</h6>

  <a href="https://afdian.com/a/LanRhyme" target="_blank" rel="noopener noreferrer"><img src="https://img.shields.io/badge/afdian-@LanRhyme-946ce6?style=for-the-badge&logo=afdian&logoColor=white" alt="afdian"></a>

  Use your phone as a PC microphone over Wi-Fi, USB, or Web.

  Android / [iOS](https://github.com/MicYou-Dev/MicYou-iOS) · Windows / Linux / macOS · GUI / CLI / TUI

</div>

## Features

- **Multiple transports**: Stream from Android (Wi-Fi / USB via ADB), [iOS](https://github.com/MicYou-Dev/MicYou-iOS) (Wi-Fi / USB), or any mobile browser via QR code (Web mode).
- **Desktop frontends**: Run the server on Windows, Linux, or macOS via the GUI, low-overhead CLI (`micyou-cli`), or interactive TUI (`micyou-tui`) with shared configuration.
- **Audio processing**: Reorderable DSP chain with PureVox AI & RNNoise noise suppression, AEC7 echo cancellation, dereverb, 10-band EQ, gain, AGC, and VAD.
- **Virtual microphone output**: Routes audio through Steam Streaming Microphone (bundled with the Windows installer), PipeWire (Linux), or BlackHole (macOS).
- **Live telemetry & controls**: Monitor level, spectrum, bitrate, latency, jitter, packet loss, and buffer status; toggle mute or local audio monitoring anytime.
- **Hands-free mobile controls**: Auto-connect on launch, configurable auto-reconnect, Quick Settings tile, and a draggable edge-docking floating mute button on Android.
- **Customization**: Material 3 themes (light/dark, system accent, custom CSS, theme library), desktop pocket mode, system tray controls, and multi-language UI.
- **Plugin ecosystem**: Native and WASM runtimes, built-in plugin marketplace, background update checks, and custom DSP nodes, soundpads, or UI panels ([Plugin docs](docs/plugins/README.md)).

## Screenshots

### Android

|                        Main Screen                        |                           Settings                            |
|:---------------------------------------------------------:|:-------------------------------------------------------------:|
| <img src="img/android_screenshot_main.png" width="300" /> | <img src="img/android_screenshot_settings.png" width="300" /> |

### Desktop

|                     Main Screen                      |                          Settings                           |
|:----------------------------------------------------:|:-----------------------------------------------------------:|
| <img src="img/desktop_screenshot.png" width="480" /> | <img src="img/desktop_screenshot_settings.png" width="480" /> |

## Quick Start

1. Download the desktop package and Android APK from [GitHub Releases](https://github.com/MicYou-Dev/MicYou/releases). For iOS, download the IPA from [MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS/releases/latest) ([install guide](https://micyou.top/en/docs/how-to-install-in-ios)).
2. Configure the virtual microphone for your platform following the [Quick Start guide](https://micyou.top/en/docs/quick-start).
3. Choose a mode:
   - **Wi-Fi**: Put phone and PC on the same LAN and select Wi-Fi (mDNS auto-discovery or manual IP).
   - **USB**: Connect via USB cable and select USB (enable USB debugging on Android; install iTunes on Windows for iOS).
   - **Web**: Select Web on desktop and scan the QR code in a mobile browser.
4. Start streaming and pick the virtual microphone as the input in your call, game, or recording app.

### Further Reading

- [Documentation & Troubleshooting](https://micyou.top/en/docs/quick-start)
- [Plugin System Documentation](docs/plugins/README.md)
- [Web Mode Across Private Networks](docs/web-private-networks.md) · [Web Origin Policy](docs/web-origins.md)
- [Android Legacy Compatibility Build (API 21+)](docs/android-compat.md)

## Tech Stack

- **Android**: Kotlin, Jetpack Compose, Material 3
- **iOS**: Swift, SwiftUI ([MicYou-iOS](https://github.com/MicYou-Dev/MicYou-iOS))
- **Desktop**: Tauri 2, Rust (`micyou-core`, `micyou-audio`, `micyou-infer`, `micyou-plugin`), Vue 3, Vite, Tailwind CSS

## Contributing

Bug reports, feature suggestions, translations, and pull requests are welcome. See [CONTRIBUTING.md](./CONTRIBUTING.md).

## Contributors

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

## Acknowledgments

- [a2heng](https://github.com/a2heng) for open-sourcing [AEC7](https://github.com/a2heng/lightweight-aec-48k) and [PureVox](https://github.com/a2heng/lightweight-denoise-48k)
- [HeRNET Open Source Software Mirror](https://mirrors.ha.edu.cn/) and [CQU Open Source Software Mirror](https://mirrors.cqu.edu.cn/) for mirror hosting
- [MirrorChyan](https://mirrorchyan.com/en/get-start) for update download acceleration
- All [contributors](https://github.com/MicYou-Dev/MicYou/graphs/contributors)

## License

[GNU General Public License v3.0 with MicYou Plugin Exception](./LICENSE)
