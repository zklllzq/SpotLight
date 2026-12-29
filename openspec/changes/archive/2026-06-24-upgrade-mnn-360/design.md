---
surface: mobile-native
req-deliver-change: upgrade-mnn-360
version-bump-authorized: true
---

## Context

Android 端侧推理栈：`setupMnnLlm` → `scripts/setup-mnn-llm.sh` → `libMNN.so` → `lightspot_mnn_jni` → `LlmTaskRouter` / `EmbeddingBackendPolicy`。

当前 MNN **3.5.0**；端侧档位 **0–3**（自动/NPU/GPU/CPU），其中 GPU 仅 OpenCL。LightSpot 在 `llm.cpp` 有 **encoder cache 补丁**（upstream 3.6.0 无）。

## Goals / Non-Goals

**Goals:**

- 升级 **MNN 3.6.0** 并通过 `--rebuild` BUILD
- 五档 UI + DataStore + export/import 迁移
- Main 自动档：**NPU → NPU 重试 → OpenCL → Vulkan → CPU**
- Main 强制 GPU 失败 fallback CPU + Toast
- Embedding 五档；显式 GPU **strict 失败**
- 版本 **1.4.6.17/14617** + README/UPGRADE
- 分阶段 manual-qa 全槽位 sign-off

**Non-Goals:**

- 默认重导全部 .mnn 模型
- androidTest
- 独立 GPU 子菜单（已决策：扩展现有档位行）

## Decisions

### D1 — 五档枚举（0–4）

| 值 | 标签 | 路由 |
|----|------|------|
| 0 | 自动 | `loadModelAutoFallback` 新顺序 |
| 1 | NPU | 强制 NPU；失败可 CPU（现逻辑） |
| 2 | GPU（Vulkan） | `setUseVulkan(true)`；失败 fallback CPU + Toast |
| 3 | GPU（OpenCL） | `setUseOpenCl(true)`；失败 fallback CPU + Toast |
| 4 | CPU | 强制 CPU |

**Legacy 迁移**：旧 2→3，旧 3→4；0/1 不变。

### D2 — 自动档回落顺序（OpenCL 优先）

```text
Main:    NPU → NPU session reset retry → OpenCL → Vulkan → CPU
Embed:   NPU → OpenCL → Vulkan → CPU  (无 NPU 时 OpenCL → Vulkan → CPU)
```

移除 Qwen3-only Vulkan heuristic；全模型统一顺序。

### D3 — Embedding 显式 GPU strict（stop2-d-4 accept-risk）

用户选 Embedding **GPU(Vulkan)** 或 **GPU(OpenCL)**：load/探针失败 → **快速失败**，提示用户切换档位，**不** silent 回 CPU。

`auto` / `npu` / `cpu` 行为按 Policy；GPU 档单独 strict。

### D4 — MNN llm 补丁 auto-patch

`setup-mnn-llm.sh` 在 fetch 3.6.0 后应用 patch（或 copy 片段）恢复 `setOpEncoderNumberForCommit` / `getOpEncoderNumberForCommit`。

**失败**：脚本 `exit 1`；Gradle `setupMnnLlm` 任务失败 → 禁止 stub 链路冒充成功。

### D5 — KleidiAI / Vulkan 构建

- KleidiAI sentinel 对齐 MNN 3.6.0（v1.16.0）
- `-DMNN_OPENCL=true`、`-DMNN_VULKAN=true` 保持
- README 修正为与脚本一致

### D6 — QA 分阶段（stop2-d-5）

1. **Smoke**：`bash scripts/setup-mnn-llm.sh --rebuild` + `./gradlew :app:assembleDebug` + `getMnnCacheVersion()` 含 3.6.0
2. **Sign-off**：`manual-qa.md` 全表（Main/Lite/Embed × 五档 × 代表 AI 能力）

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| llm patch merge 冲突 | patch 脚本 + BUILD 门禁 |
| Embedding GPU strict 用户困惑 | 明确 Toast/任务失败文案 |
| full-slot QA 耗时长 | phased gate；accept-risk 零重导 |
| 五档 export 旧备份 | import 时 mapLegacyForcedLevel 扩展 |

## Migration Plan

1. RED：forced tier 迁移 + auto order 单测
2. MNN 3.6.0 + patch + assembleDebug
3. GREEN：路由 + UI + Embedding Policy
4. 版本 + 文档
5. manual-qa sign-off
6. Phase 7 sync/archive/commit

## Open Questions

- （无 — STOP_2 已关闭）

## 统一审计报告

> 分支：main | 更新：2026-06-24 | 阶段：0A 跳过 · 0B 只读 · 1 CEO · 2B 设计 · 3 Eng · 4 跳过

### 一句话结论

Plan **可实施**：MNN 3.6.0 + 五档 + 回落顺序与 STOP_2 决策一致；实施前须在 tasks 中**显式覆盖** 0–3→0–4 一次性迁移与 `ConfigExportImport` 往返，以及全仓 `coerceIn(0,3)` / `0..3` 扫尾。

### 阶段状态

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 问题与方案已在 explore-notes / STOP_2 闭合 |
| 0B health | DONE_WITH_CONCERNS | 现网 6+ 处 `coerceIn(0,3)`；tasks 0.1 覆盖 DataStore 但未列 UI/Router 扫尾清单 |
| 1 CEO | DONE | 单 change 交付 MNN+五档合理；phased QA 缓解 full-slot 风险 |
| 2B plan-design-review | DONE_WITH_CONCERNS | 三胶囊行再加第五档菜单文案变长；可接受，须防 `UnifiedMenu` 项溢出（不换布局结构） |
| 3 eng-review | DONE_WITH_CONCERNS | llm auto-patch、Embedding strict GPU 需 native 路径验证；见 tasks 补丁 |
| 4 investigate | SKIP | greenfield 升级非 bug 根因 |

### 你已确认的决定

- MNN 3.6.0 + auto-patch 失败阻断 BUILD
- 五档：自动 / NPU / GPU(Vulkan) / GPU(OpenCL) / CPU
- 自动回落：NPU → 重试 → **OpenCL → Vulkan** → CPU
- Main 强制 GPU 失败 fallback CPU + Toast；Embedding 显式 GPU **strict**
- 版本 1.4.6.17/14617；phased manual-qa

### 待你决定

- （无阻塞项；concerns 已通过 tasks 补丁纳入）

### 专业修改摘要

1. **新增 `mapForcedTierFourToFiveV14617`**（或在 `ensureMigrated` 内）：旧 2→新 3、旧 3→新 4；**禁止**把旧 2 映射到新 2（Vulkan）。
2. **tasks 0.3**：`ConfigExportImportLlmSettingsRoundTripTest` 扩展五档 + `embedding_backend_mode` 新值。
3. **tasks 0.4**：静态清单 — `AiCapabilitySettingsScreen` `0..3`→`0..4`、`LlmTaskRouter`、`LlmSettingsViewModel` 等（grep 已列 6 处）。
4. **design D4 补充**：patch 源文件建议固定为 `openspec/changes/upgrade-mnn-360/patches/` 或 `scripts/patches/mnn-llm-encoder.patch`，避免 hand-edit `third_party/mnn` 漂移。

### 明确不做（NOT in scope）

- 不改顶栏/chip 边距铁律
- 不默认重导模型
- androidTest

**VERDICT:** 可实施（concerns 已写入 tasks 0.3–0.4）
