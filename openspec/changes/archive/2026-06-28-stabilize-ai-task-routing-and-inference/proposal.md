## Why

LightSpot 的 AI 分流、AI 速览、预向量化、资讯刷新与端侧 LLM 推理共享多套调度和状态来源，导致用户看到的排队/运行状态、实际执行顺序、刷新可见性和 NPU 性能表现不一致。现在需要用统一的任务状态、优先级、运行门禁与观测基线系统性治理，避免继续以局部补丁扩大复杂度。

## What Changes

- 建立 Android 原生端 AI 任务调度权威：统一表达等待依赖、等待资源、准备中、真实执行、完成/失败/取消等状态。
- 将 AI 分流定义为高于 AI 速览的业务优先级，覆盖云端、端侧、混合场景；AI 速览等待分流时必须停留在排队分组，不得提前显示为生成中。
- 为预向量化建立可验证推进模型：前台继续时低影响但不能假运行；后台/息屏无法保活时必须有明确状态与恢复路径。
- 调整资讯刷新可见性语义：区分网络成功、缓存更新成功、列表可见更新成功；字段变化不再被 link 集合相同误判为无变化。
- 为端侧 LLM NPU prefill/decode 与连续任务稳定性建立验收基线和遥测口径，再据此调整执行策略。
- 保留既有冷启动稳定窗原则：不得 defer 后台 `refreshFeeds` 网络 fetch；只允许有边界地 defer 列表全量替换。
- 不修改版本字段。本次调用未明示版本号，版本号更新不在范围内。
- 每次 change 仍需刷新 README 与 UPGRADE，按当前版本段落去冗合并，不新开未授权版本块。

## Capabilities

### New Capabilities

- `ai-task-orchestration`: AI 任务统一状态、业务优先级、跨 backend 依赖等待与真实执行顺序。
- `pre-vectorization-runtime`: 预向量化前后台/息屏运行门禁、可验证推进、保活失败状态与恢复。
- `feed-refresh-visibility`: 冷/热启动资讯刷新启动时机、刷新成功语义、字段变化可见更新与稳定窗边界。

### Modified Capabilities

- `inference-task-list-ui`: 推理列表的排队/运行分组、AI 速览等待 AI 分流时的展示、取消和历史口径。
- `on-device-mnn-inference`: NPU prefill/decode 性能基线、连续任务稳定性、遥测与调度成本拆分。

## Impact

- Affected code:
  - `app/src/main/java/com/xmankevin/lightspot/data/llm/InferenceTaskCoordinator.kt`
  - `app/src/main/java/com/xmankevin/lightspot/data/llm/OnDeviceTaskQueue.kt`
  - `app/src/main/java/com/xmankevin/lightspot/data/llm/LlmTaskRouter.kt`
  - `app/src/main/java/com/xmankevin/lightspot/data/llm/prevec/*`
  - `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeViewModel.kt`
  - `app/src/main/java/com/xmankevin/lightspot/ui/screens/HomeScreen.kt`
  - `app/src/main/java/com/xmankevin/lightspot/data/source/FeedListCompare.kt`
  - `app/src/main/java/com/xmankevin/lightspot/native/MnnNative.kt`
  - `app/src/main/cpp/mnn_jni.cpp`
- Affected tests:
  - Coordinator/task queue ordering and status tests.
  - HomeViewModel AI 速览 batch lifecycle tests.
  - Pre-vectorization gate/watchdog/keep-alive tests.
  - Feed refresh unchanged/field-change tests.
  - MNN telemetry parsing and continuous task stability tests.
- Affected docs:
  - README and UPGRADE must be refreshed after implementation.
- Dependencies:
  - No new network downloads.
  - No model redownload.
  - No version bump unless explicitly authorized later.

## 项目记忆合规

- `mem-004 chip-layout-margins`: 本 change 不通过修改 chip padding/margin/contentPadding/行高解决推理列表状态问题；若触及推理列表 UI，仅调整任务状态、分组和文案。
- `mem-005 image-cache-authoritative`: 资讯刷新与封面可见性若触及缓存命中，必须以 Repository/DataStore 权威为准，不能只依赖 Coil 命中。
- `mem-006 feed-cover-coordinator`: 若刷新后封面状态需要通知，必须继续使用 Feed 封面单例 Coordinator，不新增双轨加载。
- `mem-007 cold-start-feed-stable`: 保留“冷启动稳定窗只 defer 列表全量替换，不 defer 后台 refreshFeeds 网络 fetch”的架构边界。
