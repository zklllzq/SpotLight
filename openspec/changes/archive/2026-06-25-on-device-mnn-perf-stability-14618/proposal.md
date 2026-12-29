## Why

MNN **3.6.0** 与五档后端已在 **1.4.6.17**（`upgrade-mnn-360`）落地，但用户反馈 **3.6 升级后**端侧推理 **频繁失败**（3.5 时代未出现）：反复重试、误提示「检查模型加载」、模型驻留开启仍被 retry 卸载；**GPU（Vulkan/OpenCL）必现闪退**；MNN 3.6 运行时性能/功耗未达预期。

本 change 在 **不重复版本升级** 前提下，修复 **全 AI 能力**（Main LLM + Embedding）共享推理栈稳定性，结合 MNN 3.6 特性做 decode/prefill 调优，并精简推理任务列表 UI。

## What Changes

- **平台级共享栈稳定性（需求 2）**
  - `safeUnloadForRetry`：驻留 ON 时 retry 优先 `resetLlmSession`，**不 unload**；资源压力 / 非常规权重切换 / 显式 forceUnload 仍 unload（**Main↔Main Lite、LLM↔Embedding 常规多任务切换不算**）
  - `generateWithTimeout` / `MnnLlmEngine`：空输出、超时、`generation_busy` 分因处理；**全能力**失败文案不再一律「请检查模型部署」
  - `ensureEngineLoaded`：减少不必要的 reload；busy 等待/恢复策略
  - GPU 路径 prefix cache / session 与 NPU 对齐（条件分支，不影响 CPU/NPU）
  - **Embedding 栈**：`MnnEmbedding` / `EmbeddingNpuGate` / embedding JNI 纳入同一稳定性与 retry 策略
- **MNN 3.6 运行时 perf（需求 1）**
  - `mnn_jni.cpp` / `llm.cpp` patch 触点：decode/prefill、tuning cache、power/thread、warmup 策略（在稳定性验证后调参）
  - `LlmTaskRouter`：forced/power reuse、draft/lookahead 与 3.6 对齐
- **GPU crash native 根修（需求 4）**
  - 修复 `loadModelNative` GPU warmup/resize 与 `runGenerateBody` 上 Vulkan/OpenCL **必现 SIGSEGV**
  - **禁止** skip warmup / 临时禁用 forced GPU 作为 ship 方案（stop2-d-3）
- **UI（需求 3）**
  - 移除推理任务列表「待重试」分组内 `RetryReasonFilter` 横滑 chip 行；保留顶栏「待重试」状态筛选
- **版本**：`1.4.6.18` / `14618`（已授权）
- **文档**：README、UPGRADE 新块
- **QA**：分阶段 smoke（autotest 核心子集）→ full sign-off（autotest all + manual-qa）

## NOT in scope

- MNN 版本号再次升级（已是 3.6.0）
- 五档 forced level / DataStore 迁移（已在 1.4.6.17）
- 模型重新导出/转换流水线（零重导；QA 失败再抽样）
- 新增 ModelSlot
- androidTest / Espresso
- graphify update（Phase 7）
- Unified 组件边距/Chip 架构变更（需求 3 为删除 chip 行）
- GPU warmup 降级 workaround 或临时隐藏 forced GPU 档

## Capabilities

### New Capabilities

- （无 — 扩展既有 spec delta）

### Modified Capabilities

- `on-device-mnn-inference`：运行时稳定性、驻留 retry、GPU crash、perf、失败文案、Embedding 栈
- `inference-task-list-ui`（轻量）：移除待重试区原因筛选 chip

## Impact

- `app/src/main/cpp/mnn_jni.cpp`（+ embedding JNI 若需）
- `app/src/main/java/.../data/llm/LlmTaskRouter.kt`
- `app/src/main/java/.../data/llm/engine/MnnLlmEngine.kt`
- `app/src/main/java/.../data/llm/residency/OnDeviceModelResidencyController.kt`
- `app/src/main/java/.../data/llm/engine/MnnEmbedding.kt`
- `app/src/main/java/.../data/llm/prevec/EmbeddingNpuGate.kt`
- `app/src/main/java/.../ui/screens/InferenceTaskListScreen.kt`
- `app/src/test/...`（驻留+retry、失败文案、GPU 路径单测）
- `README.md`, `UPGRADE.md`, `app/build.gradle.kts`

## 版本变更

| 字段 | 当前 | 目标 |
|------|------|------|
| versionName | 1.4.6.17 | **1.4.6.18** |
| versionCode | 14617 | **14618** |

## 文档刷新

- **UPGRADE**：新块 `1.4.6.18` — 端侧稳定性、驻留 retry、GPU 修复、perf、失败文案、UI
- **README**：MNN 3.6 运行时优化与稳定性说明；QA 分阶段说明

## Mitigation

- 平台级共享栈修复一次覆盖全 `AiCapability` 端侧路径
- 分阶段 QA：smoke 通过后再 full autotest all
- GPU native 根修 + unit test 门禁；禁止 workaround ship
- 驻留 retry 保留 OOM/槽位切换 force unload 防 OOM
