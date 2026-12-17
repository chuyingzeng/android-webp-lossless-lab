# Android 14 预实验结果

## 环境

| 项目 | 实际版本 |
| --- | --- |
| 主机 | Windows 11 x64 |
| JDK | Android Studio 内置 JetBrains Runtime 21.0.10 |
| 构建 | Gradle 8.13、Android Gradle Plugin 8.13.1、Kotlin 2.2.20 |
| Android 工具 | compileSdk 36、Build Tools 35.0.0、Platform Tools 37.0.1 |
| 模拟器 | Android Emulator 36.5.10.0，Pixel 6 配置 |
| 系统映像 | Android 14（API 34），Google APIs x86_64，revision 14，构建 UE1A.230829.050 |
| 素材工具 | Python 3.10.11、cwebp 1.6.0（libsharpyuv 0.4.2） |

[原始 Logcat](android-api34.log) · [编码器版本与实际转换命令](encoding.log)

## 实测值

每组 PNG 与 WebP 的解码尺寸均为 32 × 24，实际配置均为 `ARGB_8888`，实际色彩空间均为 `sRGB IEC61966-2.1`。

| 素材 | PNG（B） | WebP（B） | 尺寸相同 | 768 个 ARGB 值完全相同 | PNG `hasAlpha()` | WebP `hasAlpha()` |
| --- | ---: | ---: | :---: | :---: | :---: | :---: |
| RGB 不透明 | 129 | 92 | 是 | 是 | false | false |
| RGBA，Alpha 全为 255 | 135 | 92 | 是 | 是 | **true** | **false** |
| RGBA，含 Alpha=128 | 146 | 126 | 是 | 是 | true | true |
| RGBA，含 Alpha=0 | 146 | 124 | 是 | 是 | true | true |

全不透明 RGBA 样本复现了 `hasAlpha()` 差异。两张不透明样本的 WebP 文件逐字节一致。它们具有相同的可见 RGB 图案，WebP 编码结果都省去了全为 255 的 Alpha 信息。本次解码中，RGBA PNG 的位图仍被标记为可能含有非不透明像素。Android 的 `hasAlpha()` 表达的是这种可能性，逐项比较 ARGB 值则检查实际解码像素。[Android Bitmap 文档](https://developer.android.com/reference/android/graphics/Bitmap.html)

如果目标应用的渲染、缓存或格式选择逻辑依赖 `hasAlpha()`，即使文件更小、尺寸和像素完全一致，也应先验证属性差异对该调用点的影响。要求保持该属性时，上表的全不透明 RGBA 样本应保留 PNG。结论的范围是这四个样本、所记载的解码参数与 API 34 模拟器。

## 验证

`assembleDebug` 构建通过，`adb install` 安装成功，`adb shell am start -W` 冷启动成功。原始日志记录了全部四组结果和结束标记。

重新生成后，八个素材均通过 SHA-256 逐文件比对。重新执行 `clean assembleDebug`、安装及冷启动后，四组测量结果与原始记录一致。
