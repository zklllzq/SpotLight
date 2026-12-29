---
type: Explore Notes
title: Explore — v14716-npu-mainlite-cleanup-glow-feed-cache
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-08-18T13:04:10+08:00
change: v14716-npu-mainlite-cleanup-glow-feed-cache
---

# Explore Notes — v14716-npu-mainlite-cleanup-glow-feed-cache

- **路径**：explore-then-analyst
- **surface**：`android-native`（用户 `mobile-native`）
- **version_bump**：1.4.7.16 / versionCode 14716（调用明示）
- **investigator**：`used` — 源码文件约 1172（>150），须 investigator
- **graphify_bootstrap**：`exists` — 图已在；四次 query 收敛到清理/筛选、ModelSlot/NPU、InteractiveChrome 光晕、ArticleBodyImage/Video 链路
- **修订**：STOP_1 选 `revise-explore`；口径已锁定（见下「已锁定决策」）

## graphify 摘要

| query 主题 | 收敛入口 |
|------------|----------|
| 资讯筛选/缓存 | UPGRADE 文档节点偏多；代码侧靠 investigator 落到 `FeedCacheCleanup*` / `HomeViewModel` |
| NPU / Main Lite | `LlmTaskRouter`、`ModelNpuSupportCoordinator`、`InferenceBackendLabels`、`pathMatchesDeployedMainLite` |
| 光晕 | `UnifiedInteractiveChrome*`、`GlowSoftness`、`glowCombinedEnvelope` |
| 正文媒体 | `ArticleBodyImage`、`NativeArticleRenderer.ImageBlockView`、`VideoBlockView`、`ImageCacheRepository` |

## 模块地图（ASCII）

```text
[清理资讯缓存]
  DataCleanupScreen.clearFeedCache
    → FeedCacheCleanupOrchestrator.cancelThenClear
    → Countdown → Activity restart
  Home filter: SelectedSourceFilterDataStore (持久) + VM filterMode/date (内存)
  缺口: Orchestrator 未清来源筛选 → 重启后非「全部」

[NPU 拆除]
  UI: LlmSettings / AiCapability ForcedBackendTier.NPU tip
  Policy: ModelNpuSupport* / EmbeddingBackendPolicy / EmbeddingNpuGate
  Native: mnn_jni + qnn_probe + CMake copy_qnn/neuropilot → jniLibs QNN*.so
  正交保留: OpenClDeviceSupportCoordinator / CPU 路径

[Main Lite 拆除]
  DataStore variant MAIN_LITE + main_lite/ 目录
  Manager deploy/cleanup + Router pathMatchesDeployedMainLite
  UI: MainLiteModelCard + AiCapability「端侧模型」行

[CPU-only UI] 锁定: !openCl → 整行隐藏；写盘 ForcedBackendTier.CPU + EmbeddingBackendMode.CPU
[光晕] 锁定: 全部下级导航；timeout 封顶；PressIn 只调曲线+生命感（不改 320ms）
[正文媒体] 锁定: Cached 滑动中也可显示；不得伤滑动流畅 / 不得扩大掉帧
```

## 分项结论

### 1 清理后筛选重置为全部

- **入口**：`DataCleanupScreen` → `FeedCacheCleanupOrchestrator` → 倒计时重启
- **锁定**：范围=来源+状态+日期；Orchestrator 内主动写空筛选 DataStore（含 `SelectedSourceFilterDataStore`）并复位内存筛
- **记忆**：mem-011 sections 缓存不得被筛选污染

### 2 移除 NPU（保留 CPU/OpenCL）

- **全链路**：探测 → DataStore → 路由 → JNI → so 打包 → 设置 UI/tip
- **锁定**：CMake 层不打包 QNN/NeuroPilot so（`cmake-drop`）；路由/UI/tip 一并拆除
- **风险**：误伤 OpenCL；遗留 NPU 档位迁移；争用 Policy（mem-034）收敛到 CPU/OpenCL

### 3 移除 Main Lite

- **链路**：`OnDeviceLlmVariant.MAIN_LITE`、`OnDeviceLlmManager.deployMainLite*`、Settings 卡片、能力页模型行、`pathMatchesDeployedMainLite`
- **锁定**：磁盘 `main_lite/` **删除**；历史 variant **force-main**（升级写盘迁 MAIN）
- **风险**：Config 导入导出/spec 同步；不得碰 Main 加载路径语义

### 4 CPU-only 隐藏后端选项

- **锁定**：判定=`!openClSupported`；形态=`hide-rows`；默认=`persist-all-capabilities`（ForcedBackendTier.CPU + EmbeddingBackendMode.CPU）
- 无 NPU 后 OpenCL 有则仍可显示 OpenCL 相关选项（与拆除正交）

### 5 光晕消散先于页面进入动画

- **锁定**：范围=`all-subnav`；等待=`timeout-cap`（对齐 UnifiedTip 封顶，超时仍导航）
- **约束**：mem-076 不得为等光晕关 blur/形变

### 6 按压光晕从无到有

- **锁定**：`curve-only` — **不改** PressInMs=320；只调 `interactiveChromeGlowFadeIn` 等曲线，要求**有生命感**（HDR/SDR 同曲线；同步单测与 `fs_hdr_glow.frag`）

### 7 正文图/视频缓存显示

- **锁定**：`bypass-while-scroll` — 已 Cached 图/封面滑动中也可显示
- **硬约束（用户补强）**：不得影响页面滑动流畅性；不得扩大掉帧；FirstLoad 仍可 defer；进出场动画流畅不变
- **记忆**：mem-005/031/002/076/101

## 历史记忆核对

| id | 结论 |
|----|------|
| mem-001 Dialog 渐隐 | 不适用（本 change 不改 Dialog 渐隐） |
| mem-002 正文 Cached 无 crossfade | 已核对 — 项 7 须保持 |
| mem-003/076/079 玻璃/ANR/Tag chrome | 已核对 — 项 5–6 禁止降视觉/关形变 |
| mem-004 chip 边距 | 不适用（不改 chip 边距） |
| mem-005 ImageCache 权威 | 已核对 — 项 7 核心 |
| mem-011 feed sections 筛选缓存 | 已核对 — 项 1 复位须防 sections 污染 |
| mem-031 ArticleBodyImage 统一入口 | 已核对 — 项 7 |
| mem-034 NPU 争用单一来源 | 已核对 — 拆 NPU 后 Policy 须收敛到 CPU/OpenCL，禁散落等价判定 |
| mem-070 chrome physics 单内核 | 已核对 — 项 5–6 改 Physics/GlowSoftness 单点 |
| mem-117 HDR 主窗 SDR | 已核对 — 光晕改动勿整窗 HDR |
| 流程偏好 § | 空 — 不适用 |

## 需求分析报告：v14716 批次

### 1. 问题定义

一次交付七项：清理后筛选复位、拆除 NPU 与 Main Lite、CPU-only UI 收敛、光晕出现/导航时序、正文媒体缓存体验。核心矛盾是「拆除面大且不可误伤 CPU/OpenCL/Main」与「交互/媒体体验要可感知改善」。

### 2. 利益相关方

| 角色 | 诉求 | 痛点 |
|------|------|------|
| 终端用户 | 清理后筛选干净；设置页少困惑；点击光晕干脆；正文少转圈 | 重启后筛选残留；NPU tip 无用；导航叠光晕；划到才加载 |
| 仅 CPU 机型用户 | 不看到无效后端选项 | 仍显示后端行 |
| 已部署 Main Lite/NPU 用户 | 平滑迁移 | 旧档位/旧模型残留 |
| 工程维护 | 架构连续、可测、可回归 | 全链路拆除易漏 so/JNI/单测 |

### 3. 约束

- 明示版本 1.4.7.16；README+UPGRADE（Phase 3 政策确认）
- 不得影响 CPU/OpenCL/Main 逻辑
- ANR 铁律：禁降视觉/动效顶卡顿
- Mobile：仅 installDebug + manual-qa
- TDD；1 change = 本 OpenSpec change

### 4. 风险

| 风险 | 可能×影响 | 应对思路 |
|------|-----------|----------|
| NPU 拆除误伤 OpenCL/争用 | 中×高 | 正交保留 OpenCL 探测；Policy 单测锁 CPU/OpenCL |
| Main Lite 历史数据 | 中×中 | 迁移/回退策略 Ask 拍板 |
| 光晕 gate 拖慢导航 | 中×中 | timeout 封顶；禁关 blur |
| 媒体预取伤滚动 | 中×高 | Cached bypass；FirstLoad 仍 defer；perf 验收 |
| 筛选只清 VM 不清 DataStore | 高×中 | Orchestrator 显式复位 |

### 5. 建议方向（产品策略）

1. **拆除优先收口**：NPU/Main Lite 全链路删除 + 迁移，再做 UI 隐藏（降低半拆除态）
2. **体验补丁并行**：筛选复位、光晕时序/出现、正文 Cached 加速可独立验收
3. **CPU-only 作为拆除后自然结果**：无 NPU 后，仅按 OpenCL 有无决定是否显示后端行

### 6. 待确认问题

本关口径已锁定；Critic 阶段再扫冲突与漏项。

## 版本 / 文档

- bump：`1.4.7.15/14715` → `1.4.7.16/14716`
- 文档：Phase 3 按 delivery-policy 刷新 README + UPGRADE

## 已锁定决策（STOP_1 · revise-explore）

| id | choice | 备注 |
|----|--------|------|
| filter-scope | `sources-status-date` | 来源+状态+日期 |
| filter-write | `orchestrator-clear` | Orchestrator 写空 |
| npu-so | `cmake-drop` | 不打包 NPU so |
| lite-disk | `delete` | 删 main_lite 目录 |
| lite-variant | `force-main` | 升级写盘迁 MAIN |
| cpu-only-def | `no-opencl` | `!openClSupported` |
| backend-hide | `hide-rows` | 整行隐藏 |
| cpu-default | `persist-all-capabilities` | 写盘 CPU |
| glow-nav-scope | `all-subnav` | 全部下级导航 |
| glow-wait | `timeout-cap` | 封顶后仍导航 |
| glow-press-in | `curve-only` | 不改 320ms；曲线要有生命感 |
| media-cached | `bypass-while-scroll` | + 不伤流畅、不扩大掉帧 |
| surface | `mobile-native` → android-native | |
