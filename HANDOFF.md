# Flowstrap Mobile — 真实 Android 后端交接文档

## 1. 当前实现状态

`mobile/` 已从“仅 UI + Mock”切换为真实 Android 数据层。`MainActivity.onCreate()` 调用 `AppContainer.initialize(applicationContext)`，`AppContainer` 只在首次初始化时绑定 `RealFlowstrapBridge`；Compose UI 仍通过 `FlowstrapViewModel` 和 `domain/bridge/Bridges.kt` 保持单向数据流。

真实实现全部位于：

```text
app/src/main/java/com/flowstrap/mobile/data/real/
```

没有引入 Rust/JNI 依赖。特权设置同步使用 Kotlin + AIDL/Shizuku UserService，以及一个受限的 ADB ContentProvider 管道；这样先把 Android 系统交互、校验和回读打通，后续如需引入 Rust 可在该层替换实现，不应把系统调用塞进 Composable。

## 2. 七个 Bridge 的实际映射

### 2.1 `RobloxTargetBridge`

实现：`AndroidTargets.kt`

- 使用 `PackageManager` 查询 `com.roblox.client` 和 `com.roblox.client.vnggames`。
- 返回安装状态、`versionName`、long version code 和 ABI。ABI 优先读取 `nativeLibraryDir`，必要时扫描 APK 内 `lib/<abi>/`。
- 普通启动使用目标包的 launcher intent；深链使用 `roblox://experiences/start?placeId=<id>` 并固定 `setPackage(selectedTarget.packageName)`。
- Place ID 既可直接传数字，也可传 Roblox 体验链接；无效值不会启动。
- 每次检查、启动、失败和成功都会写入最多 100 条 `launchLogs`；最近体验和置顶状态写入 `Preferences`。
- MuMu 当前没有 Global/VNG，因此只能验证“未安装”负向分支，不能宣称已进入体验。

### 2.2 `HelperBridge`

实现：`AndroidHelper.kt`、`SettingsService.kt`、`AdbSettingsService.kt`、`ISettingsHelper.aidl`

权限状态按以下顺序表示：

- `NONE`：无特权助手，只提供本地编辑和普通启动。
- `SHIZUKU`：检测 Shizuku 包、Binder、授权状态；授权后绑定 `SettingsUserService`。服务只暴露 `uid()` 和固定的 `sync()`，不会提供任意 shell。
- `ADB_HELPER`：用户在 ADB shell 启动 `AdbSettingsService`。应用通过 `ContentProvider + ParcelFileDescriptor` 建立 requests/responses 两条管道，固定支持 ping、stop、settings sync。
- `ROOT`：显式执行 `id -u; su -v`，必须真实返回 UID 0；根据 `su -v` 输出识别 Magisk、KernelSU 或 APatch。管理器包存在不等于 Root 已授权。

ADB Helper 的启动命令由 `HelperStatus.adbStartCommand` 生成，包含当前安装 APK 路径和应用 UID。`build/ref/device.ps1` 的 `runhelper` 只是 MuMu 测试辅助函数，不是应用能力本身。

### 2.3 `FlagRepository`

实现：`AndroidFlags.kt`、`SettingsService.kt`。

- Engine 选项与当前 `FlagProfile` 在内存中合并，再经过 `ClientSettings` 的 Allowlist、值类型、大小和 JSON 校验。
- 特权同步写入并回读校验：
  - 临时副本：`/data/local/tmp/ClientAppSettings.json`
  - Roblox 目标文件：`.../files/ClientSettings/ClientAppSettings.json`
- Root 使用 `/data/user/<user>/<package>`；Shell UID 使用 `/storage/emulated/<user>/Android/data/<package>`，不会把 Shell UID 误报成可访问 `/data/user`。
- 同步过程中使用临时文件、`cmp`、权限检查、符号链接拒绝和目标包校验，避免把任意路径或任意 shell 交给助手。
- `unlockAndroid60HzCap` 变化时，固定执行 `setprop debug.graphics.game_default_frame_rate.disabled 1/0`，并回读属性；如果系统拒绝，操作失败而不是静默成功。
- 没有 Helper/Root 时仍可编辑、导入、导出本地 JSON，但保存到 Roblox 客户端会返回权限错误。

### 2.4 `ModRepository`

实现：`AndroidMods.kt`、`ModArchive.kt`、`Marketplace.kt`、`PresetAssets.kt`、`RootAssets.kt`。

- 社区清单和资源从受限的 GitHub HTTPS 来源获取，限制响应大小并校验长度/摘要。
- 本地 `.zip` / `.7z` 在应用私有目录中解压；拒绝绝对路径、`..` 路径和超出大小限制的归档。
- `.ttf` / `.otf` 字体、音效预设和光标样式可在无 Root 时本地管理。
- 应用/还原 Roblox 文件前要求 `PrivilegeMode.ROOT`，会先保存原始文件状态，应用启用的 Mod/字体/预设，再支持一键还原。
- SAF 导入使用 `DocumentBridge` 先复制到缓存并在操作结束删除临时文件。

### 2.5 `ThemePreferencesStore`

实现：`Preferences.kt`。

当前不是 DataStore，而是受 `Mutex` 保护的 `SharedPreferences` 单 JSON 记录，包含：

- 莫奈取色模式、固定色、深浅色、风格、对比度、Expressive 动效；
- 首次引导完成状态；
- 目标客户端和最近游玩/置顶记录；
- Engine、Flags、活跃 profile；
- Mod/字体/音效/光标状态；
- 更新频道和已缓存更新信息。

每次写入都会限制总大小并同步 `StateFlow` 观察者，重启应用后可以恢复 UI 状态。

### 2.6 `AppUpdateBridge`

实现：`AndroidUpdates.kt`、`GitHub.kt`。

- 通过 GitHub Releases/Actions 元数据读取 Daily、Alpha、Stable 频道。
- 按当前 ABI 选择匹配 APK，找不到时使用 universal；不接受 `.part` 直接交给 PackageManager。
- 下载后验证文件完整性、SHA-256、APK 包名、签名和版本，再按摘要命名缓存。
- 未开启“允许安装未知来源”时转到系统设置并保留已经校验的缓存，授权后可以直接再次安装。
- 下载地址限制为受信任的 GitHub HTTPS 主机和有限的重定向次数，不带账号、Cookie 或 bearer token。
- 当前仓库没有可安装的 Android Release 时，只能验证“无更新/失败/拒绝”分支，不能声称完成在线升级。

### 2.7 `ConfigBackupBridge` 与 `DocumentBridge`

实现：`Preferences.kt`、`Documents.kt`、`ui/DocumentPickers.kt`。

- `ConfigBackupBridge` 导出/导入完整本地 JSON，包含 schema、Engine、Flags、主题、目标客户端、最近体验和更新频道。
- `DocumentBridge` 负责 SAF `content://` URI 的读写；导出尝试 `w`/`wt` 模式，并重新读取文件逐字节验证，兼容 MuMu Android 15 Downloads Provider。
- 完整备份恢复不会写入 Roblox、不会改变权限，也不包含 Mod/字体/音效/光标二进制；恢复后需要单独导入资源并重新同步特权设置。

## 3. Manifest 与安全边界

`AndroidManifest.xml` 已声明 Roblox、Shizuku、Magisk、KernelSU 和 APatch 的 `<queries>`，并注册：

- `rikka.shizuku.ShizukuProvider`；
- 受 `android.permission.DUMP` 保护的 `AdbPipeProvider`；
- 更新 APK 用的非导出 `FileProvider`。

底层命令只由应用内部拼接固定目标包名、固定路径和固定属性名；不会把 UI 输入当 shell 代码执行。ADB Helper 不监听 TCP 端口，不保存 token，不接收任意命令。

## 4. 构建、测试与 MuMu 验证

```powershell
cd D:\Code\flowstrap-ui\mobile
$env:GRADLE_USER_HOME = 'D:\Android\.gradle'
$env:ANDROID_HOME = 'D:\Android\sdk'
$env:GRADLE_OPTS = '-Dhttps.proxyHost=127.0.0.1 -Dhttps.proxyPort=7890 -Dhttp.proxyHost=127.0.0.1 -Dhttp.proxyPort=7890'
.\gradlew.bat testDebugUnitTest assembleDebug
```

当前 MuMu 设备固定为 `127.0.0.1:16384`，禁止使用平板 `192.168.31.7:5555`：

```powershell
. .\build\ref\device.ps1
& $adb -s $serial get-state
& $adb -s $serial install -r app\build\outputs\apk\debug\app-debug.apk
startapp
runhelper
```

关键已验证流程：

1. 应用安装、启动和真实 `RealFlowstrapBridge` 初始化；
2. ADB Helper 显示“已验证 ADB 助手（Shell UID 2000）”、可停止；
3. FastFlags JSON 在 MuMu `Download` 中导出 41 字节文件，清空草稿后重新导入；
4. `Flowstrap-backup.json` 导出约 1.4 KiB，重新从 SAF 选择并确认“恢复”后显示“已恢复本地配置；Mod 和字体文件需单独导入，特权设置需重新同步”；
5. Roblox/VNG 未安装时显示对应负向状态和错误提示。

## 5. 后续接入真实 Roblox 的检查清单

在有官方 Roblox Global/VNG 的测试设备上，仍需单独确认：

1. PackageManager 返回的版本/ABI 与客户端实际安装一致；
2. 普通启动和 Place ID 深链都进入目标客户端；
3. NONE、Shizuku、ADB Helper、Root 四种状态下的权限提示正确；
4. 同步后从目标文件回读 JSON，并在 Roblox 客户端日志/行为中确认 Flags 被读取；
5. Root Mod 应用前后保存原始文件、验证启用资源和一键还原；
6. Android 具体 ROM 是否允许 `debug.graphics.game_default_frame_rate.disabled` 生效。

不能用 MuMu 的“未安装 Roblox”状态替代以上验证，也不能把重签 APK 当作官方客户端测试样本。
