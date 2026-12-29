---
surface: android-native
req-deliver-change: v14801-android-17-targetsdk
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

- `compileSdk = 37`，`targetSdk = 36`，`versionName = 1.4.8.01` 待落地
- 已有 `AdaptiveScaffold`、`CandybarPortraitLock`（sw600）、播客 `MediaSessionService` + `mediaPlayback` FGS
- 自动缓存走 `ArticleAutoCacheRuntimeScheduler` 协程；**STOP_2 决策首版不接 JobScheduler**
- Release 签名本地 keystore，当前 v1/v2；须升古典 v3，禁止换 keystore

## Goals / Non-Goals

**Goals:**

- targetSdk 37 + 1.4.8.01 版本钉点（含 macrobenchmark）
- Android 17 兼容：NPU feature、network_security_config、后台视频 pause、大屏回归
- PreVec `AlarmManager` 看门狗可观测 stall 恢复
- xHE-AAC @128kbps 编码链 + 回退
- `enableV3Signing` + 覆盖安装 SHA-256 验收
- MemoryLimiter **真机压测通过标准**（STOP_2 must-fix）
- Phase 5 在 `feature/v14801-android-17-targetsdk` 分支开发

**Non-Goals:**

- JobScheduler / JobDebugInfo / `ArticleAutoCacheJobService`（defer PRD）
- v3.2 后量子签名
- `Desktop recreateOnConfigChanges` preemptive（真机后再定）
- xHE-AAC 听感 A/B manual-qa（accept-risk）
- Robolectric 升 SDK 37（仍 33；守卫 + 真机）

## Decisions

### D1 · 版本与守卫

- bump `versionCode=14801`, `versionName=1.4.8.01`, `targetSdk=37`
- 新增 `V14801VersionPinGuardTest`；`V14720VersionPinGuardTest` **不改断言**（历史钉点）

### D2 · network_security_config（preemptive）

- 新建 `res/xml/network_security_config.xml`，`AndroidManifest` `android:networkSecurityConfig` 引用
- 对已知 API 域（DeepSeek、火山 TTS、主要 RSS/CDN）配置 `cleartextTrafficPermitted=false`；ECH/CT 失败域可 `base-config` + debug 覆盖
- 保持 `usesCleartextTraffic=false`

### D3 · 后台视频 pause

- `ActiveVideoPlayerCoordinator` / 生命周期：App 后台时 pause 内嵌 `UnifiedWebVideoPlayer` / 文章内视频
- **排除**：`PodcastPlaybackService` 正在 `mediaPlayback`、全屏 `VideoPlayerActivity`

### D4 · PreVec Alarm 看门狗

- 新 `PreVecAlarmWatchdog`：`AlarmManager.setExactAndAllowWhileIdle`（或 API 33+ 等价）+ `OnAlarmListener`
- `PreVecScheduler` stall 超阈值时 schedule alarm；alarm 回调仅触发 bounded retry / 状态机 transition
- 仍遵守 `NativeInferenceContentionPolicy`；不替代 FGS/WakeLock 主路径

### D5 · xHE-AAC 编码链

顺序：`c2.android.xheaac.encoder` → QTI HW AAC → `c2.android.aac.encoder`（software）
- `KEY_BIT_RATE = 128_000` 固定
- `PodcastService` 日志记录实际选用 codec

### D6 · Release 签名

```kotlin
enableV1Signing = true
enableV2Signing = true
enableV3Signing = true
// 不启用 v3.2 PQC
```

- `assembleRelease` 后脚本/Gradle task：`apksigner verify --print-certs`，SHA-256 与上一 release 一致

### D7 · MemoryLimiter 真机压测标准（STOP_2 must-fix）

**通过标准**（Android 17 真机，debug 或 release 均可，包名对应变体）：

1. 冷启动 → 加载端侧 LLM（用户常用槽位）→ 连续推理 1 次每日简报或等效生成
2. 保持 App 前台 10 分钟（可间歇滚动 Feed）
3. **不得**出现 `ApplicationExitInfo.REASON_MEMORY_LIMIT` 或 LMKD 杀进程（logcat 检索 `lightspot` + `lowmemorykiller`）
4. 若失败：记录 `ApplicationExitInfo` + 堆内存峰值到 UPGRADE/manual-qa，**不**用降 Haze/形变「修复」

### D8 · 分支门禁

- Phase 5 Apply 第一步：`git checkout -b feature/v14801-android-17-targetsdk`（若不存在则从 main 拉取）
- 全部 commit 在该分支直至 merge

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| MemoryLimiter 杀 LLM | D7 压测标准 + ApplicationExitInfo 日志 |
| WebView ECH/CT | preemptive network_security_config + 保留自定义 UA |
| Alarm 精确闹钟权限 | API 31+ `SCHEDULE_EXACT_ALARM` 检查；失败降级协程 watchdog |
| xHE-AAC 不可用 | 编码链回退；单测锁顺序 |
| 误换 keystore | apksigner SHA-256 发版门禁 |

## Migration Plan

1. feature 分支 → targetSdk/版本 → 兼容 Manifest/网络 → Alarm/xHE-AAC/签名 → 单测 → assembleRelease → 真机 manual-qa → merge

## Open Questions

- Desktop `recreateOnConfigChanges`：真机大屏/WebView 后再定（STOP_1 defer）

## 项目记忆合规

见 proposal §项目记忆合规；实现期须跑玻璃五件套 + `UnifiedDialogWidthRegressionTest`。
