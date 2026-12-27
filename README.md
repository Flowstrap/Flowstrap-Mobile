<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/hero-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/hero-light.svg" />
    <img src="docs/assets/readme/hero-dark.svg" width="100%" alt="Flowstrap Mobile Android 端 Roblox 启动器" />
  </picture>

  <p>
    <a href="https://flowstrap.app/mobile/">官方网站</a> ·
    <a href="https://github.com/Flowstrap/Flowstrap">桌面端仓库</a> ·
    <a href="https://github.com/Flowstrap/Flowstrap-Mobile/releases">下载安装包</a> ·
    <a href="https://qm.qq.com/q/bBTqDm2XL2">官方 QQ 群</a> ·
    <a href="https://github.com/Flowstrap/Flowstrap-Mobile/discussions">社区讨论</a> ·
    <a href="https://github.com/Flowstrap/Flowstrap-Mobile/issues">问题反馈</a>
  </p>
</div>

> [!NOTE]
> Flowstrap Mobile 是由 Flowstrap 社区开发的开源 Android Roblox 启动器，采用 Jetpack Compose 与 Material 3 Expressive 设计。项目随缘更新，不保证稳定，大部分功能可能长期处于实验性状态。
>
> 有想要的新功能可以去 [Discussions](https://github.com/Flowstrap/Flowstrap-Mobile/discussions) 或 [官方 QQ 群](https://qm.qq.com/q/bBTqDm2XL2) 聊聊，也欢迎直接提 [Issue](https://github.com/Flowstrap/Flowstrap-Mobile/issues) 或 [PR](https://github.com/Flowstrap/Flowstrap-Mobile/pulls)。

<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/features-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/features-light.svg" />
    <img src="docs/assets/readme/features-dark.svg" width="100%" alt="Flowstrap Mobile 核心功能" />
  </picture>
</div>

<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/permissions-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/permissions-light.svg" />
    <img src="docs/assets/readme/permissions-dark.svg" width="100%" alt="Flowstrap Mobile 权限模式与能力范围" />
  </picture>
</div>

<div align="center">
  <picture>
    <source media="(prefers-color-scheme: dark)" srcset="docs/assets/readme/release-dark.svg" />
    <source media="(prefers-color-scheme: light)" srcset="docs/assets/readme/release-light.svg" />
    <img src="docs/assets/readme/release-dark.svg" width="100%" alt="Flowstrap Mobile 版本与更新频道" />
  </picture>
</div>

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
