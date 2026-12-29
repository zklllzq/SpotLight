# tasks — on-device-mnn-perf-stability-14618

> TDD：RED → GREEN → BUILD → QA → 本 task 完成。Mobile QA：`installDebug` + manual-qa（禁 androidTest）。

## 0. 基线单测

### Task 0.1: 驻留 retry 不 unload

- [ ] **RED**：`ResidencyRetryUnloadPolicyTest` — 驻留 ON + 非 OOM/非常规路径 → skip unload；**Main↔Lite、LLM↔Embedding 常规切换 → skip unload**；资源压力/forceUnload → unload
- [ ] **GREEN**：`safeUnloadForRetry` + `OnDeviceModelResidencyController` 统一策略
- [ ] **BUILD**：`:app:testDebugUnitTest`
- [ ] 本 task 完成

### Task 0.2: 失败文案分因

- [ ] **RED**：`OnDeviceFailureMessageTest` — 空输出/超时/busy/load 映射不同 message
- [ ] **GREEN**：`MnnLlmEngine` + `LlmTaskRouter.generateWithTimeout` 分因
- [ ] **BUILD**：unit test 绿
- [ ] 本 task 完成

### Task 0.3: GPU prefix cache 条件

- [ ] **RED**：`GpuPrefixCachePolicyTest` — GPU 后端禁用 prefix key；CPU/NPU 保持
- [ ] **GREEN**：`mnn_jni.cpp` `runGenerateBody` 条件分支
- [ ] **BUILD**：compile + unit test
- [ ] 本 task 完成

## 1. 共享栈稳定性（Main LLM，全能力）

### Task 1.1: safeUnloadForRetry + 驻留

- [ ] **GREEN**：引入集中门控（如 `maybeUnloadForRetry`）替代 15+ 散点 `safeUnloadForRetry()` 默认 true
- [ ] **GREEN**：retry 链调用驻留感知路径；`resetLlmSession` 路径
- [ ] **GREEN**：stage 记录 `unload_skipped` / `unload`
- [ ] **BUILD**：Task 0.1 绿 + compile
- [ ] 本 task 完成

### Task 1.2: ensureEngineLoaded / generation_busy

- [ ] **GREEN**：busy 等待策略；减少同路径无谓 reload
- [ ] **GREEN**：Main↔Main Lite 常规切换优先复用/resetSession，非轻易 unload（对齐用户多任务连续推理）
- [ ] **BUILD**：compile
- [ ] 本 task 完成

### Task 1.3: generateWithTimeout 空输出/超时

- [ ] **GREEN**：同会话重试 + 分因 failure；不误导「模型未部署」
- [ ] **BUILD**：Task 0.2 绿
- [ ] 本 task 完成

## 2. Embedding 栈（stop2-d-1）

### Task 2.1: Embedding retry / gate / 驻留

- [ ] **GREEN**：`MnnEmbedding` / `EmbeddingNpuGate` 与 Main 驻留 retry 策略一致
- [ ] **GREEN**：语义搜索端侧路径不 silent fail
- [ ] **BUILD**：compile + 相关 unit test
- [ ] 本 task 完成

## 3. GPU native 根修（stop2-d-3）

> **审计约束**：本节 GREEN 前 Task 8.1 不得声称 smoke 通过；须含 forced GPU 抽测。

### Task 3.1: load warmup SIGSEGV

- [ ] **GREEN**：`mnn_jni.cpp` GPU load warmup/resize 根修（或 upstream 最小 patch）
- [ ] **BUILD**：`:app:assembleDebug` + 真机 forced Vulkan/OpenCL load 不闪退
- [ ] 本 task 完成

### Task 3.2: GPU generate 路径

- [ ] **GREEN**：Task 0.3 GPU prefix + generate 稳定性
- [ ] **BUILD**：forced GPU 单次 generate 不 SIGSEGV
- [ ] 本 task 完成

## 4. MNN 3.6 运行时 perf（需求 1，stability 后）

### Task 4.1: decode/prefill / power / tuning

- [ ] **GREEN**：`buildRunConfigJson`、warmup、tuning cache、`LlmTaskRouter` power reuse
- [ ] **BUILD**：assembleDebug + logcat tokens_s / prefill 体感对比（相对 3.5 accept-risk）
- [ ] 本 task 完成

## 5. UI — 待重试 chip 移除（需求 3）

### Task 5.1: InferenceTaskListScreen

- [ ] **GREEN**：删除 `RetryReasonFilter` chip 行 + 无用 state/enum
- [ ] **BUILD**：`:app:compileDebugKotlin`
- [ ] **QA**：manual — 待重试分组仍显示卡片；顶栏「待重试」筛选可用
- [ ] 本 task 完成

## 6. 版本号更新

- [x] 核对并写入 **1.4.6.18 / 14618**（`app/build.gradle.kts`）
- [x] **BUILD**：assembleDebug 产物版本一致
- [x] 本 task 完成

## 7. README 与 UPGRADE 刷新

- [x] UPGRADE：**1.4.6.18**（稳定性、驻留、GPU、perf、UI）
- [x] README：MNN 3.6 运行时优化与 QA 说明
- [x] 自检：与实现一致
- [x] 本 task 完成

## 8. QA sign-off（分阶段，stop2-d-5）

### Task 8.1: Smoke

- [ ] **BUILD**：`:app:assembleDebug`
- [ ] **QA**：`./scripts/autotest-ai.sh --tests daily,fav_tags,translation --mode on_device --forced 0`
- [ ] 更新 manual-qa Phase A
- [ ] 本 task 完成

### Task 8.2: Full sign-off

- [ ] **QA**：`./scripts/autotest-ai.sh --tests all --mode on_device --forced 0`（2026-06-24 后台启动，日志 `/tmp/lightspot-autotest-full-14618-v3.log`）
- [x] **QA**：manual-qa Phase B 框架 + 单测/unit 证据 + GPU/驻留人工步骤
- [ ] 本 task 完成
