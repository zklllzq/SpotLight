---
type: Change Design
title: Design — v14718-agp-compose-coil-bump
description: Split-batch toolchain bump with STOP_2 hard gates.
tags: [req-to-deliver, design, phase-3]
timestamp: 2026-08-22T09:15:00+08:00
change: v14718-agp-compose-coil-bump
surface: no-ui
req-deliver-change: v14718-agp-compose-coil-bump
version-bump-authorized: true
visual-preview-enabled: false
---

## Context

独立分支升级 Android 构建工具链与 Compose/Coil，版本升至 1.4.7.18。无新 UI surface。STOP_1/2 已锁定：force 跟 BOM、KGP 2.4.10 接受 out-of-matrix、baselineprofile 先留 alpha07、**拆批交付**、七项 must-fix 门禁。

## Goals / Non-Goals

**Goals**

- 批次 A 后：AGP 9.3.1 + Gradle 9.5.0 下 `:app:assembleDebug` 绿（BOM/Coil/版本仍为旧钉）
- 批次 B 后：BOM 2026.08.00 + Coil 3.5.0 + 1.4.7.18/14718；`assembleDebug`+`assembleRelease` 绿；玻璃门禁全过
- 文档写清 KGP×AGP 矩阵风险

**Non-Goals**

- Haze→beta、Backdrop 再升、液态玻璃视觉改版
- 改 chip/弹窗尺寸；关 Haze / tint-only / 拆形变
- 默认升 KGP（仅编译硬失败时 STOP 再 Ask）
- 一次 PR 混交 A+B 且无批次门禁

## 项目记忆合规

同 proposal 表；实现触禁区 → Phase 5 STOP。

## Decisions（含 STOP_2 硬门禁）

### D0 — 拆批（stop2-d-6 · 立项锁定）

| 批次 | 内容 | 进入下一批前提 |
|------|------|----------------|
| **A 工具链** | AGP 9.3.1、Gradle 9.5.0；KGP 不动；不改 BOM/Coil/version | `:app:assembleDebug` 成功 |
| **B 库+发版** | BOM、Coil、activity-compose force 对齐、version 1.4.7.18/14718、README/UPGRADE、全回归含 Release | A 前提已满足 |

同分支顺序落地；tasks 按 A→B 编号；禁止跳过 A 门禁直接改 BOM。

### D1 — 钉点矩阵

| 组件 | 批次 | 目标 |
|------|------|------|
| AGP | A | 9.3.1 |
| Gradle Wrapper | A | 9.5.0 |
| KGP / Compose Compiler plugin | A（保持） | **2.4.10**（out-of-matrix vs AGP 完整支持≤9.1.0） |
| Compose BOM | B | 2026.08.00 |
| Coil3 | B | 3.5.0 |
| activity-compose force | B | 对齐 BOM 解析版本 |
| versionName / versionCode | B | 1.4.7.18 / 14718 |

### D2 — 失败停机（stop2-d-1）

| 失败类 | 定义 | 动作 |
|--------|------|------|
| **编译红** | `:app:assembleDebug` /（B 阶段）`assembleRelease` / 必跑 unit test 任务失败 | STOP 交付；向前修或 Ask；禁止整文件 restore（mem-042）；报告须标 `compile-red` + 批次 |
| **运行时红** | 真机玻璃冒烟失败，或门禁单测失败 | STOP；报告 `runtime-red`；禁止视觉降级换绿 |

### D3 — 玻璃回归（stop2-d-2）缺一不可（批次 B）

1. 单测（真实类名）：
   - `AnrNoDegradeVisualMotionRegressionTest`
   - `LiquidGlassBlurBackendAnrRegressionTest`
   - `InteractiveChromePressBlurNoTintOnlyRegressionTest`
   - `UnifiedTagPressTransformRegressionTest`
   - `UnifiedDialogWidthRegressionTest`
2. 真机：液态玻璃 **方案 B 与方案 C** 各冒烟（顶栏/底栏/弹窗/按压）
3. 缺任一项 → 不得宣称 Phase 5/6 通过

### D4 — duplicate R（stop2-d-3）

1. 批次 B：先按 BOM 对齐 `force("androidx.activity:activity-compose:<bom-aligned>")`
2. 仍 duplicate R → **扩大**到 lifecycle-compose exclude 链与依赖树，继续向前修
3. 不得削弱玻璃采样绕过

### D5 — Release/R8（stop2-d-4）

- 批次 B **必做** `:app:assembleRelease` 成功
- minify 跟从现有 release 配置；不得擅自关 minify（除非 Ask）

### D6 — 文档（stop2-d-5）

UPGRADE 1.4.7.18 块必须含 AGP/Gradle/BOM/Coil/版本钉点，以及明确句：

> KGP 2.4.10 官方完整支持 AGP 上限为 9.1.0；本版使用 AGP 9.3.1，属超出完整支持表、已知接受风险。

并注明本版为 **拆批**（先工具链、后 BOM/Coil）。

### D7 — 禁视觉降级硬门禁（stop2-d-7）

写入 tasks 与 manual-qa：违反 mem-076/087（关 Haze / tint-only / 拆按压形变）→ **不通过**，无「临时降级后续再加」例外。

### D8 — baselineprofile

主路径以 `:app` 绿为准；macrobenchmark/profile 失败记入 manual-qa，可 Ask 升插件；**不**作为关玻璃理由。

## Risks

| 风险 | 缓解 |
|------|------|
| KGP×AGP out-of-matrix | D2；文档 D6；拆批使 A 阶段先暴露 |
| Compose 1.12 × 旧 Haze/Backdrop | D3；归因落在 B |
| force 与 BOM 仍冲突 | D4 |
| R8 | D5 |

## Migration Plan

- 仅 `feature/v14718-agp-compose-coil-bump`
- 合并 main 前：A+B 全部门禁 + 真机 B/C
- 用户侧：常规覆盖安装；无 DB 迁移

## 视觉预览

`surface: no-ui` → 跳过 mockup / Canvas（`visual-preview-enabled: false`）。

## 代码健康基线（Phase 4 · 0B · 只读）

> 分支：`feature/v14718-agp-compose-coil-bump` · 采样：2026-08-22 · **未改业务源码**

| 项 | 现状 | 备注 |
|----|------|------|
| AGP | 9.1.1 | 目标 9.3.1（批次 A） |
| Gradle Wrapper | 9.3.1 | 目标 9.5.0（批次 A；与 AGP 9.3 配套） |
| KGP | 2.4.10 | 保持；超出完整支持表 |
| Compose BOM | 2026.02.00 | 目标 2026.08.00（批次 B） |
| Coil3 | 3.4.0 | 目标 3.5.0（批次 B） |
| activity-compose force | 1.12.3 | 批次 B 须对齐 BOM 解析版 |
| Haze / Backdrop | 2.0.0-alpha03 / 2.0.0 | **本 change 不升** |
| version | 1.4.7.17 / 14717 | 目标 1.4.7.18 / 14718（批次 B） |
| Release minify | `isMinifyEnabled=true` + shrinkResources | Release/R8 门禁有实质意义 |
| Daemon JVM | toolchain **21**（`gradle-daemon-jvm.properties`） | 实现/文档须写清；勿假设仅 JDK 17 即可跑 daemon |
| 五件套回归单测 | 类文件均存在于 `ui/unified` | FQCN 与 tasks 一致 |
| gstack 复合分 | **不适用**（栈为 Android/Gradle，非 JS typecheck/lint 默认栈） | 本基线以钉点+门禁可执行性代替 0–10 复合分 |

**3 条建议（只读）**

1. UPGRADE 写明 Daemon JVM 21（已有 toolchain 文件），避免贡献者只装 JDK 17 踩坑。  
2. 批次 A 绿后再动 BOM，避免把 AGP 问题误判成 Compose 回归。  
3. `:macrobenchmark` / baselineprofile 失败记已知项，不挡主 APK（已有 D8）。

## 统一审计报告

> 分支：`feature/v14718-agp-compose-coil-bump` | 更新：2026-08-22T09:20:00+08:00  
> 本轮阶段：`skip-0a` · `run-0b` · `run-1-ceo` · `skip-2-design` · `run-3-eng` · `skip-4-investigate`

### 一句话结论

拆批工具链升级范围清楚、门禁与记忆禁区对齐；**可以准备实施**，建议先把「Daemon JVM 21 写入 UPGRADE/tasks」补进 plan 再 Apply。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | 跳过 | 问题已清 |
| 0B health | DONE_WITH_CONCERNS | Android 钉点基线已采；无 JS 复合分；Daemon JVM 21 需文档化 |
| 1 CEO | DONE | 范围/拆批/禁区/版本授权一致；无扩 scope 压力 |
| 2A/2B design | 跳过 | `no-ui`；视觉预览关闭 |
| 3 eng-review | DONE_WITH_CONCERNS | Release minify 开着；force/R、五单测路径 OK；建议补 JVM 文档 task |
| 4 investigate | 跳过 | 非缺陷根因单 |
| Memory 合规 | **PASS** | 未触 mem-076/087/003/042/083；玻璃双后端与禁降级已写死 |

### 你已确认的决定（沿用 STOP_1/2/3）

- force 跟 BOM；KGP 2.4.10 接受 out-of-matrix；baselineprofile 先留 alpha07  
- **拆批** A→B；Release/R8 必验；UPGRADE 写矩阵风险；禁视觉降级硬门禁  
- surface=`no-ui`；视觉稿跳过  

### 待你决定 → 已确认（STOP_4 Ask）

| ID | 决定 |
|----|------|
| `audit-d-jvm-doc` | **`write-jvm-doc`** — tasks §5.2 + UPGRADE 写明 Daemon JVM 21 |
| `audit-d-health-section` | **`keep-health`** — 保留上文「代码健康基线」 |
| `stop4-gate` | **`prep-apply`** |

### 专业修改摘要（已落地）

- tasks §5.2：UPGRADE/README 增加 Daemon JVM 21 / `gradle/gradle-daemon-jvm.properties`  
- 无架构重写；无 UI；不升 Haze/Backdrop  

### 明确不做（NOT in scope）

- 升 Haze/Backdrop；改玻璃语义；改 chip/弹窗几何；默认升 KGP；关 minify「换绿」；视觉降级换绿  

**VERDICT:** 可实施 → 已选 `prep-apply`；待 `dev-gate` 确认是否 `start-apply`
