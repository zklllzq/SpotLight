---
type: Change Proposal
title: Proposal — v14718-agp-compose-coil-bump
description: Split-batch bump — AGP/Gradle then Compose BOM/Coil — to 1.4.7.18 on a feature branch.
tags: [req-to-deliver, proposal, phase-3, toolchain]
timestamp: 2026-08-22T09:15:00+08:00
change: v14718-agp-compose-coil-bump
surface: no-ui
version-bump-authorized: true
visual-preview-enabled: false
---

## Why

工程钉在 AGP 9.1.1 / Gradle 9.3.1 / Compose BOM 2026.02.00 / Coil 3.4.0，落后于目标矩阵。需要在独立分支升到约定钉点并发布 **1.4.7.18**，同时用硬门禁防止液态玻璃/ANR 视觉降级式「修法」。STOP_2 要求**立项即拆批**，避免一次整包升导致归因困难。

## What Changes

### 批次 A — 构建工具链（先）

- AGP **9.1.1 → 9.3.1**
- Gradle Wrapper **9.3.1 → 9.5.0**
- KGP **保持 2.4.10**（STOP_1：接受超出完整支持表 AGP≤9.1.0）
- baselineprofile **先保留 alpha07**（挂了再修，不挡主 APK）
- **本批不升** Compose BOM / Coil / versionName|Code
- 门禁：`:app:assembleDebug` 绿；编译红 → STOP（见 design D2）

### 批次 B — 运行时库 + 发版（仅 A 绿之后）

- Compose BOM **2026.02.00 → 2026.08.00**
- Coil 3 **3.4.0 → 3.5.0**（catalog 五 artifact 同钉）
- `activity-compose` **force 对齐 BOM 解析版本**（STOP_1：`align-force-to-bom`）
- versionName/Code → **1.4.7.18 / 14718**（调用明示授权）
- README + UPGRADE **新开 1.4.7.18 块**（须写 KGP×AGP 超出完整支持表）
- 门禁：Debug+**Release/R8**、玻璃 B+C、四件套+DialogWidth 单测、真机冒烟；禁视觉降级

### 明确不做

- 不升 Haze / Backdrop；不改液态玻璃功能语义；不改 chip/弹窗尺寸
- 不以关 Haze / tint-only / 拆按压形变换绿

## Capabilities

### New Capabilities

- `android-build-toolchain`：分批钉点、force/R 冲突策略、失败停机、文档、玻璃/ANR 禁降级与 Release 必验门禁

### Modified Capabilities

- （无产品 REQUIREMENTS 变更）`liquid-glass-rendering` / `image-cache-repository` 仅作回归引用

## Impact

- A：`build.gradle.kts`、`gradle/wrapper/*`；可能 `:macrobenchmark` / baselineprofile
- B：`gradle/libs.versions.toml`、`app/build.gradle.kts`（force + 版本）、README、UPGRADE
- 分支：`feature/v14718-agp-compose-coil-bump`（不直接改 main）
- 同 change / 同分支，**顺序提交**；B 不得在 A 未绿时开工

## 项目记忆合规

| 条目 | 遵守方式 |
|------|----------|
| mem-076 / mem-087 | design/tasks **硬门禁**：禁关 Haze、tint-only、拆按压形变；四件套必绿 |
| mem-003 / mem-092 | 不升/不改 Dispatch；B/C 双路径真机冒烟 |
| mem-005 | Coil 升版后仍以 ImageCacheRepository 为「已缓存」权威 |
| mem-083 | UPGRADE 1.4.7.18 **完整主题**（含 KGP 矩阵风险） |
| mem-056 | 行为不变则单测预期不变；API 弃用才改测 |
| mem-042 | 失败向前修或 Ask；禁止整文件 restore |
| mem-004 / mem-077 | 不改 chip/弹窗几何 |

## STOP_2 规矩（立项锁定）

1. 编译红 / 运行时红（门禁内）均 STOP，分别上报；不得默默降视觉过关  
2. 玻璃：方案 **B+C** + 四件套单测 + 真机，缺一不可  
3. duplicate R：先对齐 force；仍失败则扩大 lifecycle 排查（不得关玻璃）  
4. **本 change 必做 Release/R8 验证**（批次 B）  
5. UPGRADE **必须**写明 KGP×AGP 超出完整支持表  
6. **必须拆批**：先 A（AGP+Gradle），后 B（BOM+Coil+版本+文档+全回归）  
7. 禁视觉降级写成硬门禁，违反即不通过  
