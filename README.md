<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/brand/flowstrap-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="docs/brand/flowstrap-light.svg" />
    <img src="docs/brand/flowstrap-dark.svg" alt="Flowstrap Logo" width="104" height="104" />
  </picture>

  <h1>Flowstrap Mobile</h1>

  <p>Android 下的 Material 3 Expressive 风格 Roblox 启动器 · Jetpack Compose</p>

  <p>
    <img src="https://img.shields.io/badge/Platform-Android%207.0%2B-00687b?style=for-the-badge&logo=android&logoColor=white" alt="Android 7.0+" />
    <img src="https://img.shields.io/badge/Compose-Jetpack%20Compose-5cd5ee?style=for-the-badge&logo=jetpackcompose&logoColor=003640" alt="Jetpack Compose" />
    <img src="https://img.shields.io/badge/Kotlin-2.x-004e5d?style=for-the-badge&logo=kotlin&logoColor=b5ebff" alt="Kotlin" />
    <img src="https://img.shields.io/badge/UI-Material%203%20Expressive-25b8d9?style=for-the-badge&logo=materialdesign&logoColor=003640" alt="M3E" />
  </p>

  <p>
    <a href="https://github.com/Flowstrap/Flowstrap">桌面端仓库</a> ·
    <a href="https://github.com/Flowstrap/Flowstrap-Mobile/releases">下载安装包</a> ·
    <a href="https://github.com/Flowstrap/Flowstrap-Mobile/issues">问题反馈</a>
  </p>
</div>

---

> [!NOTE]
> 这个启动器纯属个人审美的产物，当初做它只是想要一款 Material 3 Expressive 风格的 Android 端 Roblox 启动器。随缘更新，不保证稳定，大部分功能可能长期都处于实验性状态。
>
> 有想要的新功能可以去 [Discussions](https://github.com/Flowstrap/Flowstrap-Mobile/discussions) 聊聊（看到合适的会收进来），也欢迎直接提 [Issue](https://github.com/Flowstrap/Flowstrap-Mobile/issues) 或 [PR](https://github.com/Flowstrap/Flowstrap-Mobile/pulls)。

## 主要功能

- **启动与客户端**：支持 Roblox 国际版与 VNG 越南服检测和切换、Place ID / 链接直连以及最近游玩收藏。
- **引擎与 FastFlags**：内置性能预设、帧率上限调节与 Android 60Hz 限帧解锁；支持多套 FastFlags 方案、Allowlist 标注及 JSON 导入导出。
- **Mods 与字体（Root）**：可浏览并下载社区资源包，支持本地 `.zip` / `.7z` 导入、自定义游戏字体、音效与光标覆盖及一键还原。
- **游戏悬浮叠加层**：进入 Roblox 时自动显示状态胶囊（真实帧率、游戏延迟、温度与时钟），支持顶部灵动岛提示、防误触穿透（支持 HyperOS 超级岛与通知栏解锁）、快捷开关磁贴与快捷控制面板。
- **好友通知监测（Root）**：仅在内存中读取当前登录会话并监测官方好友请求，支持自动同意或手动同意（通知栏、超级岛和叠加层内直接处理），不保存或记录凭据。
- **莫奈外观与更新**：支持壁纸取色、时段配色、自定义主色与对比度调节，内置 Daily / Alpha / Stable 更新检查与完整配置 JSON 备份。

## 权限说明

| 模式 | 可用能力 |
| :--- | :--- |
| 基础模式 | 客户端检测、启动与直连、本地配置编辑、Mods 下载管理、基础悬浮窗 |
| Shizuku / ADB 助手 | 同步 `ClientAppSettings.json`、解除系统 60Hz 限帧 |
| Root（Magisk / KernelSU / APatch） | 全部功能，含真实 FPS / 游戏延迟读取、Mods 与字体应用、好友请求实时监测 |

## 本地构建

需要 JDK 17+ 与 Android SDK（`compileSdk = 36`、`minSdk = 24`），在仓库根目录执行：

```bash
./gradlew testDebugUnitTest   # 运行单元测试
./gradlew assembleDebug       # 构建调试版 APK
./gradlew assembleRelease     # 构建发布版 APK
```

构建产物位于 `app/build/outputs/apk/`。

## 许可

- 本项目主体遵循 **GNU GPL v3.0** 协议（[LICENSE](LICENSE)）。
