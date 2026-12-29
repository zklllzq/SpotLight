---
type: Design Document
title: Design — v14717-cpu-residency-npu-dead-cleanup
description: Architecture for CPU-only residency and NPU dead-path cleanup.
tags: [req-to-deliver, design, phase-3]
timestamp: 2026-08-21T20:26:00+08:00
change: v14717-cpu-residency-npu-dead-cleanup
surface: android-native
req-deliver-change: v14717-cpu-residency-npu-dead-cleanup
version-bump-authorized: true
visual-preview-enabled: false
visual-preview-opt-out: user-stop3-visual-review-no
---

## Context

驻留开关今日绑定「预载 + skip idle unload」，且不区分 backend；AUTO 预载经 `loadModelAutoFallback` 仍可尝试 NPU（代码死枝）再 OpenCL。OpenCL 常驻导致发热。规格已要求 AUTO=OpenCL→CPU、无 NPU 运行时，实现未对齐。`NativeInferenceContentionPolicy` 被半拆成 stub。用户锁定：CPU-only 驻留、默认关+迁移、OpenCL 禁预载、JNI deep-delete（失败 STOP）、ContentionPolicy 本 change 正修、文档完整主题、surface android（设置文案）。

## Goals / Non-Goals

**Goals:**

- 驻留仅 CPU；默认 false + 升级 migrate true→false
- OpenCL/将落 OpenCL：不预载、不 skip unload
- 预载仅 CPU forced load
- NPU Kotlin/JNI 死路径清理；安静窗通用化保留 20s/45s
- ContentionPolicy 可测同档争用
- 设置文案；Home 刷新跟 effective CPU residency
- 1.4.7.17 + README/UPGRADE 全主题

**Non-Goals:**

- 视觉/玻璃/按压降级
- 恢复 NPU 推理
- 新设置页/新导航
- androidTest / Figma 视觉链（STOP_3 已确认 `visual-review-no`）

## Decisions

| ID | 决策 | 理由 | 备选 |
|----|------|------|------|
| D1 | `shouldSkipSummaryIdleUnload` 增加 **loaded/effective backend==CPU** 条件 | 发热主因是 OpenCL 不卸 | 关总开关（用户要保留 CPU 收益） |
| D2 | 预载前：若 MULTI_SUMMARY 有效档为 OpenCL 或 AUTO 且设备 OpenCL 可用 → **跳过预载**；否则 `ensureEngineLoaded(..., forced=CPU)` | STOP `block-all-preload` + `force-cpu-only` | 仍预载 CPU 给 OpenCL 用户（已否决） |
| D3 | DataStore 默认 false + 一次性迁移写盘 false | STOP `migrate-false` | 仅改默认（存量仍 true） |
| D4 | JNI：**尽量删除** NPU 符号/分支；删不干净或链接失败 → **STOP Ask**，禁止静默降级 | STOP `must-deep-or-stop` | explicit-reject（已否决为默认） |
| D5 | `OnDeviceNpuBackgroundGate` → 通用安静窗（改名）；逻辑 20s/45s 保留 | 命名误导；冷启动/推理后仍需错峰 | 删除安静窗（会伤首屏） |
| D6 | ContentionPolicy：同档（CPU-CPU / GPU-GPU）且 LLM loaded 才 wait idle / yield；异档不 wait | mem-034；修 stub | 恒 true yield（现状） |
| D7 | Home skip refresh：`follow-effective-cpu` = skip 仅当 residency 开 **且** skipIdleUnload 因 CPU 生效 | 避免 OpenCL 用户开关误绑刷新 | follow-switch / never-skip |
| D8 | mmap `npu/` + 无用 NPU 键：升级清理 | STOP `cleanup-in-change` | 仅无视 |
| D9 | surface=`android-native`（由 STOP_1 `mobile-native` 映射） | Android 应用 | iOS |

## Risks / Trade-offs

| Risk | Mitigation |
|------|------------|
| deep-delete 半拆闪退 | 分阶段删 + 守卫单测；失败 STOP 不装包 |
| 迁移关开关 → CPU 用户冷启动变慢 | 文案说明；用户可再开 |
| Policy 修错拖慢 PreVec | 单测锁异档不 wait、同档 wait |
| 误伤 OpenCL cache | 禁止清 opencl mmap；仅 npu 桶/键 |
| mem-076 误读为可砍视觉 | tasks + ANR 回归单测仍跑 |

## Migration Plan

1. versionCode 升至 14717 时：`setModelResidencyEnabled(false)` 若曾为 true；清 NPU garbage/tuning 键；清 mmap `**/npu`（保留 opencl/cpu）
2. 发布说明：默认关、仅 CPU 常驻、OpenCL 推理后会卸载
3. Rollback：无自动回滚；用户可再开开关（仅 CPU 生效）

## Open Questions

（已关闭）STOP_3：`android-native` + `visual-review-no` 已确认。

## 审计补强决策（Phase 4 · HOLD SCOPE · STOP_4 已确认）

| ID | 补强 | 状态 |
|----|------|------|
| D10 | 抽取单一 API：`isCpuResidencyEffective()`（或等价）供 skipIdleUnload / Home / TaskQueue / 遥测共用 | **confirm** |
| D11 | 迁移一次性键（如 `MODEL_RESIDENCY_V14717_MIGRATED`），避免每次启动反复写 false | **confirm** |
| D12 | 安静窗改名目标：`OnDeviceBackgroundQuietGate`（保留 20s/45s API） | **confirm** |
| D13 | `ContentionTier.NPU`：运行路径删除；plan 解析遇 NPU 后端 → `NONE`（不 wait） | **confirm** |

## 数据流（ASCII）

```
[开关 Flow]──┐
[压力 Flow]──┼─► ResidencyController
             │      │ wantRetain = on && !pressure
             │      │ eligibleCpu = backendEffective==CPU   ◄── D1/D10
             │      ├─► skipIdleUnload = wantRetain && eligibleCpu
             │      └─► edge preload ──► preloadSummaryForResidency
             │                │ if OpenCL/will-OpenCL → skip (block-all)
             │                └─ else force CPU load
             ├─► Home.autoRefreshOnResume: skip iff isCpuResidencyEffective()
             └─► idleUnloadScheduler: skip iff shouldSkipSummaryIdleUnload()

[Embedding] × [Main LLM] ──► NativeInferenceContentionPolicy
                 same tier && LLM loaded → wait/yield
                 else → no wait / no yield-for-tier
```

## 项目记忆合规

同 proposal；design 不引入违反 high 禁区的步骤。D1–D13 均在用户 STOP / 审计防弹内。
**Memory 合规：PASS**（mem-076 仅驻留子句 override；Haze/形变/tint-only 仍禁；mem-034 Policy 正修；mem-042 半拆禁 restore；mem-087 回归单测保留）

## 视觉预览规格

已确认 `visual-review-no`：仅设置开关文案，无布局/动效变更；跳过 2B-b mockup。

## 代码健康基线（Phase 4 · 0B 只读）

| 项 | 现状 |
|----|------|
| 栈 | Android / Gradle / Kotlin；`versionName=1.4.7.16` / `versionCode=14716` |
| 相关单测已有 | `OnDeviceModelResidencyControllerTest`、`EmbeddingResidencyUnloadPolicyTest`、`NativeInferenceContentionPolicyTest`、ForcedBackend* |
| 已知债（本 change 修） | `shouldWait*` 简化为 `ensureLoaded()`；`shouldPreVectorizationYield*` **恒 true**；Home resume **仅读开关**；`loadModelAutoFallback` 仍含 NPU 死枝日志路径 |
| 复合分（本主题相关） | **5.5/10**（门控与 Policy stub 拖累；测试骨架在） |
| 建议 1 | Apply 以 Policy + skipIdleUnload RED 单测开刀（mem-056） |
| 建议 2 | D10 共享生效 API，先测后改 Home/Queue |
| 建议 3 | JNI deep-delete 单独 BUILD 门；失败 STOP 不装包 |

## 测试覆盖图（Phase 4 · eng）

| 行为 | 单测类型 | 锚点 |
|------|----------|------|
| skipIdleUnload 仅 CPU | unit | Controller + 注入 backend 信号 |
| OpenCL 不 skip / 不预载 | unit | preload 门控 + skip flag |
| 迁移 true→false 一次 | unit | DataStore prefs |
| mmap 仅清 npu 桶 | unit/guard | 路径白名单断言 |
| autoFallback 无 NPU | guard source | 无 QNN/NeuroPilot load 调用 |
| Contention 同档 wait / 异档不 | unit | PolicyTest 扩场景 |
| Home follow-effective-cpu | unit | VM 依赖注入假 Controller |
| ANR 视觉禁区未触 | regression | 既有 Anr/Haze/Tag/tint-only 四测 |
| 设置文案 CPU-only | manual-qa | Phase 6 |
| OpenCL 推理后会卸载 | manual-qa | Phase 6 + Power log |

## 统一审计报告

> 分支：main | 更新：2026-08-21T20:40:00+08:00 | 范围：ceo-eng-health | 姿态：HOLD SCOPE

### 一句话结论

计划与 STOP 决策对齐；代码侧已核实 Home 仅跟开关、ContentionPolicy 为 stub、autoFallback 仍含 NPU 死枝——按 tasks 实现即可，补强 D10–D13 后可实施。

### 阶段状态

| 阶段 | 状态 |
|------|------|
| 0A office-hours | SKIPPED（问题/方案已清晰） |
| 0B health | DONE（只读基线 5.5/10） |
| 1 CEO | DONE_WITH_CONCERNS（HOLD；待确认 D10–D13） |
| 2A/2B design | SKIPPED（无 UI 布局变更；视觉已 opt-out） |
| 3 eng-review | DONE_WITH_CONCERNS（测试图已写入；JNI STOP 门保留） |
| 4 investigate | SKIPPED（非 bug 根因调查） |

### 你已确认的决定

- CPU-only 驻留；默认关 + migrate-false；OpenCL block-all-preload；force-cpu-only 预载
- JNI must-deep-or-stop；ContentionPolicy must-fix；Home follow-effective-cpu
- mmap npu cleanup；文档 full-doc-theme；version 1.4.7.17
- surface android-native；visual-review-no；mem-076 仅 override 驻留子句

### 待你决定

（已关闭）D10–D13 均 `confirm`；`stop4-gate=prep-apply`。

### 专业修改摘要

- design：关闭 Open Questions；补 ASCII 流；健康基线；测试覆盖图；D10–D13
- tasks：3.0 D10；2.1 一次性键；4.2 禁只读开关；5.4/7.1 对齐 D12/D13

### 明确不做（NOT in scope）

- 关 Haze / 拆形变 / tint-only；恢复 NPU；新设置页；androidTest；视觉 mockup

**Memory 合规：PASS**（mem-076 override 已记录；禁区视觉未触）

**VERDICT:** 可实施（D10–D13 已确认；视觉已 opt-out）
