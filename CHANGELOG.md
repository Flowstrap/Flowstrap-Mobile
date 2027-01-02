# Changelog

## [0.1.5](https://github.com/Flowstrap/Flowstrap-Mobile/compare/v0.1.4...v0.1.5) (2027-01-02)


### 新功能

* **download:** prioritize dl.flowstrap.app Vercel CDN proxy for Flowstrap and marketplace assets ([a48660c](https://github.com/Flowstrap/Flowstrap-Mobile/commit/a48660c73f6048684c587c98fe0c0503360732c2))
* **engine:** add Shizuku resolution scaling presets, custom scale, and DPI toggle ([54499e3](https://github.com/Flowstrap/Flowstrap-Mobile/commit/54499e3f8263a02f0e07b27756d45058b7e6d329))
* **i18n:** migrate app copy to Android string resources with English locale and switcher ([d6ce51d](https://github.com/Flowstrap/Flowstrap-Mobile/commit/d6ce51d822e70b759da55b898e85c3d22cb922d4))
* **i18n:** use exposed dropdown menu for language picker ([8b571e8](https://github.com/Flowstrap/Flowstrap-Mobile/commit/8b571e89d7275d3df906355dc1a70f06f25e9fd0))
* **mods:** add coexistence APK repacking with isolated package name ([d32afb1](https://github.com/Flowstrap/Flowstrap-Mobile/commit/d32afb1b8b30e64b469430cc545c4632eff590f4))
* **network:** route Daily artifacts and preset fonts through Flowstrap CDN first ([0169948](https://github.com/Flowstrap/Flowstrap-Mobile/commit/01699487d369c0f7777aea3a995e0ce131b8f796))
* **release:** generate and embed light/dark channel update banners in Android releases ([2ad24cc](https://github.com/Flowstrap/Flowstrap-Mobile/commit/2ad24cc081b31e4ce2325a459bf43527e5fabfa7))
* **update:** add Global Roblox client update checker and installer via Yatmt/CRD-APK ([e7aeecb](https://github.com/Flowstrap/Flowstrap-Mobile/commit/e7aeecba27cd94cb95fa11ee4e4077ab2458de90))


### 问题修复

* **fps:** add RedMagic/Nubia refresh guard, auto-restore, and focus mode re-apply ([0725a41](https://github.com/Flowstrap/Flowstrap-Mobile/commit/0725a41620c05670f01457484dbbc4418ccb7e8d))
* **fps:** avoid false ok early-exit on Nubia and preserve game downscale ([b0b08af](https://github.com/Flowstrap/Flowstrap-Mobile/commit/b0b08af8056ecfbcf4d6c49b71d7857f59142eae))
* **hyperos:** enforce 144Hz override and game FPS mode on foreground coexistence package ([a340d19](https://github.com/Flowstrap/Flowstrap-Mobile/commit/a340d198e6dbd0a6825ea2cc8be22a5374f59484))
* **overlay:** sample BLAST frame counter delta and auto-track foreground Roblox ([260e10b](https://github.com/Flowstrap/Flowstrap-Mobile/commit/260e10b053fabcc9a2200ddf6b84ec1138849f2f))
* **overlay:** sample real game FPS via Shizuku/ADB/Root and add Roblox perf stats toggle ([38390de](https://github.com/Flowstrap/Flowstrap-Mobile/commit/38390decb7c433d26d4ae4bfef56c1f7249afa9d))

## [0.1.4](https://github.com/Flowstrap/Flowstrap-Mobile/compare/v0.1.3...v0.1.4) (2026-12-29)


### 新功能

* **about:** 鸣谢名单支持展示发电支持者的 Roblox 虚拟形象头像与用户名 ([2aec956](https://github.com/Flowstrap/Flowstrap-Mobile/commit/2aec956e4c29da4be5ccc9251aa2849369eeaa58))
* **diagnostics:** add FPS and display refresh rate diagnostic monitor and report export ([2ae7878](https://github.com/Flowstrap/Flowstrap-Mobile/commit/2ae7878b0bcfd6fc9eec6ba8742adc42ffca21d0))
* **originos:** add foreground-only vivo RMS private-FPS voting and fix diagnostic truncation ([9e03f75](https://github.com/Flowstrap/Flowstrap-Mobile/commit/9e03f7582cabd8530648309894d00b1fa86b9e9f))


### 问题修复

* **fps:** track baked repack FPS cap and clarify panel/OriginOS/Allowlist limits ([c69330b](https://github.com/Flowstrap/Flowstrap-Mobile/commit/c69330b72f7679def770d7f7ca86bcd1e40e0060))

## [0.1.3](https://github.com/Flowstrap/Flowstrap-Mobile/compare/v0.1.2...v0.1.3) (2026-12-27)


### 新功能

* **about:** 替换为 GitHub/爱发电/QQ 原生平台矢量图标并优化平板双栏平衡 ([8ae26a2](https://github.com/Flowstrap/Flowstrap-Mobile/commit/8ae26a2aac99e37d8bab5c07b9a71c2b8c46ec71))
* **about:** 重构移动端关于与鸣谢页，接入官网/GitHub/爱发电/QQ 群并统一改为 Flowstrap 社区署名 ([a43a95a](https://github.com/Flowstrap/Flowstrap-Mobile/commit/a43a95a694ab9bd54dedc0bd8b1eceb702707065))
* add About, launcher updates and Afdian credits to Android ([4ae3116](https://github.com/Flowstrap/Flowstrap-Mobile/commit/4ae3116d46095390379b156bea297e9c9eac6a5e))
* **overlay:** support non-root Shizuku/ADB and accessibility screenshot with guide ([339f54d](https://github.com/Flowstrap/Flowstrap-Mobile/commit/339f54d088f429fc41da634bdc330b975133541c))
* **ui:** add responsive horizontal and two-column tablet layouts ([0da733e](https://github.com/Flowstrap/Flowstrap-Mobile/commit/0da733edc61297a52b0c96c97421c25bb68a30a2))


### 问题修复

* unify Daily/Release versionCode and improve recent experiences ([da7af3d](https://github.com/Flowstrap/Flowstrap-Mobile/commit/da7af3d0403120ef8842f2e6d6176b56a400b6e5))

## [0.1.2](https://github.com/Flowstrap/Flowstrap-Mobile/compare/v0.1.1...v0.1.2) (2026-12-26)


### 问题修复

* auto-reconnect Shizuku and keep HyperOS 144Hz active across launches ([87d16e0](https://github.com/Flowstrap/Flowstrap-Mobile/commit/87d16e0c413699ade60b4da8a32c8c73daeb2ae4))

## [0.1.1](https://github.com/Flowstrap/Flowstrap-Mobile/compare/v0.1.0...v0.1.1) (2026-12-26)


### 新功能

* **helper:** add GameCategoryHint (MIT RbxFPS), Open Shizuku button, and FpsCapProvider diagnostics ([57cc44f](https://github.com/Flowstrap/Flowstrap-Mobile/commit/57cc44f189a3ba00d46b457ee9077fe8a09df562))
* **installer:** auto-prefer InstallerX and InstallerX Revived on OEM ROMs ([cb53bac](https://github.com/Flowstrap/Flowstrap-Mobile/commit/cb53bac97e597ee689952014cc4e33171019e82e))
* **mobile:** 为游戏帧率上限新增无限制（9999）选项 ([d920e27](https://github.com/Flowstrap/Flowstrap-Mobile/commit/d920e27067449cb5ac5a13aa72166b0004b3aceb))
* **mods:** add non-root APK repacking, signing, export, and selectable uninstall flow ([c8543e7](https://github.com/Flowstrap/Flowstrap-Mobile/commit/c8543e75b31a4f412458d3a5d9b195a40bbefde9))
* **mods:** add opt-in experimental non-root FPS unlock via DEX/AXML repack with ban risk warning ([0b640f2](https://github.com/Flowstrap/Flowstrap-Mobile/commit/0b640f25b9c4bdc73bab366d66a839aa336bbd25))
* **ui:** add ban risk disclaimer and acknowledgment for non-root APK repacking ([c242e9d](https://github.com/Flowstrap/Flowstrap-Mobile/commit/c242e9ddebc163888a6942fc97392b400aaabcf8))
* **ui:** warn non-root Shizuku users that FPS changes do not take effect ([1e2ab1a](https://github.com/Flowstrap/Flowstrap-Mobile/commit/1e2ab1a81ba0531536b25949b60df54990c918de))


### 问题修复

* harden HyperOS Shizuku connect and refine Chinese UI copy ([1c19207](https://github.com/Flowstrap/Flowstrap-Mobile/commit/1c192075db556897ccdef5db0ca529b7e9785461))
* **helper:** support Root-Shizuku FramerateCap patching and honest Shell FPS sync ([caece55](https://github.com/Flowstrap/Flowstrap-Mobile/commit/caece557bc2645d564394a44bf1bfe0e277c82d1))
* **mobile:** 修复 ColorOS 17 灵感主题图标变方块问题并完善系统莫奈取色 ([99634f3](https://github.com/Flowstrap/Flowstrap-Mobile/commit/99634f3759627047d9000b82f92ecbd2899d2b1b))
* **mobile:** 解析并以 M3E 样式渲染更新说明 Markdown ([c5f57cd](https://github.com/Flowstrap/Flowstrap-Mobile/commit/c5f57cda773a860220a4a1ba638629cc97a1c712))
* sustain 120-144 FPS on HyperOS via display mode hook and refresh guard ([51af173](https://github.com/Flowstrap/Flowstrap-Mobile/commit/51af17329cc526defd621de2d320911529a94aac))


### 性能优化

* **mobile:** 为 Daily 更新接入 GH Proxy 节点、4 线程分段并发与缓存复用 ([4499504](https://github.com/Flowstrap/Flowstrap-Mobile/commit/44995041b84675106bd3c443ead4ebe55fb3ce5f))

## 0.1.0 (2026-12-25)


### 新功能

* **mobile:** add M3E floating game overlay HUD, Dynamic Island, and control panel ([36be1c5](https://github.com/Flowstrap/Flowstrap-Mobile/commit/36be1c56389c4ca688e31aa9f989acffe3060467))
* **mobile:** add Quick Settings tile, temporary hide, and one-tap reopen notification for overlay ([9538e75](https://github.com/Flowstrap/Flowstrap-Mobile/commit/9538e7517d2869d564e4393aa9137a969fef747f))
* **mobile:** add real BLAST/DRM FPS sampling and HyperOS Super Island unlock notification ([eefe950](https://github.com/Flowstrap/Flowstrap-Mobile/commit/eefe9504617711a783c4d8119300bec3aef9df26))
* **mobile:** add Root-only Roblox friend request monitor with auto/manual accept ([37e7de8](https://github.com/Flowstrap/Flowstrap-Mobile/commit/37e7de85d42148134d850e1f14a147123d556f35))
* **mods,theme:** 为 Mods/预设/更新接入国内镜像加速并修复自定义莫奈取色 ([1e38e40](https://github.com/Flowstrap/Flowstrap-Mobile/commit/1e38e40e0548154abb80d8438014c367cbf38092))
* **mods:** 为社区 Mod、字体与音效下载增加实时进度条与状态横幅 ([e94101b](https://github.com/Flowstrap/Flowstrap-Mobile/commit/e94101b4ae2b718d01cb14de1382d26c0511d202))
* **motion:** add Flowstrap mobile promo film ([88062ec](https://github.com/Flowstrap/Flowstrap-Mobile/commit/88062ecb52cb200ae689a3b5bbf9fa0d3719f63a))
* **motion:** rebuild mobile promo transitions ([0651ebf](https://github.com/Flowstrap/Flowstrap-Mobile/commit/0651ebf02e5b06d26c447455dfbddd7cc2ffd6ba))
* 初始化 Flowstrap Mobile（M3E UI、真实 Android 后端与 CI/Release 工作流） ([ca416c4](https://github.com/Flowstrap/Flowstrap-Mobile/commit/ca416c4c10f06c3b5ee1a797ac78de69384c2a25))


### 问题修复

* **ci:** 兼容含 CRLF/空白或 certutil 头尾的 ANDROID_KEYSTORE_BASE64 解码 ([32de446](https://github.com/Flowstrap/Flowstrap-Mobile/commit/32de446b3bee9662e1e67b3b1bd9bb905a5fa619))
* **ci:** 移除步骤 if 中不合法的 secrets 表达式，改为脚本内判断 ([b0c1a20](https://github.com/Flowstrap/Flowstrap-Mobile/commit/b0c1a20e863105c398291467fb0c67097a2e303c))
* **flags,engine:** 修复保存后「保存」按钮不消失，并实现引擎设置与 FastFlags 双向实时联动 ([2981ad8](https://github.com/Flowstrap/Flowstrap-Mobile/commit/2981ad862151fea082696fa8c872e48422cf27de))
* **flags,fps:** 按 Voidstrap 规范输出原生 JSON 类型、禁用 Android VSync、强制冷启动并验证 SELinux 可读性 ([c75b118](https://github.com/Flowstrap/Flowstrap-Mobile/commit/c75b1187b975c2640a07a1e5b5f4201f74d1de85))
* **fps:** 同步写入 GlobalBasicSettings_13.xml FramerateCap、exe/ClientSettings 与 Android 15 帧率解限 ([1021fc5](https://github.com/Flowstrap/Flowstrap-Mobile/commit/1021fc5873416f1bc1dbaa1a149938d866728671))
* **mobile:** auto-hide overlay outside Roblox, dark Monet HUD pill, and fix island overlap ([0546f31](https://github.com/Flowstrap/Flowstrap-Mobile/commit/0546f31f83570f5bce80148892323d490001ad01))
* **mobile:** pixel-center HUD pill, top-down Dynamic Island, and in-game Roblox UDMUX ping ([f0e0381](https://github.com/Flowstrap/Flowstrap-Mobile/commit/f0e03818d0239cef92e2ee9a03246a2d5d2972fe))
* **mobile:** reliably unlock overlay touch-through via notification permission, Home button, and reactive sync ([001a767](https://github.com/Flowstrap/Flowstrap-Mobile/commit/001a767ab11091ccb5f50838468e7f2ac3ecf4d2))
* **mobile:** use global mount namespace su -mm and patch signed FramerateCap XML ([659cce8](https://github.com/Flowstrap/Flowstrap-Mobile/commit/659cce8bbd56cd50539a6fd8c8272837ed3044c1))
* **mods:** 改为非破坏性 APK 资源补丁与 Root 全局命名空间 bind-mount，自动停止旧进程消除退出/打开死循环 ([dfa0b05](https://github.com/Flowstrap/Flowstrap-Mobile/commit/dfa0b05551227c4caf1c24c8f3f4fe22190a3aa7))


### 文档更新

* **mobile:** align README with desktop and remove promo video source from repo ([60f588d](https://github.com/Flowstrap/Flowstrap-Mobile/commit/60f588d155e44a81469a2b5390ad36dda43b8896))
* **readme:** 重置 Android 端 README 为 M3E Bento 卡片并接入自动刷新 ([ca876cf](https://github.com/Flowstrap/Flowstrap-Mobile/commit/ca876cf6d9b7c57a3df98592d303d4892e6ff87e))


### 持续集成

* **release:** 接入 Release Please 自动发版流程 ([a9c7ce7](https://github.com/Flowstrap/Flowstrap-Mobile/commit/a9c7ce7e15afefb4218d33726dc8777f3cb32843))
