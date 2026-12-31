# 为 MicYou 做出贡献

本指南介绍项目结构、源码构建方式、国际化规范与提交流程。

## 项目结构

- `composeApp/` — Android 客户端（Kotlin、Jetpack Compose、Material 3）
- `tauri-app/` — 桌面端应用
  - `src/` — Vue 3 + Vite + Tailwind CSS 前端
  - `src-tauri/` — Tauri 2 GUI 壳层
  - `crates/` — 共享 Rust 工作区 crate：
    - `micyou-protocol` — Protobuf 通信协议与魔数定义
    - `micyou-infer` — 零依赖纯 Rust 推理虚拟机，运行嵌入的 MCYI 模型（PureVox6 / AEC7）
    - `micyou-core` — 无界面服务端核心、TCP/UDP/Web 传输、抖动缓冲、生命周期与系统集成
    - `micyou-audio` — cpal 音频输出引擎、DSP 处理链与各平台 AEC 环回采集
    - `micyou-plugin` — Native 与 WASM 插件运行时、总线与 DSP 挂钩
    - `micyou-cli` — 命令行前端库（通过 `micyou cli ...` 启动）
    - `micyou-tui` — 终端交互前端库（通过 `micyou tui` 启动）
- `plugins/` — 示例插件与开发模板
- `docs/` — 架构、插件、Web 模式与兼容构建文档
- `img/` — README 截图

## 环境要求

- **Android**：JDK 21，Android SDK `compileSdk 37`、`targetSdk 36`、`minSdk 24`（`build-tools 36.1.0`）
- **桌面前端**：Bun（版本由 `tauri-app/package.json` 的 `packageManager` 锁定）
- **桌面后端**：Rust stable + Cargo，以及 `cargo-about`（用于生成第三方许可清单）。Linux 还需安装 Tauri 2 系统库：`libwebkit2gtk-4.1-dev`、`libayatana-appindicator3-dev`、`librsvg2-dev`、`patchelf`、`libxdo-dev`、`libssl-dev`、`libasound2-dev`。Windows 发布安装程序使用 Inno Setup（`src-tauri/installer.iss`）。

## 从源代码构建

### Android（APK）

```bash
./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug
```

低版本兼容构建（Android 5.0+ / API 21+，32 位 ABI）见 [docs/android-compat.md](docs/android-compat.md)。

维护者可选配置：发布签名通过 `ANDROID_KEYSTORE_PATH`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 环境变量设置；`local.properties` 中的 `AIFADIAN_API_TOKEN` 与 `AIFADIAN_USER_ID` 用于启用应用内赞助者列表。

### 桌面前端与 Web 客户端测试

```bash
cd tauri-app
bun install
bun run build       # 生成许可清单 + vue-tsc --noEmit + vite build
bun run test:web    # Web 客户端（tauri-app/crates/micyou-core/assets/web_client.html）单元测试
```

如需端到端验证 Web 模式，请先退出桌面 GUI 后运行 `cargo run -p micyou-app -- cli serve --mode web --port 8443`。

### 桌面 GUI、CLI 与 TUI

```bash
cd tauri-app
bun run tauri dev                        # GUI 开发模式
bun run tauri build                      # 发布包（Windows 为 Inno Setup，Linux 为 .deb/.rpm/.AppImage，macOS 为 .dmg）
cargo test --workspace                   # Rust 单元测试（运行原生插件集成测试前需先执行 cargo build -p micyou-plugin-fixture-native）
cargo clippy --workspace --all-targets
cargo run -p micyou-app -- cli serve     # CLI 服务端（运行 `-- cli --help` 查看全部命令）
cargo run -p micyou-app -- tui           # TUI 仪表盘
```

GUI、CLI 与 TUI 是同一个 `micyou` 可执行文件的不同模式，并共享同一份服务器配置与 DSP 设置。
### 版本管理

版本号唯一来源为 `gradle.properties`（`project.version`、`project.version.code`），修改后执行同步：

```bash
cd tauri-app && bun run sync-version
```

## 国际化（i18n）

修改任一平台的界面文案时，请确保该平台全部语言文件的键集合与占位符保持一致。技术日志与线协议错误信息保持英文。

### Android

- 位置：`composeApp/src/main/res/values*/strings.xml`（`values/` 与 `values-en/` 为英文基准，`values-zh/`、`values-zh-rTW/`、`values-zh-rHK/`，以及彩蛋语言 `values-zh-rHD/` 与 `values-ca/`）。
- 注册位置：`composeApp/src/main/kotlin/com/lanrhyme/micyou/util/Localization.kt` 中的 `AppLanguage`。

### 桌面端

- 位置：`tauri-app/src/shared/locales/*.json`（`en`、`zh`、`zh-tw`、`zh-hk`，以及彩蛋语言 `zh-ss`、`cat`、`lzh`）。
- 注册位置：`tauri-app/src/i18n.ts` 中的 `APP_LANGUAGES` 与按需加载表。

## 提交更改

提交信息与 PR 标题遵循 [Conventional Commits](https://www.conventionalcommits.org/)（例如 `feat(i18n): add fr localization`、`fix: handle audio focus loss`）。

提交 PR 前请确认通过以下检查：

- 所修改平台的语言文件键集合一致
- `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`（改动 Android 构建或 UI 组件时同时验证 `-Pmicyou.androidCompat=api21`）
- `cd tauri-app && bun run build && cargo test --workspace && cargo clippy --workspace --all-targets`

参与贡献即表示您同意贡献内容按 [GNU General Public License v3.0 附带 MicYou Plugin Exception](./LICENSE) 许可，并遵守项目[行为准则](./CODE_OF_CONDUCT.md)。
