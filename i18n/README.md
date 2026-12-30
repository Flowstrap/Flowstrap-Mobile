# Flowstrap Mobile 文案与 i18n 目录

从 `app/src/main`（Android 资源、Manifest、Kotlin/Java 源码）提取的全部中文用户可见文案，按模块拆分并预留 `en` 翻译字段。

- 总出现次数：**1496**
- 去重后总条数：**1303**（见 [unique.zh-CN.json](./unique.zh-CN.json)）

## 文件说明

| 文件 | 模块 | 文件数 | 条数 |
| --- | --- | ---: | ---: |
| [android_res.zh-CN.json](./android_res.zh-CN.json) | Android 资源与清单 | 3 | 3 |
| [ui_screens.zh-CN.json](./ui_screens.zh-CN.json) | 界面页面 (ui/screens) | 7 | 398 |
| [ui_components.zh-CN.json](./ui_components.zh-CN.json) | 通用组件 (ui/components) | 6 | 133 |
| [ui_core.zh-CN.json](./ui_core.zh-CN.json) | 界面主壳与 ViewModel (ui) | 4 | 129 |
| [overlay.zh-CN.json](./overlay.zh-CN.json) | 游戏悬浮叠加层 (overlay) | 7 | 148 |
| [domain.zh-CN.json](./domain.zh-CN.json) | 领域模型与文案枚举 (domain) | 3 | 112 |
| [data_real.zh-CN.json](./data_real.zh-CN.json) | 真实业务与错误提示 (data/real) | 24 | 449 |
| [data_mock.zh-CN.json](./data_mock.zh-CN.json) | 演示/Mock 数据 (data/mock) | 1 | 124 |

## 翻译注意事项

- 带有 `placeholders` 字段的条目包含 Kotlin 字符串插值（如 `$fps`、`${target.shortName}`），翻译时请原样保留占位符。
- `data_mock.zh-CN.json` 仅用于 UI 预览与单测模拟数据，可按需决定是否翻译。
- `data_real.zh-CN.json` 中包含少量 Shell 脚本内的 `echo` 错误提示与状态文案，替换时注意不要破坏引号转义。
