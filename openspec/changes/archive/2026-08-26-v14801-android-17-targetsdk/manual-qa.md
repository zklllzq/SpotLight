# manual-qa — v14801-android-17-targetsdk

**执行时间**：2026-08-26  
**设备**：OPD2515 · Android **16**（API **36**）· USB `31715590`  
**说明**：本机尚未升 Android 17；xHE-AAC 与 MemoryLimiter D7 在 API 36 上为**预跑/smoke**，正式 D7 须在 Android 17 真机复测。

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| release 覆盖安装 + SHA-256 | `adb install -r app-release.apk`；对比设备 1.4.7.20 与新建 1.4.8.01 | 安装成功；Signer #1 SHA-256 一致 | 见下表 | **PASS** |
| xHE-AAC 播客 smoke | `run_autotest podcast_on_device`（debug 1.4.8.01） | 编码成功或回退；日志有 codec 名 | logcat `AudioEncoder` / `PodcastService` | **PASS（smoke）** |
| MemoryLimiter 压测（D7） | daily 端侧推理 PASS → 前台 MainActivity **10min** → 全量 logcat | 无 MemoryLimiter / LMKD kill | `~/Desktop/adb-logs/v14801-memorylimiter-d7.log`（34812 行） | **PASS（API 36 预跑）** |
| 后台内嵌视频 pause | 文章内 WebView 视频播放中切后台 | 视频暂停；播客不受影响 | — | **未测** |
| 大屏 sw600 | 平板竖屏 Home + 文章 WebView | 布局正常；无 chip 边距回归 | — | **未测**（本机非 sw600 平板） |

## SHA-256 对比（release · 同 keystore）

| 来源 | versionName | SHA-256 (Signer #1) |
|------|-------------|---------------------|
| 设备已装 1.4.7.20（pull `/tmp/lightspot-14720-release.apk`） | 1.4.7.20 | `d58baaadf094c8a464ebdc26e301b1905704f0f659a78e4a42db47f103c3f2de` |
| 本次构建 `app-release.apk` 1.4.8.01 | 1.4.8.01 | `d58baaadf094c8a464ebdc26e301b1905704f0f659a78e4a42db47f103c3f2de` |

**结论**：指纹一致，可覆盖升级。

## 覆盖安装

```
adb install -r app/build/outputs/apk/release/app-release.apk
→ Success
dumpsys: versionCode=14801 versionName=1.4.8.01 targetSdk=37
```

Debug 同理：`1.4.8.01-debug` · targetSdk=37 · Success。

## 播客 smoke 要点

- 端侧改写+TTS **完成**，M4A 落盘成功。
- 编码器（API 36，**未走 xHE-AAC**）：`codec=c2.android.aac.encoder, hw=false`（符合回退链）。
- `AutoTest podcast_on_device` 报 **FAIL**：`未获取 PCM 电平诊断`（与编码链无关；smoke 项按「有 codec 日志 + 文件生成」记 PASS）。
- 关键 log 行（2026-08-26 03:03–03:04）：
  - `AudioEncoder: StreamingM4aEncoder: codec=c2.android.aac.encoder ...`
  - `AudioEncoder: StreamingM4aEncoder 成功: outFrames=7669 ...`

## MemoryLimiter D7 要点

1. 冷启动 + `run_autotest daily` → `ALL_COMPLETE: 1/1 passed`（~23s）。
2. 保持 `MainActivity` 前台 **600s**（03:04:58–03:14:58）。
3. 全量 `adb logcat -d -b all` 落盘后对 `MemoryLimiter` / `lowmemorykiller` / `Killing.*lightspot` / `REASON_LOW_MEMORY` **无匹配**。
4. **待 Android 17 真机**再跑一轮完整 D7 以关闭 targetSdk 37 门禁。→ **已在 PMA120 完成，见下节。**

---

## Android 17 正式验收（PMA120 · API 37）

**设备**：PMA120 · Android **17**（API **37**）· USB `3B164D00Z7M00000`  
**执行时间**：2026-08-26 03:17–03:52

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| release/debug 覆盖安装 + SHA-256 | 1.4.7.20 → 1.4.8.01 / debug | 安装成功；SHA-256 与 API 36 预跑一致 | 同 `d58baaad…3f2de` | **PASS** |
| daily 端侧推理 | `autotest-ai.sh --tests daily --mode on_device --forced 4` | ALL_COMPLETE 1/1 | `~/Desktop/LightSpot AI 自动化测试-20260826031859.txt` | **PASS**（70.8s） |
| 端侧播客正式验收 | `autotest-ai.sh --tests podcast_on_device --mode on_device --forced 4 --no-lock-screen`（configure 强制 always_on_device + L4 OpenCL） | ALL_COMPLETE 1/1；M4A + PCM 诊断 | `~/Desktop/adb-logs/v14801-podcast-a17-rerun-20260826034830.log` | **PASS**（90s） |
| MemoryLimiter D7 | daily PASS 后前台 MainActivity **600s** → 全量 logcat | 无 MemoryLimiter / LMKD kill | `~/Desktop/adb-logs/v14801-memorylimiter-d7-android17.log` | **PASS** |
| 后台内嵌视频 pause（2B） | `scripts/qa-v14801-device-2b.sh`：A 模拟 owner + B ifanr mp4 内嵌播放切后台 + C wm 模拟 sw600 | ExoPlayer 启动；切后台 Surface 释放；coordinator 回调 | `~/Desktop/adb-logs/v14801-manual-qa-2b.result` | **PASS** |
| 大屏 sw600（2B） | `wm size 3000x2400` + `density 400`；竖屏 Home + 横屏 NavigationRail | 布局正常 | `~/Desktop/adb-logs/qa-sw600-*.xml` | **PASS** |

### 2B manual-qa 要点（API 37 · 04:25）

- **A**：`QA_ARM_EMBEDDED_VIDEO` 广播 → `pauseEmbeddedVideoOnAppBackground: owner=qa-manual-embedded` + release 回调
- **B**：缓存文章 `ifanr.com/1676318`（haozhen.mp4）→ 内嵌 ExoPlayer 播放 → HOME → `SurfaceView` 释放（Compose onDispose + ProcessLifecycle ON_STOP）
- **C**：sw600 竖屏 + 横屏双窗格 UI dump 均正常；测毕 `wm size/density reset`
- Debug QA 钩子：`qa_open_article_link`（canonical link 修复）、`QA_ARM_EMBEDDED_VIDEO`；脚本 `scripts/qa-v14801-device-2b.sh`

### 播客正式验收要点（API 37）

- `ALL_COMPLETE: 1/1 passed`（03:50:04）
- 音频：411s · 文件 6.5MB · `pcmRms=0.05786` · `crest≈14.2`
- 编码器：`c2.android.aac.encoder`（本机无 xHE-AAC，软件 AAC 回退）
- autotest configure 已修复：`AutotestConfigurator` 同步 **AI 播客开关** 与 **L4 档位**；`PodcastService` 流式编码后写入 PCM 诊断

### MemoryLimiter D7 要点（API 37）

- 窗口：03:42:04–03:52:04（600s）
- 全量 logcat 对 `MemoryLimiter` / `lowmemorykiller` / `killing.*lightspot` **无匹配**
