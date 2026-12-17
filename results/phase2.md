# 第二阶段实验报告

实验沿用 Windows 11、JDK 21.0.10、Gradle 8.13、AGP 8.13.1、Kotlin 2.2.20、Build Tools 35.0.0 与 Android 14（API 34）Google APIs x86_64 模拟器。素材筛选依据为第一阶段的 [Android 原始日志](android-api34.log) 和项目中八个文件的实际字节数。

## 图片替换策略

策略一要求 WebP 更小、宽高相同且 `getPixels()` 的所有 ARGB 值相同。策略二增加 `hasAlpha()` 一致性要求。缩减率以 556 B 原始素材总量为分母。

| 方案 | 替换 | 保留 | 素材总量 | 节省 | 缩减率 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 原始四张 PNG | 0 | 4 | 556 B | 0 B | 0.00% |
| 策略一 | 4 | 0 | 434 B | 122 B | 21.94% |
| 策略二 | 3 | 1 | 477 B | 79 B | 14.21% |

策略二保留 `rgba_opaque.png`。这张图的 WebP 候选少 43 B，且尺寸与 ARGB 一致，`hasAlpha()` 由 `true` 变为 `false`。

## Alpha 条件分支与像素反例

| 全不透明 RGBA 样本 | 实际 `hasAlpha()` | Kotlin 分支 |
| --- | --- | --- |
| `rgba_opaque.png` | `true` | `ALPHA_PATH` |
| `rgba_opaque.webp` | `false` | `OPAQUE_PATH` |

条件读取的是解码后位图的返回值。两个分支表示示例程序中的逻辑路径。实验观察范围是这条条件分支。见[检测日志](phase2/diagnostics.log)和[检测截图](phase2/diagnostics.png)。

反例沿用 `rgb_opaque.png` 的 RGB 图案，把左上角 `(0, 0)` 的不透明像素从 RGB `(24, 66, 148)` 改为 `(228, 125, 52)`，再使用 `cwebp 1.6.0 -lossless -exact` 生成 `rgb_changed.webp`。候选为 94 B，原件为 129 B，两者都是 32 × 24。Android 实测 `pixelsEqual=false`、`differentPixels=1`、`replaceAllowed=false`，拒绝原因是 `PIXELS_DIFFER`。该反例仅用于检测功能验证，从四图统计与 A/B APK 中排除。[反例文件](../counterexamples/rgb_changed.webp) · [原始检测日志](phase2/diagnostics.log)

## APK 体积对照

A/B 各执行一次独立的 `:app:clean :app:assembleDebug`，共用展示 Activity、构建工具、参数和默认 debug 签名。校验显示两组的全部 DEX、二进制 Manifest 相同，APK Signature Scheme v2 验证通过，签名证书 SHA-256 一致。两个 APK 都只包含下表的四个图片 assets，且四个 ZIP 条目均为 `STORED`，表中数值为条目压缩负载大小。[测量与签名记录](phase2/apk-measurements.txt)

| 样本 | A 组条目及大小 | B 组条目及大小 |
| --- | --- | --- |
| RGB 不透明 | `rgb_opaque.png` · 129 B | `rgb_opaque.webp` · 92 B |
| RGBA 全不透明 | `rgba_opaque.png` · 135 B | `rgba_opaque.png` · 135 B |
| RGBA 半透明 | `rgba_semitransparent.png` · 146 B | `rgba_semitransparent.webp` · 126 B |
| RGBA 含完全透明像素 | `rgba_transparent.png` · 146 B | `rgba_transparent.webp` · 124 B |
| **图片 ZIP 负载合计** | **556 B** | **477 B** |
| **APK 完整文件** | **856,565 B** | **856,488 B** |

B 组图片 ZIP 负载少 79 B，整包少 **77 B（约 0.0090%）**。三个扩展名从 `.png` 改为 `.webp` 后，ZIP 本地头中的文件名合计增加 3 B，中央目录增加 3 B。本地头额外字段合计减少 4 B，两个签名块均为 4,096 B。这些开销的净变化为增加 2 B。四张小图的节省量在整个 APK 中占比很小。

## 运行验证与博客素材

两组在同一模拟器上分别安装、强制停止后冷启动，日志均出现 `Status: ok`、`LaunchState: COLD` 和 `END displayed=4`。展示 Activity 请求 `ARGB_8888`、sRGB 和预乘解码，将四张解码位图交给普通 `ImageView` 绘制。两张截图可核对实际显示和文件名。逐项对比截图中的四块图像区域，半透明样本的绿色与蓝色通道有至多 1 级差值，两组该样本的 `hasAlpha()` 均为 `true`。该截图测量对应预乘绘制，第一阶段的 ARGB 测量对应关闭预乘的解码。

| 证据 | 建议用途 |
| --- | --- |
| [检测截图](phase2/diagnostics.png) · [日志](phase2/diagnostics.log) | 用于展示全不透明 RGBA 的两个条件分支，以及 1 个不同像素触发拒绝 |
| [A 组截图](phase2/A.png) · [日志](phase2/A.log) | 展示全 PNG 的原始资源组 |
| [B 组截图](phase2/B.png) · [日志](phase2/B.log) | 与 A 组并排，展示三张 WebP 及保留的 RGBA PNG |
| [测量原文](phase2/apk-measurements.txt) | 用于策略统计表和 APK 体积表，区分素材缩减 14.21% 与整包缩减约 0.0090% |
