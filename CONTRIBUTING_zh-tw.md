# 為 MicYou 做出貢獻

本指南介紹專案結構、原始碼構建方式、國際化規範與提交流程。

## 專案結構

- `composeApp/` — Android 客戶端（Kotlin、Jetpack Compose、Material 3）
- `tauri-app/` — 桌面端應用
  - `src/` — Vue 3 + Vite + Tailwind CSS 前端
  - `src-tauri/` — Tauri 2 GUI 殼層
  - `crates/` — 共用 Rust 工作區 crate：
    - `micyou-protocol` — Protobuf 通訊協定與魔數定義
    - `micyou-infer` — 零依賴純 Rust 推論虛擬機，執行嵌入的 MCYI 模型（PureVox6 / AEC7）
    - `micyou-core` — 無介面伺服端核心、TCP/UDP/Web 傳輸、抖動緩衝、生命週期與系統整合
    - `micyou-audio` — cpal 音訊輸出引擎、DSP 處理鏈與各平台 AEC 環回擷取
    - `micyou-plugin` — Native 與 WASM 外掛執行時期、匯流排與 DSP 掛鉤
    - `micyou-cli` — 命令列前端函式庫（透過 `micyou cli ...` 啟動）
    - `micyou-tui` — 終端機互動前端函式庫（透過 `micyou tui` 啟動）
- `plugins/` — 範例外掛與開發範本
- `docs/` — 架構、外掛、Web 模式與相容構建文件
- `img/` — README 截圖

## 環境需求

- **Android**：JDK 21，Android SDK `compileSdk 37`、`targetSdk 36`、`minSdk 24`（`build-tools 36.1.0`）
- **桌面前端**：Bun（版本由 `tauri-app/package.json` 的 `packageManager` 鎖定）
- **桌面後端**：Rust stable + Cargo，以及 `cargo-about`（用於產生第三方授權清單）。Linux 還需安裝 Tauri 2 系統程式庫：`libwebkit2gtk-4.1-dev`、`libayatana-appindicator3-dev`、`librsvg2-dev`、`patchelf`、`libxdo-dev`、`libssl-dev`、`libasound2-dev`。Windows 發布安裝程式使用 Inno Setup（`src-tauri/installer.iss`）。

## 從原始碼構建

### Android（APK）

```bash
./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug
```

舊版本相容構建（Android 5.0+ / API 21+，32 位元 ABI）見 [docs/android-compat.md](docs/android-compat.md)。

維護者選用設定：發布簽名透過 `ANDROID_KEYSTORE_PATH`、`ANDROID_KEYSTORE_PASSWORD`、`ANDROID_KEY_ALIAS`、`ANDROID_KEY_PASSWORD` 環境變數設定；`local.properties` 中的 `AIFADIAN_API_TOKEN` 與 `AIFADIAN_USER_ID` 用於啟用應用程式內贊助者清單。

### 桌面前端與 Web 客戶端測試

```bash
cd tauri-app
bun install
bun run build       # 產生授權清單 + vue-tsc --noEmit + vite build
bun run test:web    # Web 客戶端（tauri-app/crates/micyou-core/assets/web_client.html）單元測試
```

如需端對端驗證 Web 模式，請先關閉桌面 GUI 後執行 `cargo run -p micyou-app -- cli serve --mode web --port 8443`。

### 桌面 GUI、CLI 與 TUI

```bash
cd tauri-app
bun run tauri dev                        # GUI 開發模式
bun run tauri build                      # 發布套件（Windows 為 Inno Setup，Linux 為 .deb/.rpm/.AppImage，macOS 為 .dmg）
cargo test --workspace                   # Rust 單元測試（執行原生外掛整合測試前需先執行 cargo build -p micyou-plugin-fixture-native）
cargo clippy --workspace --all-targets
cargo run -p micyou-app -- cli serve     # CLI 伺服端（執行 `-- cli --help` 查看全部指令）
cargo run -p micyou-app -- tui           # TUI 儀表板
```

GUI、CLI 與 TUI 是同一個 `micyou` 可執行檔的不同模式，並共用同一份伺服器設定與 DSP 設定。
### 版本管理

版本號唯一來源為 `gradle.properties`（`project.version`、`project.version.code`），修改後執行同步：

```bash
cd tauri-app && bun run sync-version
```

## 國際化（i18n）

修改任一平台的介面文案時，請確保該平台全部語言檔案的鍵集合與預留位置保持一致。技術日誌與線協定錯誤訊息保持英文。

### Android

- 位置：`composeApp/src/main/res/values*/strings.xml`（`values/` 與 `values-en/` 為英文基準，`values-zh/`、`values-zh-rTW/`、`values-zh-rHK/`，以及彩蛋語言 `values-zh-rHD/` 與 `values-ca/`）。
- 註冊位置：`composeApp/src/main/kotlin/com/lanrhyme/micyou/util/Localization.kt` 中的 `AppLanguage`。

### 桌面端

- 位置：`tauri-app/src/shared/locales/*.json`（`en`、`zh`、`zh-tw`、`zh-hk`，以及彩蛋語言 `zh-ss`、`cat`、`lzh`）。
- 註冊位置：`tauri-app/src/i18n.ts` 中的 `APP_LANGUAGES` 與按需載入表。

## 提交變更

提交訊息與 PR 標題遵循 [Conventional Commits](https://www.conventionalcommits.org/)（例如 `feat(i18n): add fr localization`、`fix: handle audio focus loss`）。

提交 PR 前請確認通過以下檢查：

- 所修改平台的語言檔案鍵集合一致
- `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug`（改動 Android 構建或 UI 元件時同時驗證 `-Pmicyou.androidCompat=api21`）
- `cd tauri-app && bun run build && cargo test --workspace && cargo clippy --workspace --all-targets`

參與貢獻即表示您同意貢獻內容依 [GNU General Public License v3.0 附帶 MicYou Plugin Exception](./LICENSE) 授權，並遵守專案[行為準則](./CODE_OF_CONDUCT.md)。
