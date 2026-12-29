---
surface: mobile-native
req-deliver-change: on-device-mnn-perf-stability-14618
version-bump-authorized: true
---

## Context

Android 端侧栈（1.4.6.17 基线）：`LlmTaskRouter` → `MnnLlmEngine` / `MnnEmbedding` → `mnn_jni.cpp` → MNN 3.6.0 `llm.cpp`（LightSpot encoder patch）。

用户主诉：MNN 3.6 升级后 **全能力**端侧频繁失败、驻留无效、GPU 闪退；收藏为已观测样例，非唯一范围。

## Goals / Non-Goals

**Goals:**

- 修复 **全 AiCapability 端侧**频繁推理失败（Main + **Embedding**）
- 驻留 ON：retry **resetLlmSession 不 unload**；资源压力 / 非常规权重切换 / 显式 forceUnload 仍 unload（**Main↔Lite、LLM↔Embedding 常规多任务不算**）
- GPU Vulkan/OpenCL **native 根修**，进程不再 SIGSEGV
- MNN 3.6 decode/prefill/功耗运行时调优（与 stability 同 change）
- 全能力准确失败文案
- 移除待重试区 `RetryReasonFilter` chip 行
- 版本 **1.4.6.18/14618** + README/UPGRADE
- QA：smoke → full sign-off

**Non-Goals:**

- MNN 3.6.0 再次升级或五档迁移
- GPU warmup skip / 禁用 forced GPU 作为 ship 方案
- androidTest
- 改 Unified chip 边距铁律

## Decisions

### D1 — 平台级 retry / 驻留（stop2-d-2）

**大白话**：开了「模型驻留」，推理失败重试时**尽量别卸模型**（只清会话状态），这样下次不用等加载。但下面三种情况**必须卸**，否则可能更卡、更崩、或 loaded 的是错模型。

| 类型 | 什么时候 | 为什么要卸 |
|------|----------|------------|
| **① 内存/资源压力** | `ResourcePressureState.anyPressure`（低内存、发热降频、UI 关键帧保护） | 内存已经紧张，留着大模型占 RAM 更容易 OOM/杀进程 |
| **② 非常规权重切换** | **不含** Main↔Main Lite、Main/Main Lite↔Embedding 等常规连续多任务；仅未来异构权重或显式 CPU 冷启动等窄义场景 | 常规多任务频繁 unload 会严重拖慢体验；LLM 与 Embedding 可并存 |
| **③ 显式 forceUnload** | 代码明确标记「必须冷启动」（如 mmap 全清、卡死恢复、CPU 兜底前） | 会话/KV/权重缓存已不可信，只 reset 不够 |

**实现**：

```text
retry 路径（全能力）:
  if residency.shouldSkipSummaryIdleUnload()
     && !resourcePressure.anyPressure
     && !nonRoutinePathSwitch   // 窄义②：排除 Main↔Lite、LLM↔Embedding 常规多任务
     && !forceUnload:
      resetLlmSession + clear runtime flags（LLM）；Embedding 侧等价 session/状态清理
      不 engine.unloadModel() / 不 Embedding unload
  else:
      safeUnloadForRetry(forceUnload=true)
```

- 引入集中门控（如 `maybeUnloadForRetry`）替代 15+ 散点默认 `safeUnloadForRetry()`
- **Main↔Lite / LLM↔Embedding**：`ensureEngineLoaded` 现网路径变化即 unload（L991–1017）须收敛为复用或 resetSession
- JNI `< 200MB` 低内存路径与 ① 对齐（已有 `generateNative` 日志，Kotlin 层读压力态）
- 推理 stage 记录 `unload_skipped` vs `unload` 可观测

### D2 — 失败文案分因（stop2-d-6）

| 条件 | 用户可见语义（示例） |
|------|---------------------|
| 空输出 | 端侧生成无内容，将重试 |
| 超时 | 端侧推理超时 |
| generation_busy | 上一任务仍在运行，请稍后重试 |
| load 失败 | 端侧模型加载失败（检查部署/档位） |
| GPU crash 已修后 load 失败 | 沿用 forced GPU → CPU fallback Toast |

禁止空输出/超时复用「请检查模型是否已正确部署」。

### D3 — GPU native 根修（stop2-d-3）

- 定位 `mnn_jni.cpp` load warmup resize SIGSEGV 与 GPU generate 路径
- 必要时 upstream `third_party/mnn` opencl/vulkan 最小 patch + setup 脚本验证
- **不接受** skip warmup 或 UI 隐藏 GPU 档作为验收通过条件

### D4 — GPU prefix cache 条件禁用

- GPU 后端（OpenCL/Vulkan）generate 禁用 prefix cache 双次调用（与 NPU 对齐）
- CPU/NPU 保持现有 prefix cache 语义
- 多 chunk 摘要（MULTI_SUMMARY）在 GPU 回落路径纳入验收

### D5 — Embedding 纳入全能力（stop2-d-1）

- `MnnEmbedding` load/unload/retry 与 Main 驻留策略一致（gate 争用不导致 silent fail）
- 语义搜索端侧 + 预向量化 lane 纳入 autotest/manual-qa

### D6 — MNN 3.6 perf（stop2-d-4，同 change）

稳定性 Task 绿后再调：
- `buildRunConfigJson` power/thread/tuning
- `LlmTaskRouter` forced/power reuse、draft length
- 目标：相对 3.5 **体感**改善（无硬 t/s 指标）

### D7 — QA 分阶段（stop2-d-5）

1. **Smoke**：BUILD + `./scripts/autotest-ai.sh --tests daily,fav_tags,translation --mode on_device --forced 0`
2. **Full sign-off**：`--tests all --mode on_device` + `manual-qa.md` 全表

### D8 — UI：移除待重试 chip（stop2-d-7）

- 删除 `InferenceTaskListScreen` L701–724 chip Row
- 清理 `RetryReasonFilter` / `selectedRetryFilters` / `toggleRetryFilter`（若无其他引用）
- 保留顶栏 `PENDING_RETRY` 状态筛选与卡片原因展示

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 驻留不 unload 保留脏 KV | resetLlmSession 强制；OOM 仍 unload |
| GPU native patch 与 upstream 冲突 | 最小 patch + setup 脚本 |
| 全能力 QA 耗时长 | 分阶段 smoke gate |
| perf 调参引入回归 | stability 先绿再 perf task |

## Migration Plan

1. RED：驻留 retry、失败文案、GPU prefix 单测
2. GREEN：LlmTaskRouter + mnn_jni + Embedding
3. GPU crash native 根修
4. perf 调优
5. UI chip 移除
6. 版本 + 文档
7. smoke → full QA

## Open Questions

- （无 — STOP_2 已关闭）

## 测试覆盖图（Phase 4 eng-review）

| 层级 | 覆盖 | 缺口（Phase 5 须补） |
|------|------|---------------------|
| Unit | `ResidencyRetryUnloadPolicyTest`、`OnDeviceFailureMessageTest`、`GpuPrefixCachePolicyTest`（Task 0） | `generation_busy` 等待策略单测 |
| Unit | 既有 `ForcedTier*` / `EmbeddingBackendPolicy*` | JNI/GPU crash 无单测 → manual-qa + tombstone |
| Integration | `autotest-ai.sh` smoke → all | 播客/分流等 all 项真机 |
| Manual | `manual-qa.md` 驻留/GPU/Embedding/多能力 | forced GPU 必测（stop2-d-3） |

**实施顺序约束（审计修订）**：Task **3 GPU 根修** 须在 Task **8.1 smoke** 含 forced GPU 抽测前完成；perf Task 4 严格在 Task 1–3 GREEN 后。

## 根因与验证计划（Phase 4 investigate）

| 根因 | 验证方式 | 通过标准 |
|------|----------|----------|
| retry 链强制 unload 无视驻留 | logcat `unload_skipped` / 无 `unload` after 收藏失败 | 驻留 ON 连续 3 次失败仍 `isLoaded()` |
| 空输出误导文案 | unit + autotest fav_tags | 无「请检查模型部署」于空输出路径 |
| GPU warmup SIGSEGV | forced Vulkan/OpenCL load | 无 tombstone；进程存活 |
| GPU prefix cache | unit GpuPrefixCachePolicy + daily chunk GPU 回落 | generate 成功或 graceful fallback |
| Embedding gate silent fail | semantic search 端侧 + prevec lane | 无永久「准备中」 |

## 统一审计报告

> 分支：main | 更新：2026-06-24 | 阶段：CEO + plan-design-review(轻) + eng-review + investigate（跳过 0A/0B/2A）

### 一句话结论

**可实施**：平台级共享栈 + Embedding + GPU native 根修的方向正确，与 STOP_2 决策一致；须在 Phase 5 对 **GPU 根修** 与 **15+ safeUnload 调用点** 做系统性改造，smoke 不得早于 GPU 抽测。

### 阶段状态

| 阶段 | 状态 | 备注 |
|------|------|------|
| 0A office-hours | SKIP | 问题与方案已清晰 |
| 0B health | SKIP | unit test 基线 BUILD SUCCESSFUL |
| 1 CEO | DONE | 全能力修复对齐用户主诉；1.4.6.18 patch 版本合理 |
| 2A design-consultation | SKIP | 无新设计系统 |
| 2B plan-design-review | DONE_WITH_CONCERNS | 删 chip 合规（不动边距）；卡片原因文案仍可见 |
| 3 eng-review | DONE_WITH_CONCERNS | D1 须明确 OOM/槽位切换判定 API；safeUnload 须集中门控非散点改 |
| 4 investigate | DONE | explore-notes 根因链成立；收藏为样例非范围上限 |

### 你已确认的决定

- 全 AI 能力 + Embedding；驻留 resetSession 不 unload
- GPU native 根修 only；stability + perf 同 change
- 分阶段 QA；必改失败文案；移除待重试 chip

### 待你决定（→ stop4-d-*）

- [x] **stop4-d-gpu-patch**：`confirm` — 接受 upstream MNN 最小 patch + rebuild，禁止 warmup skip ship
- [ ] **stop4-d-oom-detect**：待用户选定 D1 三类 force unload 策略

### 专业修改摘要

1. **tasks.md**：明确 Task 3 先于 smoke 含 GPU；Task 4 perf 依赖 1–3
2. **design D1**：补充 OOM/槽位切换须走显式分支，禁止隐式猜测
3. **spec**：已覆盖驻留/GPU/Embedding；与 proposal 一致

### 明确不做（NOT in scope）

- GPU warmup skip / 隐藏 forced GPU
- androidTest；MNN 3.6 再升级
- 仅修收藏的单能力 patch

**VERDICT:** 可实施（需 Phase 5 落实 GPU 根修与 safeUnload 集中门控；stop4-d 两项可 accept-risk 默认推进）

