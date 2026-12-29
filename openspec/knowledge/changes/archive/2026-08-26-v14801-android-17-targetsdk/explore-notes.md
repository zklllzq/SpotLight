---
type: Explore Notes
title: Explore — v14801-android-17-targetsdk
description: Phase 1 探索结论（req-to-deliver）· LightSpot targetSdk 37 / 1.4.8.01
tags: [req-to-deliver, explore, phase-1, android-17, targetsdk-37]
timestamp: 2026-08-26T02:40:00+08:00
change: v14801-android-17-targetsdk
---

# Explore — v14801 Android 17（targetSdk 37）

## 历史记忆核对

| memory | 结论 | 对本 change 影响 |
|--------|------|------------------|
| mem-004 chip-layout-margins | 已核对 · 适用 | 大屏适配不得改冻结 chip 边距；`CandybarPortraitLock` / `AdaptiveScaffold` 仅架构正修 |
| mem-076 / mem-087 anr-no-degrade | 已核对 · 适用 | 兼容性修须跑四条 ANR 铁律单测；禁止降 Haze/形变 |
| mem-043 adb-debug-package-id | 已核对 · 适用 | QA 用 `com.xmankevin.lightspot.debug`；release 验收用正式包名 |
| mem-098 liquid-glass-anr asserts | 已核对 · 适用 | 改 Manifest/生命周期时勿破坏 dialog/tag 回归守卫 |
| mem-003 liquid-glass-c | 已核对 · 不适用本 change 主路径 | 无 Backdrop 管线改动计划 |
| mem-141 residency-vs-mem076 | 待 Phase 2 再核 | MemoryLimiter 观测不牺牲端侧常驻策略 |

## graphify / investigator

- `graphify_bootstrap`: **exists**（跳过 bootstrap）
- **query 摘要**：核心模块 `PreVecScheduler`、`ArticleContentAutoCache`、`PodcastPlaybackService`、`AudioEncoder`、`AppContainer`；预向量化看门狗与播客 FGS 为 Android 17 后台硬化关键路径
- `investigator`: **skipped** — 用户已提供完整计划 + graphify 收敛；变更面 ≤8 主文件（见下）

## 需求定义

将 LightSpot 从 **targetSdk 36 → 37**（版本 **1.4.8.01 / 14801**），满足 Android 17 行为变更，并按业务接入：

1. **兼容性**：NPU uses-feature、network_security_config、大屏 sw600、后台视频 pause、WebView/CT/ECH 回归
2. **JobDebugInfo**：`ArticleContentAutoCache` → `JobScheduler` + Debug 诊断
3. **AlarmManager OnAlarmListener**：`PreVecScheduler` 看门狗替代长 delay 轮询
4. **xHE-AAC**：播客 `AudioEncoder` 优先 `c2.android.xheaac.encoder`，**码率固定 128 kbps**
5. **lock-free MessageQueue**：随 target 37 自动生效（无代码）
6. **Release 签名**：显式 `enableV3Signing`（古典 v3）；**不做 v3.2 PQC**；覆盖安装须 **SHA-256 证书一致**

## 利益相关方

| 角色 | 诉求 |
|------|------|
| 侧载 release 用户 | 覆盖升级无签名冲突；核心功能无回归 |
| Debug 开发者 | installDebug 可测 target 37；JobDebugInfo 可排障自动缓存 |
| 端侧 LLM 用户 | NPU 声明合规；MemoryLimiter 可观测；预向量化 Doze 下仍可靠 |
| 播客/TTS 用户 | 编码听感不降级（128 kbps）；xHE-AAC 失败可回退 |

## 约束

- `compileSdk` 已 37；`minSdk` 31 不变
- 禁止 ANR 降视觉/降动效；禁止改 chip 冻结边距
- Robolectric 运行 SDK 仍 33；targetSdk 37 用源码守卫 + 真机
- 版本字段仅在 Phase 5 落地（用户已明示 1.4.8.01）
- 本地 keystore **禁止轮换**；release 覆盖安装验收必做

## 风险

| 风险 | 可能性 | 影响 | 缓解 |
|------|--------|------|------|
| MemoryLimiter 杀端侧 LLM 进程 | 中 | 高 | ApplicationExitInfo 日志；真机压测 |
| WebView UA/ECH 导致 WAF/视频失败 | 中 | 中 | 保留自定义 UA；network_security_config 按域兜底 |
| 大屏强制自适应暴露 WebView 全屏锁向 | 低 | 中 | `UnifiedWebVideoPlayer` 对齐 `CandybarPortraitLock` |
| JobScheduler 与现有协程缓存双轨 | 中 | 低 | 单入口 schedule；单测契约 |
| xHE-AAC 设备不支持 | 中 | 低 | 回退 QTI HW → software AAC |
| 误换 keystore 导致无法覆盖安装 | 低 | 高 | apksigner SHA-256 发版必做 |

## 建议 change surface（实现入口）

| 域 | 主文件 |
|----|--------|
| 版本/target | `app/build.gradle.kts`, `macrobenchmark/build.gradle.kts` |
| Manifest / 网络 | `app/src/main/AndroidManifest.xml`, `res/xml/network_security_config.xml` |
| 大屏 | `ui/adaptive/CandybarPortraitLock.kt`, `ui/business/UnifiedWebVideoPlayer.kt` |
| 后台音频 | `util/video/ActiveVideoPlayerCoordinator.kt`, `service/PodcastPlaybackService.kt` |
| 自动缓存 Job | `data/source/ArticleContentAutoCache.kt` → 新 `ArticleAutoCacheJobService` |
| 预向量化 Alarm | `data/llm/prevec/PreVecScheduler.kt` → 新 `PreVecAlarmWatchdog` |
| 播客编码 | `util/AudioEncoder.kt`, `data/source/PodcastService.kt` |
| 签名 | `app/build.gradle.kts` signingConfigs |
| 单测 | `*Android17*RegressionTest`, `V14801VersionPinGuardTest`, 扩 `AudioEncoderTest` |

## 建议方向（产品/工程）

**方向 A（推荐）**：按已锁计划分 Phase 1–4 交付 — 先 target+兼容+单测，再 Job/Alarm/xHE-AAC，最后 release 签名验收。

**方向 B**：仅 targetSdk 37 + 兼容最小集，特性（Job/Alarm/xHE-AAC）拆 1.4.8.02 — **与用户「一并接入」意图冲突，不推荐**。

## 待确认问题

| # | 问题 | 默认假设（STOP_1 Ask） |
|---|------|------------------------|
| D1 | 开发分支名 | `feature/v14801-android-17-targetsdk`（开发开关再 checkout） |
| D2 | `V14720VersionPinGuardTest` | 保留历史钉点，新增 `V14801VersionPinGuardTest` 接管当前版本 |
| D3 | Desktop `recreateOnConfigChanges` | 真机测后再定，首版不 preemptive 加 |
