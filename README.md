# 像素一样，就能替换 PNG 吗？

在 Android 上实测无损 WebP 与 `Bitmap.hasAlpha()`。它用四组自制素材检查 PNG 转为无损 WebP 后的文件大小、解码尺寸、ARGB 像素和位图属性，再比较两种资源替换策略与实际 APK 体积。配套 CSDN 博客：https://blog.csdn.net/m0_68978636/article/details/172674986?spm=1001.2014.3001.5502。

在 Android 14 上，**全不透明 RGBA PNG 与对应 WebP 的宽高及全部 768 个 ARGB 值一致，`hasAlpha()` 却从 PNG 的 `true` 变为 WebP 的 `false`。**依赖该属性的程序可能走到不同的条件分支。[原始 Android 日志](results/android-api34.log)

## 项目结构

| 路径 | 内容 |
| --- | --- |
| [`app/src/main/`](app/src/main/) | 检测 Demo 与 Android Manifest |
| [`app/src/apkComparison/`](app/src/apkComparison/) | A/B APK 共用的图片展示 Activity |
| [`app/build.gradle.kts`](app/build.gradle.kts) · [`settings.gradle.kts`](settings.gradle.kts) | 模块及项目构建配置 |
| [`fixtures/`](fixtures/) · [`counterexamples/`](counterexamples/) | 四组 PNG/WebP 与一个仅用于检测的单像素反例 |
| [`scripts/`](scripts/) | Python 素材生成与实验测量脚本 |
| [`results/`](results/) | 两个阶段的报告、实际日志、APK 测量记录和截图 |
| [`gradle/wrapper/`](gradle/wrapper/) · [`gradlew`](gradlew) · [`gradlew.bat`](gradlew.bat) | Gradle Wrapper 与启动脚本 |

## 实验环境

| 项目 | 所需环境及实测版本 |
| --- | --- |
| JDK | 17 或 21，实测为 JetBrains Runtime 21.0.10 |
| 构建 | Gradle Wrapper 8.13、Android Gradle Plugin 8.13.1、Kotlin 2.2.20 |
| Android SDK | Platform 36、Build Tools 35.0.0 和 Platform Tools |
| 运行 | API 26 及以上，实测为 Android 14（API 34）Google APIs x86_64 模拟器，构建号 `UE1A.230829.050` |
| 素材与测量 | Python 3.10 或以上，实测为 3.10.11。重新编码使用 `cwebp` 1.6.0 |

设置 `JAVA_HOME` 和 `ANDROID_HOME`，并让 `adb` 可从终端调用。第一次构建需要下载 Gradle 及构建依赖。仓库已提供可直接构建的素材。Python 用于重建素材或统计结果，`cwebp` 仅在重建素材时需要。

## 实验结果

### 解码尺寸、ARGB 与 Alpha 属性

实验用 `cwebp -lossless -exact` 编码。检测 Demo 直接读取 assets 原始字节，使用 `BitmapFactory` 请求 `ARGB_8888` 与 sRGB，关闭密度缩放和预乘，采样倍率为 1。四组实际解码尺寸均为 **32 × 24**，配置均为 **`ARGB_8888`**，色彩空间均为 **sRGB**。

| 样本 | PNG | WebP | ARGB 逐项一致 | PNG `hasAlpha()` | WebP `hasAlpha()` |
| --- | ---: | ---: | :---: | :---: | :---: |
| RGB 不透明 | 129 B | 92 B | 是 | `false` | `false` |
| RGBA，Alpha 全为 255 | 135 B | 92 B | 是 | **`true`** | **`false`** |
| RGBA，含 Alpha = 128 的像素 | 146 B | 126 B | 是 | `true` | `true` |
| RGBA，含 Alpha = 0 的像素 | 146 B | 124 B | 是 | `true` | `true` |

[第一阶段报告](results/api34.md) · [编码命令与输出](results/encoding.log)

### 替换策略与反例

策略一要求 WebP 更小、宽高相同、解码 ARGB 逐项相同。策略二另要求 `hasAlpha()` 一致，因此保留 `rgba_opaque.png`。

| 方案 | 替换 | 保留 | 图片总计 | 节省 | 缩减率 |
| --- | ---: | ---: | ---: | ---: | ---: |
| 原始 PNG | 0 | 4 | 556 B | 0 B | 0.00% |
| 策略一 | 4 | 0 | 434 B | 122 B | 21.94% |
| 策略二 | 3 | 1 | 477 B | 79 B | 14.21% |

全不透明 RGBA 的 PNG 实际进入 `ALPHA_PATH`，对应 WebP 进入 `OPAQUE_PATH`。单像素反例体积为 94 B，较原图小 35 B，宽高相同，仍因 1 个可见像素不同而被判为 `PIXELS_DIFFER` 并拒绝替换。四图统计仅使用原始四组配对素材。[检测日志](results/phase2/diagnostics.log) · [检测截图](results/phase2/diagnostics.png)

### APK 对照

| 指标 | A 组 · 四张 PNG | B 组 · 策略二 | 减少 |
| --- | ---: | ---: | ---: |
| 图片 ZIP 条目负载合计 | 556 B | 477 B | 79 B |
| APK 实际文件大小 | 856,565 B | 856,488 B | **77 B（约 0.0090%）** |

两组独立 clean 构建，共用展示代码、构建配置和 debug 签名。ZIP 文件名与对齐开销净增 2 B。两组在同一模拟器上安装、冷启动并用预乘位图显示四张图片。[第二阶段报告与逐条目明细](results/phase2.md) · [测量及签名记录](results/phase2/apk-measurements.txt) · [A 组截图](results/phase2/A.png) · [B 组截图](results/phase2/B.png)

## 构建与复现

在项目根目录执行下列 PowerShell 命令。macOS 和 Linux 上将 `.\gradlew.bat` 换为 `./gradlew`，并按所用 Shell 调整变量及循环语法。

### 1. 可选重建素材

```powershell
python scripts/generate_fixtures.py
python scripts/generate_fixtures.py --counterexample-only
```

默认从 `PATH` 查找 `cwebp`，也可通过 `--cwebp` 指定可执行文件。第一条命令同时更新编码日志。要保留归档日志，可在副本中重建素材。

### 2. 构建三个 APK 并统计体积

```powershell
New-Item -ItemType Directory -Force build/phase2 | Out-Null
foreach ($group in 'diagnostics', 'A', 'B') {
    $selection = @()
    if ($group -ne 'diagnostics') { $selection += "-PapkGroup=$group" }
    .\gradlew.bat :app:clean :app:assembleDebug @selection
    if ($LASTEXITCODE -ne 0) { throw "Build failed: $group" }
    Copy-Item app/build/outputs/apk/debug/app-debug.apk "build/phase2/$group.apk"
}
python scripts/measure_phase2.py
```

默认构建生成检测版。A 和 B 由 `-PapkGroup` 选取各自的四个图片文件。测量脚本依据归档 Android 日志和实际素材大小复算策略，再检查两组 APK 的图片条目、DEX 和 Manifest。

### 3. 安装、冷启动及查看结果

启动模拟器或连接真机。以下示例假设 `adb devices` 只列出一个可用目标。依次把 `$group` 设为 `diagnostics`、`A`、`B`，每轮执行一次。

```powershell
$group = 'diagnostics'
adb install -r "build/phase2/$group.apk"
adb shell am force-stop org.example.webplosslesslab
adb shell am start -W -n org.example.webplosslesslab/.MainActivity
$appPid = (adb shell pidof -s org.example.webplosslesslab).Trim()
$tag = if ($group -eq 'diagnostics') { 'WebPLosslessLab' } else { 'WebPApkComparison' }
adb logcat -d -v threadtime "--pid=$appPid" "${tag}:I" '*:S'
```

检测版输出四组配对记录、两条 `ALPHA_BRANCH` 和一条 `NEGATIVE_CONTROL`。A/B 展示版均输出 `END displayed=4`。如需保存截图，可在界面稳定后用 PowerShell 7.4 或以上执行 `adb exec-out screencap -p > "build/phase2/$group.png"`。

## 实验局限性

- 实测范围为四组小型自制素材、一个单像素反例及一个 Android 14 系统映像。其他设备、Android 版本和实际应用资源需要单独验证。
- ARGB 一致性结论对应关闭预乘的解码条件。A/B 展示按普通 `ImageView` 绘制使用预乘解码，半透明样本截图的绿、蓝通道实测相差至多 1 级。Alpha 分支实验观察的是全不透明样本的条件路径。
- APK 体积与打包布局、构建工具和签名配置有关。报告中的具体字节数对应本次 debug 构建。

## 参考资料

- [Android Bitmap API · `hasAlpha()` 与 `getPixels()`](https://developer.android.com/reference/android/graphics/Bitmap)
- [Android BitmapFactory.Options API](https://developer.android.com/reference/android/graphics/BitmapFactory.Options)
- [Google WebP · cwebp 命令参数](https://developers.google.com/speed/webp/docs/cwebp) · [工具下载](https://developers.google.com/speed/webp/download)

## AI 辅助使用说明

Codex 用于辅助编写实验设计。本项目已验收两个实验阶段。表中的数据来自实际素材、APK 文件及设备输出，运行截图采集自 Android 模拟器。
