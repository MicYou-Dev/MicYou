# MicYou 插件系统

MicYou 插件系统允许第三方为桌面端与（规划中的）安卓端扩展能力：实时 DSP 节点、工具逻辑、UI 面板与跨端同步桥。

| 文档 | 说明 |
| --- | --- |
| [总览](overview.md) | 架构、双运行时、DSP 集成与跨端同步模型 |
| [开发指南](development-guide.md) | 编写 Native / WASM 插件、Manifest、Host API、实时安全规范 |
| [用户指南](user-guide.md) | 安装卸载、GUI 管理、配置与跨端同步使用 |
| [API 参考](api-reference.md) | Host API、Plugin API、消息协议、错误码与权限清单 |
| [架构与扩展](architecture-extensibility.md) | 安卓端扩展计划、版本兼容、安全模型 |
| [市场与许可规范](marketplace-policy.md) | 插件许可证例外条款、市场准入要求与安全审核规范 |

## 示例插件

| 示例 | 运行时 | 类型 | 位置 |
| --- | --- | --- | --- |
| native-soundpad | Native (cdylib) | 音效板：按钮面板 + 专属设置页 + 快捷键 + 音频播放 + 插件自主开窗 | `plugins/examples/native-soundpad/` |
| wasm-voicechanger | WASM | 变声器（实时 DSP in wasmi）：专属设置页 + 配置热更新 | `plugins/examples/wasm-voicechanger/` |
| wasm-audioinspector | WASM | 音频状态监视器（interval 采样 + 面板实时显示） | `plugins/examples/wasm-audioinspector/` |

完整 Host API、Plugin API、能力权限与错误码定义见 [API 参考](api-reference.md)。

## 安装与更新

- 导入 `.zip` 前展示权限预览（能力清单、作者、许可），确认后安装
- manifest 声明 `updateUrl` 后支持 semver 更新检查与一键更新
- 桌面端启动时在后台自动检查一次插件更新，结果缓存至「设置 → 插件」
- 扫描/导入会校验 `apiVersion`（支持 `1..=2`）与 `minHostVersion`
- 声明 `configSchema` 后宿主自动生成配置表单
- 插件生命周期与 GUI 解耦，CLI 与 TUI 服务端同样自动加载已启用插件

## CLI 工具

```bash
micyou cli plugin list                                                                 # 列出已安装插件及状态
micyou cli plugin enable <id> / disable <id>                                           # 启用或禁用插件
micyou cli plugin create dev.micyou.myplugin --kind utility --capabilities config.read # 生成 Rust WASM 骨架（--lang wat 可选）
micyou cli plugin create dev.micyou.mynative --runtime native --kind dsp               # 生成 Native 骨架
micyou cli plugin validate ./myplugin [--json]                                         # 校验清单与入口产物
micyou cli plugin install ./myplugin                                                   # 部署到插件目录
micyou cli plugin dev ./myplugin                                                       # 监听变更自动重装
micyou cli plugin package ./myplugin -o out.zip                                        # 打包分发 zip
micyou cli plugin bump ./myplugin [version]                                            # 递增版本号
```

## 代码结构

```text
tauri-app/crates/micyou-plugin/            # 插件框架核心（清单校验、双运行时、消息总线、DSP 集成）
├── src/manifest.rs                        # 清单模型与结构校验
├── src/plugin.rs                          # 插件统一接口抽象
├── src/native.rs                          # Native 动态库加载器（libloading + C ABI）
├── src/wasm.rs                            # WASM 沙箱运行时（wasmi）
├── src/abi.rs                             # C ABI 宿主接口桥接
├── src/dsp.rs                             # DSP 节点注册与音频链调用
├── src/bus.rs                             # 插件消息总线（Pub/Sub 与 RPC）
├── src/sync.rs                            # 跨端线协议编解码
├── include/micyou_plugin_abi.h            # Native C ABI 接口头文件
├── fixtures/                              # 测试用夹具产物
└── tests/                                 # 单元与集成测试
tauri-app/crates/micyou-core/src/plugins/  # 服务端宿主实现（PluginHost / API 桥接 / 持久化）
tauri-app/src-tauri/src/commands/plugins.rs# GUI Tauri 命令转接
tauri-app/src/features/plugins/            # 桌面端管理界面（Vue 3）
plugins/examples/                          # 官方示例插件源码
docs/plugins/                              # 插件系统文档
```
