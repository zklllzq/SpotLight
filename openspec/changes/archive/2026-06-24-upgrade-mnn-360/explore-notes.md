# explore-notes — upgrade-mnn-360（rev.3 · revise-req）

**基线**：`1.4.6.16`/`14616` → **目标**：`1.4.6.17`/`14617` | **surface**：mobile-native | **investigator**：skipped

---

## 需求（含 STOP_1 决策）

| 决策 id | 选择 |
|---------|------|
| `stop1-d-patch-strategy` | **auto-patch-in-setup** — checkout 3.6.0 后脚本自动 re-apply llm 补丁 |
| `stop1-d-vulkan` | **用户定制**：构建 Vulkan；AI 能力管理须支持用户选 **Vulkan**；端侧运行时用户选 Vulkan 时走 Vulkan；**OpenCL 同样须可选且可执行** |
| `stop1-d-model-qa` | **full-slot-retest** — 全部 ModelSlot + 各 AI 能力端侧路径重测 |
| `stop1-surface` | mobile-native |
| `stop1-gate` | revise-explore → 本 rev.2 |

核心：**MNN 3.5.0 → 3.6.0** + **GPU 后端用户可选（OpenCL / Vulkan）** + 版本/文档。

---

## 现状：GPU 后端与用户选择缺口

### AI 能力管理（`AiCapabilitySettingsScreen`）

端侧档位 `0–3`：`自动 | NPU | GPU | CPU`（`forcedLevelLabel`）。

| 档位 | `LlmTaskRouter` 实际行为 |
|------|---------------------------|
| 0 自动 | NPU →（Qwen3 试 Vulkan）→ OpenCL → CPU |
| 1 NPU | 强制 NPU，失败可落 CPU |
| **2 GPU** | **仅 OpenCL**（`setUseOpenCl(true)`，`setUseVulkan(false)`） |
| 3 CPU | 强制 CPU |

**缺口**：用户选「GPU」无法指定 Vulkan；自动模式 Vulkan 仅 Qwen3 族 heuristic，非用户显式选择。

### Embedding 设置（`LlmSettingsScreen`）

`embedding_backend_mode`：`auto | npu | cpu`（`normalizeEmbeddingBackendMode` 丢弃其它值）。**无 opencl/vulkan**。

`EmbeddingBackendPolicy` 仅 `cpu / npu(qnn|neuropilot) / auto`，不含 GPU 后端。

### Native 能力（已具备）

- `mnn_jni.cpp`：`backend_type` 支持 `cpu|opencl|vulkan|npu|neuropilot`
- `MnnNative.setUseOpenCl` / `setUseVulkan` 互斥，路由层已调用
- `setup-mnn-llm.sh`：`-DMNN_OPENCL=true` + `-DMNN_VULKAN=true`（README 写 false 为文档滞后）

---

## 建议方案（Phase 3 立项输入）

### A. MNN 3.6.0 构建链（必做）

1. `setup-mnn-llm.sh` tag → `3.6.0`；`--update`/`--rebuild` 同步
2. post-checkout **自动 re-apply** LightSpot llm 补丁（upstream 3.6.0 **无** `setOpEncoderNumberForCommit`）
3. KleidiAI sentinel 对齐 3.6.0（上游 v1.16.0）
4. `app/build.gradle.kts` + README + UPGRADE → 3.6.0 / 1.4.6.17

### B. GPU 后端用户可选（必做 — 用户 STOP_1 定制）

**推荐**：每能力新增 `gpu_backend_preference`（DataStore）：`auto | opencl | vulkan`

| UI 位置 | 变更 |
|---------|------|
| `AiCapabilitySettingsScreen` | 端侧档位旁或 GPU 子菜单：OpenCL / Vulkan / 自动（GPU 内） |
| `LlmTaskRouter.ensureEngineLoaded` | forced=2 与 auto GPU 段按 preference 设 `setUseOpenCl`/`setUseVulkan` |
| `OnDeviceLlmDataStore` | 新键 + export/import + migration |
| `LlmSettingsScreen`（Embedding） | 扩展 `embedding_backend_mode`：`opencl`/`vulkan` + Policy |
| `InferenceBackendLabels` | 卡片标签区分 GPU (OpenCL) / GPU (Vulkan) |

**互斥**：OpenCL 与 Vulkan 不可同时 true（沿用现有 native 契约）。

### C. full-slot-retest manual-qa 范围

| 对象 | 验证 |
|------|------|
| `ModelSlot.SUMMARY` Main | 摘要/翻译 + NPU/OpenCL/Vulkan/CPU 档位 |
| `ModelSlot.SUMMARY` Main Lite | 同上（若已部署） |
| `ModelSlot.EMBED` | auto/npu/cpu/**opencl/vulkan** |
| 各 `AiCapability` | 强制 GPU+OpenCL、GPU+Vulkan 各 smoke |
| MNN 升级 | `--rebuild` BUILD + `getMnnCacheVersion()`=3.6.0 |

---

## 架构（ASCII）

```text
AiCapabilitySettings / LlmSettings
  └─ DataStore: forced_level + gpu_backend_preference / embedding_backend_mode
       └─ LlmTaskRouter / EmbeddingBackendPolicy
            └─ MnnNative.setUseOpenCl | setUseVulkan | NPU flags
                 └─ mnn_jni → libMNN.so (3.6.0)
                      ↑ setup-mnn-llm.sh + llm patch
```

## 本地 MNN 补丁（仍有效）

`setOpEncoderNumberForCommit` / `getOpEncoderNumberForCommit` — 3.6.0 upstream 无；**auto-patch-in-setup** 已决策。

## MNN 3.6.0 相关收益

ARM decode、KleidiAI 1.16、OpenCL GEMM 启发式、Vulkan coopMat、QNN Qwen3.5、LinearAttention/kvcache 修复。

## 风险

| 风险 | 级别 | 缓解 |
|------|------|------|
| 范围扩大（MNN + GPU UI + 路由） | 高 | Phase 3 tasks 拆分；TDD 按层 |
| llm 补丁 merge | 高 | setup 脚本 patch 步骤 + BUILD |
| Vulkan 设备兼容 | 中 | 失败 fallback CPU + manual-qa |
| 配置 export 兼容 | 中 | 新键 optional + 默认 auto |

## STOP_2 决策落盘（rev.3）

| id | 决策 |
|----|------|
| stop2-d-1 | **must-fix** — 五档迁移表见下 |
| stop2-d-2 | **must-fix** — 强制 GPU(Vulkan/OpenCL) load 失败 → **fallback CPU + Toast**（与现 NPU 失败一致） |
| stop2-d-3 | **已定** — 自动档：**NPU → NPU 重试 → OpenCL → Vulkan → CPU**（OpenCL 优先） |
| stop2-d-4 | **accept-risk** — Embedding 显式 GPU 失败 **strict**，不回 CPU |
| stop2-d-5 | **must-fix** — **分阶段 QA**：Phase BUILD smoke → 全能力 manual-qa sign-off |
| stop2-d-6 | **must-fix** — auto-patch 失败 **exit 1 阻断 BUILD** |
| stop2-d-7 | **accept-risk** — 默认零重导；QA 失败再抽样重导 |
| stop1 UI | 五档文案：**自动 / NPU / GPU（Vulkan）/ GPU（OpenCL）/ CPU**（Main + Embedding 一致） |

### 五档枚举与 legacy 迁移（stop2-d-1）

| 新值 | 标签 | 旧值迁移 |
|------|------|----------|
| 0 | 自动 | 0 不变 |
| 1 | NPU | 1 不变 |
| 2 | GPU（Vulkan） | （新） |
| 3 | GPU（OpenCL） | **旧 2 GPU → 3**（保持 OpenCL 语义） |
| 4 | CPU | **旧 3 CPU → 4** |

`OnDeviceLlmDataStore` 迁移：`coerceIn(0,4)`；export/import 写新值；Autotest 同步。

### 自动档新回落顺序（stop2-d-3 · 已定稿）

**Main**（`loadModelAutoFallback`）：

```text
NPU → NPU 会话重置重试一次 → GPU OpenCL → GPU Vulkan → CPU
```

**Embedding**（`EmbeddingBackendPolicy` auto）：

```text
NPU(QNN/NeuroPilot) → GPU OpenCL → GPU Vulkan → CPU
```

（未知 SoC 无 NPU：OpenCL → Vulkan → CPU。OpenCL 优先于 Vulkan。）

### Embedding GPU 失败语义（stop2-d-4 · accept-risk）

用户**显式**选 GPU(Vulkan) 或 GPU(OpenCL) 时：load 失败 → **报错/任务失败**，**不**自动回退 CPU（与 Main 强制档 fallback CPU 不同）。
