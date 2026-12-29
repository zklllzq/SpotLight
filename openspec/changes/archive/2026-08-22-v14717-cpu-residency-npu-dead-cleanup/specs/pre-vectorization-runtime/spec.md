## ADDED Requirements

### Requirement: Contention policy CPU and OpenCL tiers

`NativeInferenceContentionPolicy` MUST 按 CPU / GPU(OpenCL) / NONE 判定 Embedding 与主 LLM 争用档位。仅当二者档位相同且主 LLM 已加载时，Embedding 进入 JNI 前 MUST `waitForGenerationIdle`；异档 MUST NOT 等待。预向量化是否因端侧队列让路 MUST 遵循同一同档原则（经 `PreVecWorkBlockers` 单一入口，禁散落「是否 NPU」判定）。`ContentionTier.NPU` 与 `embeddingTouchesNpu` 作为运行判定 MUST 删除或恒为不适用；不得再出现「NPU×OpenCL 异档」产品路径。

#### Scenario: Same-tier CPU waits for idle

- **WHEN** Embedding 与主 LLM 均为 CPU 且主 LLM 已加载
- **THEN** Embedding JNI 前 MUST 等待 generation idle（有界超时按既有 PreVec 超时）

#### Scenario: Cross-tier OpenCL embed and CPU LLM does not wait

- **WHEN** Embedding 为 OpenCL 且主 LLM 为 CPU（或相反）
- **THEN** Embedding 路径 MUST NOT 因主 LLM 已加载而 `waitForGenerationIdle`

## MODIFIED Requirements

### Requirement: No contention policy change

**本 change 明确修改**争用策略：自 v14710 遥测 change「不得改 Policy」的约束对本版本 **不再适用**。实现 MUST 按「Contention policy CPU and OpenCL tiers」正修 stub（含 `shouldWaitForGenerationIdleBeforeEmbedding` 与 `shouldPreVectorizationYieldToOnDeviceWork`），并保留 mem-034「单一来源」——禁止在 Gate/Scheduler 再写一套等价判定。

#### Scenario: Policy functions are corrected not left stubbed

- **WHEN** 本 change 合入
- **THEN** `shouldWaitForGenerationIdleBeforeEmbedding` MUST NOT 简化为仅 `MnnNative.ensureLoaded()`
- **AND** `shouldPreVectorizationYieldToOnDeviceWork` MUST NOT 恒为 `true` 而不看档位

### Requirement: Pre-vectorization has no NPU mode

预向量化 MUST NOT 提供 NPU 后端。运行 MUST 仅 CPU 或 OpenCL。与主 LLM 争用 MUST 走修正后的 ContentionPolicy（无 NPU 档）。端侧同时仅一个 running 的约束不变。

#### Scenario: Settings hide NPU for prevec

- **WHEN** 用户打开预向量化后端设置
- **THEN** MUST NOT 出现 NPU 项或 NPU tip

#### Scenario: Prevec yield uses tier policy

- **WHEN** 预向量化判断是否让路于端侧 LLM 队列
- **THEN** MUST 调用统一 Policy/Blockers，MUST NOT 使用已拆除的 NPU 触摸判定作为让路条件
