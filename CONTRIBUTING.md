# Contributing to MicYou

This guide covers the project layout, building from source, localization, and submitting changes.

## Project Layout

- `composeApp/` — Android client (Kotlin, Jetpack Compose, Material 3)
- `tauri-app/` — Desktop app
  - `src/` — Vue 3 + Vite + Tailwind CSS frontend
  - `src-tauri/` — Tauri 2 GUI shell
  - `crates/` — shared Rust workspace crates:
    - `micyou-protocol` — Protobuf wire protocol definitions and magic constants
    - `micyou-infer` — zero-dependency pure-Rust inference VM for embedded MCYI models (PureVox6 / AEC7)
    - `micyou-core` — headless server core, TCP/UDP/Web transports, jitter buffer, lifecycle, and OS integrations
    - `micyou-audio` — cpal output engine, DSP chain, and platform AEC loopback capture
    - `micyou-plugin` — Native and WASM plugin runtime, bus, and DSP hook
    - `micyou-cli` — command-line frontend library (launched as `micyou cli ...`)
    - `micyou-tui` — interactive terminal frontend library (launched as `micyou tui`)
- `plugins/` — example plugins and templates
- `docs/` — architecture, plugin, Web mode, and compatibility build docs
- `img/` — README screenshots

## Environment Requirements

- **Android**: JDK 21, Android SDK `compileSdk 37`, `targetSdk 36`, `minSdk 24` (`build-tools 36.1.0`)
- **Desktop frontend**: Bun (pinned by `packageManager` in `tauri-app/package.json`)
- **Desktop backend**: Rust stable + Cargo, plus `cargo-about` (for generating third-party licenses). On Linux, install the Tauri 2 system libraries: `libwebkit2gtk-4.1-dev`, `libayatana-appindicator3-dev`, `librsvg2-dev`, `patchelf`, `libxdo-dev`, `libssl-dev`, `libasound2-dev`. On Windows, Inno Setup (`src-tauri/installer.iss`) is used for release installers.

## Building from Source

### Android (APK)

```bash
./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug
```

For legacy devices (Android 5.0+ / API 21+, 32-bit ABIs), see [docs/android-compat.md](docs/android-compat.md).

Optional maintainer configuration: release signing uses `ANDROID_KEYSTORE_PATH`, `ANDROID_KEYSTORE_PASSWORD`, `ANDROID_KEY_ALIAS`, and `ANDROID_KEY_PASSWORD`; `AIFADIAN_API_TOKEN` and `AIFADIAN_USER_ID` in `local.properties` enable the in-app Sponsors list.

### Desktop Frontend & Web Client Tests

```bash
cd tauri-app
bun install
bun run build       # generates licenses + vue-tsc --noEmit + vite build
bun run test:web    # unit tests for web_client.html (tauri-app/crates/micyou-core/assets/web_client.html)
```

To test Web mode end-to-end, close the GUI and run `cargo run -p micyou-app -- cli serve --mode web --port 8443`.

### Desktop GUI, CLI, and TUI

```bash
cd tauri-app
bun run tauri dev                        # GUI development
bun run tauri build                      # release bundles (Inno Setup on Windows, .deb/.rpm/.AppImage on Linux, .dmg on macOS)
cargo test --workspace                   # Rust unit tests (run `cargo build -p micyou-plugin-fixture-native` first for native plugin tests)
cargo clippy --workspace --all-targets
cargo run -p micyou-app -- cli serve     # CLI server (run `-- cli --help` for all commands)
cargo run -p micyou-app -- tui           # TUI dashboard
```

The GUI, CLI, and TUI are launch modes of the same `micyou` executable and share the same server configuration and DSP settings.
### Versioning

`gradle.properties` (`project.version`, `project.version.code`) is the single source of truth. Sync desktop version files with:

```bash
cd tauri-app && bun run sync-version
```

## Internationalization (i18n)

Keep key sets and placeholders consistent across every locale file on the platform you touch. Technical log/wire error strings stay in English.

### Android

- Files: `composeApp/src/main/res/values*/strings.xml` (`values/` and `values-en/` English base, `values-zh/`, `values-zh-rTW/`, `values-zh-rHK/`, plus easter-egg variants `values-zh-rHD/` and `values-ca/`).
- Registration: `AppLanguage` in `composeApp/src/main/kotlin/com/lanrhyme/micyou/util/Localization.kt`.

### Desktop

- Files: `tauri-app/src/shared/locales/*.json` (`en`, `zh`, `zh-tw`, `zh-hk`, plus easter-egg variants `zh-ss`, `cat`, `lzh`).
- Registration: `APP_LANGUAGES` and dynamic locale loaders in `tauri-app/src/i18n.ts`.

## Submitting Changes

Use [Conventional Commits](https://www.conventionalcommits.org/) for commit messages and PR titles (e.g., `feat(i18n): add fr localization`, `fix: handle audio focus loss`).

Before opening a PR, verify:

- Locale key parity for any edited platform
- `./gradlew :composeApp:testDebugUnitTest :composeApp:assembleDebug` (and `-Pmicyou.androidCompat=api21` when touching Android build/UI kit)
- `cd tauri-app && bun run build && cargo test --workspace && cargo clippy --workspace --all-targets`

By contributing, you agree that your contributions are licensed under the [GNU General Public License v3.0 with MicYou Plugin Exception](./LICENSE) and that you follow the [Code of Conduct](./CODE_OF_CONDUCT.md).
