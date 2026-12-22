# Flowstrap Mobile（Android）

Flowstrap Mobile 是 Flowstrap 启动器的原生 Android 客户端，使用 Jetpack Compose、Material 3 Expressive（M3E）和 MaterialKolor 莫奈动态取色，支持国际版 Roblox（`com.roblox.client`）与 VNG（`com.roblox.client.vnggames`）。

> **仓库边界**：本目录是移动端工程。实现、构建和测试只应在 `D:\Code\flowstrap-ui\mobile` 内进行，不要把移动端逻辑写入桌面端 `src/` 或 `src-tauri/`。

## 当前状态

- `AppContainer` 已绑定 `RealFlowstrapBridge`，不再使用 `MockFlowstrapBridge`。
- 7 个 Bridge 已有 Android 真实实现，UI 仍然只通过 `FlowstrapViewModel -> Bridges.kt` 访问底层。
- 已在 MuMu 模拟器（Android 15 / API 35）验证应用启动、ADB Helper 连接/停止、FastFlags JSON SAF 导出/导入以及完整配置备份导出/导入。
- MuMu 当前没有官方 Roblox Global/VNG 客户端，因此无法在该设备上证明真实进入 Roblox 体验、客户端读取 `ClientAppSettings.json` 或 Root Mod 覆盖结果。

## 功能与实现

### UI

- M3E 莫奈主题：时段色盘、壁纸/固定色、深浅色、对比度和 Expressive 动效。
- 自适应外壳：紧凑屏使用 `NavigationBar`，宽屏使用 `NavigationRail`，保留分组圆角列表、KPI 磁贴和悬浮操作坞。
- 页面：概览、引擎、FastFlags、Mods/字体、外观/更新和首次引导。
- 真实异步操作通过 `FlowstrapViewModel` 暴露 busy、错误和 Snackbar 状态；Composable 不直接调用系统 API。

### 真实数据层

实现位于 `app/src/main/java/com/flowstrap/mobile/data/real/`：

- `RealFlowstrapBridge.kt`：组装真实实现。
- `AndroidTargets.kt`：PackageManager 检测包名、版本号、long versionCode、APK ABI；普通启动、`roblox://experiences/start?placeId=` 深链和启动日志。
- `AndroidHelper.kt`：NONE / SHIZUKU / ADB_HELPER / ROOT 权限状态；Shizuku UserService、受限 ADB Helper 和 `su` 探测。
- `AndroidFlags.kt`、`SettingsService.kt`：Engine + 活跃 FlagProfile 合并、Allowlist/大小校验、`ClientAppSettings.json` 写入与回读校验、60Hz 属性切换。
- `AndroidMods.kt`、`ModArchive.kt`、`Marketplace.kt`、`RootAssets.kt`：社区清单、本地 ZIP/7z 导入、ZipSlip 防护、字体/音效/光标管理、Root 备份/应用/还原。
- `Preferences.kt`：当前使用受 Mutex 保护的 `SharedPreferences` 持久化主题、首次引导、目标客户端、最近游玩、引擎/Flags、更新频道和 Mod 配置。
- `Documents.kt`、`DocumentPickers.kt`：Android SAF JSON 读写。导出会读回并逐字节校验，兼容 MuMu Android 15 Downloads Provider。
- `AndroidUpdates.kt`、`GitHub.kt`：GitHub Daily / Alpha / Stable 检查、ABI/universal APK 选择、SHA-256、包名/签名/版本检查、缓存后唤起系统安装器。

### 权限层

| 模式 | 能力 | 说明 |
|---|---|---|
| `NONE` | 基础检测、启动、配置本地编辑、社区/本地资源管理 | 不写 Roblox 私有目录 |
| `SHIZUKU` | 同步 `ClientAppSettings.json` 和限帧属性 | 需要 Shizuku 已运行并授权；使用固定 Binder UserService 操作 |
| `ADB_HELPER` | 同步设置文件和限帧属性 | 需要用户从 ADB shell 启动本次安装对应的 Helper；不是任意 Shell，也不开放网络端口 |
| `ROOT` | 设置同步和 Roblox 资源覆盖/还原 | 通过 `su` 检测 UID 0，并识别 Magisk / KernelSU / APatch（若输出可识别） |

ADB Helper 使用 `ContentProvider + ParcelFileDescriptor` 双管道，避免 shell UID 连接应用 Unix socket 被 Android SELinux 拒绝。管道只支持 ping、stop 和固定的 settings sync，不接受任意命令、路径或文档内容。

## 目录结构

```text
mobile/
├── app/src/main/java/com/flowstrap/mobile/
│   ├── MainActivity.kt                 # 初始化 RealFlowstrapBridge、接收分享链接
│   ├── di/AppContainer.kt              # 唯一依赖注入入口
│   ├── domain/model/Models.kt          # 领域模型
│   ├── domain/bridge/Bridges.kt        # 7 个 Bridge 契约
│   ├── data/mock/                      # 保留的内存演示实现
│   ├── data/real/                      # Android 真实实现
│   └── ui/                             # Compose/M3E UI 与 ViewModel
├── app/src/main/aidl/.../ISettingsHelper.aidl
├── app/src/test/java/com/flowstrap/mobile/
│   ├── TimePaletteTest.kt
│   ├── FlowstrapViewModelTest.kt
│   └── RealLogicTest.kt
├── build/ref/device.ps1                # MuMu ADB 设备脚本
└── HANDOFF.md                          # 真实后端接入与验证说明
```

## 构建与单元测试

项目 `compileSdk = 36`、`minSdk = 24`、Java/Kotlin 编译目标为 17；本机已使用 JDK 21 验证。Windows PowerShell 中显式设置 Gradle 和 Android SDK 路径：

```powershell
cd D:\Code\flowstrap-ui\mobile
$env:GRADLE_USER_HOME = 'D:\Android\.gradle'
$env:ANDROID_HOME = 'D:\Android\sdk'
$env:GRADLE_OPTS = '-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'

.\gradlew.bat testDebugUnitTest assembleDebug
```

APK 输出：

```text
D:\Code\flowstrap-ui\mobile\app\build\outputs\apk\debug\app-debug.apk
```

`RealLogicTest` 覆盖更新频道/版本比较、ABI/universal APK 选择、缺失 SHA-256 拒绝、ZIP 解压和 ZipSlip 拒绝；其余单测覆盖 UI 状态、引擎预设、Flags、脏状态和主题色盘。

## MuMu 模拟器验证

当前验证设备固定为 `127.0.0.1:16384`。不要向平板 `192.168.31.7:5555` 发送命令。所有命令都先加载设备脚本：

```powershell
cd D:\Code\flowstrap-ui\mobile
. .\build\ref\device.ps1
& $adb -s $serial get-state
& $adb -s $serial shell getprop ro.build.version.sdk
& $adb -s $serial install -r app\build\outputs\apk\debug\app-debug.apk
startapp
```

`device.ps1` 中的 `$serial`、`$adb`、`startapp`、`viewapp`、`runhelper`、`currentapp` 和 `reloadapp` 只面向 MuMu。验证 ADB Helper 时：

```powershell
. .\build\ref\device.ps1
reloadapp
runhelper
# 回到应用的“特权助手”页面，点击“验证 ADB Helper”
```

然后应看到“已验证 ADB 助手（Shell UID 2000）”；点击停止后应能断开且不改变长期系统授权。

## SAF 与备份边界

- FastFlags JSON 和完整配置备份都通过系统文件选择器处理，默认可定位到 `Download`。
- 完整 JSON 备份包含 schema、Engine、Flags、主题、目标客户端、最近游玩和更新频道等本地配置。
- 完整备份**不包含** Mod 压缩包、字体、音效、光标等二进制资源，也不会写入 Roblox 或更改权限。恢复后这些资源需要单独导入，特权设置需要重新同步。
- 所有导入内容都经过大小限制、UTF-8/结构校验；Mod 压缩包会拒绝路径穿越。

## 更新渠道与限制

`AppUpdateChannel` 支持 Daily、Alpha、Stable。仓库默认由 `BuildConfig.UPDATE_REPO` 指向 `Flowstrap/Flowstrap`，也可以在构建时设置：

```powershell
.\gradlew.bat assembleDebug -PflowstrapRepo=owner/repository
```

更新包只有在 HTTPS GitHub 来源、下载完整、SHA-256 匹配、APK 包名/签名/版本通过校验后才会进入缓存或系统安装器。未知来源安装未开启时，已校验的 APK 会保留，授权后再次点击不重复下载。当前 GitHub 仓库没有可供本应用安装的 Android Release 时，更新页显示失败是预期的安全拒绝路径，不应把它当作已完成的在线升级。

## 已知限制

1. MuMu 当前未安装可信官方 Roblox Global/VNG，无法在本机验证真实入游戏、客户端读取 Flags 或 Root Mod 生效。
2. MuMu 虽可能存在 KernelSU 管理器包，但没有可用的 UID 0 授权时，应用仍会拒绝 Root 模式；不能仅凭包名宣称已 Root。
3. Android 版本、ROM SELinux 策略和 Roblox 客户端更新可能改变私有目录路径或限帧属性行为，所有特权写入都必须以回读校验为准。
4. 更新 APK 的签名必须与当前应用安装签名一致；重签的 Roblox/APK 或不受信任来源不会被安装逻辑绕过。
