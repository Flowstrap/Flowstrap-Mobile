# Flowstrap Mobile 宣传片工程

这是 Flowstrap Android / 手机端宣传片的独立矢量动效工程，位于 `mobile/motion/flow`，不依赖废弃的手机试片目录，也不修改 `mobile/promo`。

## 输出

- 横屏成片：`D:\Video\Flowstrap\Promo\Flowstrap_Mobile_M3E_16x9_1080p60.mp4`
- 竖屏成片：`D:\Video\Flowstrap\Promo\Flowstrap_Mobile_M3E_9x16_1080p60.mp4`
- 横屏封面：`D:\Video\Flowstrap\Promo\Flowstrap_Mobile_M3E_16x9_Cover.jpg`
- 竖屏封面：`D:\Video\Flowstrap\Promo\Flowstrap_Mobile_M3E_9x16_Cover.jpg`

两版均为 1920×1080 / 1080×1920、60 fps、38.1 秒、2286 帧，采用 H.264 High、BT.709、yuv420p。背景音乐直接复用参考视频的 AAC 音轨，没有重新编码；最终两版音频包 SHA-256 均为 `74659cd178a8f795afcb82b4e0ff0e5267481e0defb1bad30c1a07777c46c539`。

## 设计和分镜

- 参考：[Material 3 Expressive / Google Design](https://www.bilibili.com/video/BV1VsJAzaENW/)。
- 参考片分段：形态扩张、按钮变形、弹簧曲线、手机界面、Monet 时段色板、字体墙、控件收束和 Logo 片尾。
- 正式 Android 源码中的概览、引擎、FastFlags、Mods / 字体、外观页面被重建成可动画矢量 UI；这不是手机录屏，不把演示画面描述成真实设备运行结果。
- 对未必可用的能力保持产品语义边界：120 FPS 是目标预设，FastFlags / Mods / 游戏字体的实际写入仍受助手或 Root 权限约束。

## 转场与动效

转场按主体关系分别设计，不再让所有切点共用同一套全屏遮罩。手机 UI 的操作、页面切换和色卡展示保留各自完整动作；只有时段色块到手机、字体墙到片尾字标等存在共享形状或文字的段落，才在 180 ms 内交叉接力。交接双方继续按当前时间运动，不停在静帧上等待淡化。

功能段在 15.59 秒切入手机演示时只绘制演示镜头，避免把动作墙和手机完整叠画。横竖版分别构图，机身保持稳定，控件和色块承担主要运动。
## 重新渲染

本机使用 Python 3.12 环境和 FFmpeg：

```powershell
cd D:\Code\flowstrap-ui
.\.tools\film\.venv\Scripts\python.exe mobile\motion\flow\render.py `
  --source mobile\motion\flow\build\BV1VsJAzaENW.mp4 `
  --out D:\Video\Flowstrap\Promo --format both --replace
.\.tools\film\.venv\Scripts\python.exe mobile\motion\flow\covers.py `
  --out D:\Video\Flowstrap\Promo
```

`build/` 被忽略，参考 MP4、渲染缓存、逐帧检查和分镜图不会进入 Git。参考 MP4 需要自行放入 `build/BV1VsJAzaENW.mp4`；渲染脚本会校验其 AAC 音轨。

## 验证

- PyAV 逐帧检查：两版各 2286 帧，尺寸和 60 fps 符合输出要求。
- 音轨检查：两版各 1640 个 AAC 包，音频包哈希与参考片一致。
- Chromium 原速播放：两版均完整播放到 `ended`，无卡顿事件；横屏掉帧 2 / 2286，竖屏掉帧 2 / 2286。
- 生成了实际编码文件的接触表和播放检查 JSON，位于本地 `build/final-playback/`，不进入 Git。
- 代码检查：`ruff format`、`ruff check --select E9,F`、Python `compileall` 已通过；其余仅为格式偏好类提示，不影响渲染。

## 许可

随工程复制的字体、Material Symbols 和形状资源保留在 `assets/`，对应许可证文本也一并保存：Inter / Noto Sans SC / JetBrains Mono 使用 OFL；Material Symbols 使用 Apache-2.0；形状路径使用 MIT。Logo 使用 Flowstrap 正式源文件。
