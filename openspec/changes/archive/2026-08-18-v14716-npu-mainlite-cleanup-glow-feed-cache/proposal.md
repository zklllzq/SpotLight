---
type: Proposal
title: Proposal — v14716-npu-mainlite-cleanup-glow-feed-cache
description: Phase 3 立项提案。
tags: [req-to-deliver, propose, phase-3]
timestamp: 2026-08-18T13:12:00+08:00
change: v14716-npu-mainlite-cleanup-glow-feed-cache
---

# v14716：NPU/Main Lite 拆除、光晕时序、资讯筛选复位与正文缓存显示

## Why

清理资讯缓存重启后筛选仍残留；端侧仍暴露已不再使用的 NPU 与 Main Lite；仅 CPU 机型仍看到无效后端选项；点击进下级页时光晕叠在转场上，按压光晕缺少从无到有的生命感；正文图/视频要划进视口才转圈加载。1.4.7.16 一次收口拆除面与体验，且不得误伤 CPU/OpenCL/Main。

## What Changes

- **资讯筛选复位**：清理资讯缓存**成功后**，资讯 TAB 来源+状态+日期复位为「全部」。由 `FeedCacheCleanupOrchestrator` 写空筛选 DataStore 并复位内存筛。失败则**不**改筛选。须避免 sections 缓存污染（mem-011/012）。
- **移除 NPU（BREAKING 运行时）**：拆除 LLM/embedding 的 NPU 运行环境：CMake 不打包 QNN/NeuroPilot so、JNI/路由/档位/UI 选项与 tip、NPU 推理后端。覆盖升级后校验设备上无对应 so。保留 CPU 与 OpenCL 全部逻辑。自动档改为 **OpenCL → CPU**。
- **移除 Main Lite（BREAKING 槽位）**：只留 Main。删除 `main_lite/`、去掉部署/运行/设置卡片/能力页「端侧模型」行。历史 `MAIN_LITE` **force-main**。仅有 Lite、无 Main 时：端侧能力不可用并提示需导入 Main。Config 导入时**丢掉** NPU/Lite 字段。
- **CPU-only UI**：`!openClSupported` 时隐藏「端侧后端」「预向量化后端」整行，并写盘 ForcedBackendTier.CPU + EmbeddingBackendMode.CPU。OpenCL **未探测完前先隐藏整行**，探测到支持再显示。
- **光晕与导航**：全部下级导航。**仅**进下级页时把即将卸载的源 chrome 消散做短（通常短于进入动画后再进页）；普通点击仍 640ms。按压淡入保持改前包络，**禁**抬峰值/摊 sigma/关呼吸（mem-121/123）。不改 PressInMs=320。timeout 仅作卡死安全网。
- **正文媒体**：已 Cached 图/封面滑动中也可显示（ImageCacheRepository 权威，mem-005）。相对当前基线滑动掉帧不得更差；FirstLoad 仍可 defer；进出场动画流畅不变。
- **端侧队列**：同一时刻只能有一个端侧推理**正在运行**（含 LLM 与预向量化）；**排队中、已暂停的可以同时存在**其他端侧任务。遵循现有推理任务队列，不另起并行端侧运行。
- **版本**：`1.4.7.15` / `14715` → **`1.4.7.16` / `14716`**。七项同版本全绿。
- **文档**：README + UPGRADE 新开 1.4.7.16 块。

**非目标**：不降 glass/形变/Haze（mem-076）；不改 chip 边距铁律；不保留 NPU so「仅禁路由」；不迁 Lite 权重到 Main；不做视觉 mockup（待 STOP_3 视觉审阅决策）。

## Capabilities

### New Capabilities

- `interactive-chrome-glow`：按压淡入生命感（包络可调、峰值/呼吸禁区）；导航前进页前消散通常结束（消散缩短 + 进页时序）。

### Modified Capabilities

- `data-cleanup-feed-cache`：成功清理后复位来源+状态+日期；失败不改筛选。
- `on-device-mnn-inference`：去掉 NPU 档与 so；去掉 Main Lite；CPU-only 整行隐藏与写盘；自动档无 NPU。
- `pre-vectorization-runtime`：去掉 NPU 选项/息屏 NPU tip；争用不再含 NPU 档；服从「仅一个端侧**运行中**」。
- `ai-task-orchestration`：端侧车道至多一个**运行中**推理（LLM+预向量化）；排队/暂停可并存。
- `article-content-rendering`：Cached 媒体滑中可显示且不劣于基线掉帧。
- `image-cache-repository`：正文 Cached 判定以 Repository 为准（与清理一致性保持）。
- `config-import-export`：导入剥离 NPU/Lite 字段。

## Impact

**改**：`FeedCacheCleanupOrchestrator` / `SelectedSourceFilterDataStore` / `HomeViewModel`；`CMakeLists` / `mnn_jni` / `qnn_*` / jniLibs QNN so；`LlmTaskRouter` / `OnDeviceLlmManager` / `OnDeviceLlmDataStore` / `EmbeddingBackendPolicy` / `NativeInferenceContentionPolicy` / `ModelNpuSupport*`；`LlmSettings*` / `AiCapabilitySettings*`；`UnifiedInteractiveChrome*` / `GlowSoftness` / `fs_hdr_glow.frag`；`ArticleBodyImage` / `VideoBlockView` / `NativeArticleRenderer`；`ConfigExportImport`；`app/build.gradle.kts`；README；UPGRADE。

**依赖**：无新外部库。

**风险**：拆除面大；仅 Lite 用户端侧暂不可用；OpenCL 探测窗隐藏行；媒体 bypass 掉帧；光晕缩短须仍可感知。

## 项目记忆合规

| 条目 | 本 change 如何遵守 |
|------|-------------------|
| mem-005 | 正文 Cached 以 ImageCacheRepository 为准 |
| mem-011/012 | 筛选复位须同步 sections/列表，禁污染缓存 |
| mem-034 | 拆 NPU 后争用单一来源收敛，禁散落等价判定；服从队列「一个运行中」 |
| mem-076/087 | 光晕/媒体不得降 Haze/形变/tint-only |
| mem-070/086 | 光晕只改 UnifiedInteractiveChrome 单内核 |
| mem-121/123 | 生命感不抬峰值、不摊核、不关呼吸 |
| mem-002/031 | 正文图仍走 ArticleImageBlockContent；Cached 无 crossfade |
| mem-129 | 拆 NPU 不得让 CPU/OpenCL decode 掉档 |
| mem-126/127 | 本批不改清理文案/倒计时形态 |
| mem-047 | 口径写入本 proposal/design/specs |
| mem-058 | 用户可见提示走 DisplayCopy |

**override**：无。无与 memory 冲突的用户覆盖。

## 统一审计报告

> 分支：main | 更新：2026-08-18T13:16:16+08:00

### 一句话结论

计划能做：拆除与体验口径已写死；视觉审阅已豁免；端侧「一个运行中、排队/暂停可并存」已进 spec。可以进入开发开关。

### 阶段状态（表）

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | DONE | 问题与方案已清 |
| 0B health | DONE_WITH_CONCERNS | 未跑全仓 health，不阻塞 |
| 1 CEO | DONE | 范围与 NOT in scope 对齐 |
| 2A design-consultation | DONE | design 已有 |
| 2B-a 文字 | DONE | UI 规格在 design/specs |
| 2B-b 视觉 | DONE | `visual-review-no`，跳过 mockup |
| 3 eng-review | DONE | 测试覆盖图已补 |
| 4 investigate | DONE | 非纯 bug 根因；入口已在 explore |

### 你已确认的决定

- surface=`android-native`；`visual-review-no`
- 筛选成功才复位；NPU cmake-drop；Lite 删除+force-main
- CPU-only=`!openCl`+整行隐藏+写盘；探测前藏
- 光晕：缩短消散；包络生命感；禁抬峰
- Cached 滑中显示；掉帧不劣于基线
- 端侧最多一个**运行中**；排队/暂停可并存
- 七项同版本 1.4.7.16

### 待你决定

无（视觉已豁免）。过关问是否 `prep-apply`。

### 专业修改摘要

- design 写入 `visual-preview-enabled: false`、测试覆盖图
- T10 澄清写入 spec/proposal/memory-candidates

### 明确不做（NOT in scope）

不降 glass/形变；不迁 Lite→Main；不改 PressInMs；不改清理文案形态；不做 mockup。

**Memory 合规：PASS**（mem-005/011/012/034/076/070/121/123/002/031/129 已写入 plan；无 FAIL）

**VERDICT:** 可实施

