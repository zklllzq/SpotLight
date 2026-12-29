## Why

LightSpot 端侧推理依赖 **MNN 3.5.0**（`scripts/setup-mnn-llm.sh` + `third_party/mnn/`）。上游 **MNN 3.6.0**（2026-06）带来 ARM decode、KleidiAI 1.16、OpenCL/Vulkan/QNN 优化与 LinearAttention/kvcache 修复，可更好支撑应用内端侧 LLM/Embedding 推理。

同时，现网端侧档位 **GPU(2) 仅 OpenCL**，用户无法显式选 **Vulkan**；Embedding 设置仅 auto/npu/cpu。产品要求 Main 与 Embedding 统一为五档：**自动 / NPU / GPU（Vulkan）/ GPU（OpenCL）/ CPU**，并更新自动档回落顺序（**OpenCL 优先于 Vulkan**）。

## What Changes

- **MNN 3.6.0**：`setup-mnn-llm.sh` tag/clone/update；KleidiAI sentinel 对齐；`-DMNN_VULKAN=true` 保持；checkout 后 **auto-patch** LightSpot llm 补丁（`setOpEncoderNumberForCommit`）；patch 失败 **exit 1 阻断 BUILD**
- **五档模型**：`forced_level` 0–4 + DataStore 迁移（旧 GPU→3 OpenCL，旧 CPU→4）
- **Main 路由**：强制档 2/3 分别 Vulkan/OpenCL；强制 GPU load 失败 → **fallback CPU + Toast**；自动档 **NPU → NPU 重试 → OpenCL → Vulkan → CPU**
- **Embedding**：`embedding_backend_mode` 五档；`EmbeddingBackendPolicy` 支持 opencl/vulkan；**显式 GPU 失败 strict（不回 CPU）**
- **UI**：`AiCapabilitySettingsScreen`、`LlmSettingsScreen` 档位文案与菜单
- **版本**：`1.4.6.17` / `14617`（已授权）
- **文档**：README、UPGRADE 新块；MNN 版本与五档说明
- **QA**：分阶段 — BUILD smoke → `manual-qa.md` 全槽位/全能力 sign-off

## NOT in scope

- 模型重新导出/转换流水线变更（零重导假设；QA 失败再抽样重导）
- 新增 ModelSlot
- androidTest / Espresso
- graphify update（Phase 7）
- 改 Unified 组件边距/Chip 架构
- QNN/NeuroPilot SDK 获取文档重写（仅版本号同步）

## Capabilities

### New Capabilities

- `on-device-mnn-inference`: MNN 版本、五档后端、自动回落顺序、Embedding strict GPU 语义

### Modified Capabilities

- （Phase 7 sync 至 `openspec/specs/on-device-mnn-inference/spec.md`）

## Impact

- `scripts/setup-mnn-llm.sh`（+ patch 脚本/片段）
- `third_party/mnn/`（3.6.0 检出 + llm 补丁）
- `app/build.gradle.kts`
- `app/src/main/java/.../data/prefs/OnDeviceLlmDataStore.kt`
- `app/src/main/java/.../data/llm/LlmTaskRouter.kt`
- `app/src/main/java/.../data/llm/prevec/EmbeddingBackendPolicy.kt`
- `app/src/main/java/.../ui/screens/AiCapabilitySettingsScreen.kt`
- `app/src/main/java/.../ui/screens/LlmSettingsScreen.kt` + `LlmSettingsViewModel.kt`
- `app/src/main/java/.../data/llm/InferenceBackendLabels.kt`
- `app/src/test/...`（迁移、路由、Policy 单测）
- `README.md`, `UPGRADE.md`

## 版本变更

| 字段 | 当前 | 目标 |
|------|------|------|
| versionName | 1.4.6.16 | **1.4.6.17** |
| versionCode | 14616 | **14617** |

## 文档刷新

- **UPGRADE**：新块 `1.4.6.17` — MNN 3.6.0、五档后端、自动回落顺序、Embedding GPU strict
- **README**：MNN-LLM 3.6.0；构建说明；五档档位表；修正 Vulkan 文档与脚本一致

## Mitigation

- legacy 迁移表单测 + 首次启动 migration
- auto-patch 失败阻断 BUILD（stop2-d-6）
- phased QA：`:app:assembleDebug` + `setup-mnn-llm.sh --rebuild` smoke 后再 full manual-qa
