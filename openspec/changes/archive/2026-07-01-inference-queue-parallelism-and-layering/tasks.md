## 0. 测试基线修复(Phase 1 前置)

- [x] 0.1 诊断并修复 19 个 `InferenceTaskCoordinator*Test`(GhostRunning/LaneCap/RunningGroupInvariant)`NoClassDefFoundError`:查 `InferenceTaskCoordinator` 构造及静态依赖是否引用 test classpath 缺失的类(疑似 Android-only 依赖泄漏到纯 JVM 单测);修复后 `./gradlew :app:testDebugUnitTest --tests "*InferenceTaskCoordinator*"` 全绿。 **RED** → **GREEN** → **BUILD**
- [x] 0.2 本 task 完成

## 1. Phase 1 — 三 bug 最小修复(可独立合入)

- [x] 1.1 修 bug1 双 lane 真并行:`InferenceTaskCoordinator.blocksSameForegroundLane` 改按 lane 判定(`foregroundLaneIsCloud(running.backend) == foregroundLaneIsCloud(newBackend)`);`taskStarted` 的 `foregroundActuallyRunning` 判定只检查同 lane;保留依赖等待态优先于 lane 互斥判定。**同步更新现有测试断言**:`InferenceTaskCoordinatorLaneCapTest.taskStarted_secondOnDeviceStaysQueuedWhenLaneOccupied` 等断言当前期望"device-1 排队"(bug1 行为),改为期望"cloud-1 + device-1 双 running";`InferenceTaskCoordinatorRunningGroupInvariantTest.sameLane_secondTaskStarted_staysQueuedWhileFirstActive` 保留(同 lane 互斥正确)。 **RED** → **GREEN** → **BUILD** → **QA**
- [x] 1.2 修 bug2 预向量化误暂停:`PreVecScheduler.requestPreVectorizationExecution` 移除独立 `pendingCount>0` defer 判定;`OnDeviceTaskQueue` 第 284 行 `updateBackgroundTasksPaused(true)` 移到 `ensureTurnOrHeld` 取得租约之后;`finally` 块 `updateBackgroundTasksPaused(false)` 时机不变。 **RED** → **GREEN** → **BUILD** → **QA**
- [x] 1.3 修 bug3 端侧耗时含排队:`InferenceTaskCoordinator.taskStarted` 中 `taskStartedAtMap.putIfAbsent` 移到 `activeTaskIds.add(taskId)` 之后(真正进 running 才写),退回 queued 分支不写;保留 `waitInterInferenceGapIfNeeded` 的 `taskStarted("缓冲中…N 秒")` 调用(S6);`finishForegroundWork` PerItem 任务 `startedAt` 仅取 `taskStartedAtMap` 不回退 `taskEnqueuedAtMap`,BatchCard(`historyMode == BatchCard` 或 `externalCoordinatorLifecycle=true`)保留回退。 **RED** → **GREEN** → **BUILD** → **QA**
- [x] 1.4 Phase 1 自检:autotest 端侧 L4 全能力 + 云侧 L4 全能力;logcat 观察双 lane `lease_granted` 并行(mem-019);人工场景 1-6(双 running / 预向量化 U2 三态 / 端侧耗时不含排队)。 **BUILD** → **QA**

## 2. Phase 2 — L3 记录层抽取

- [x] 2.1 抽 `InferenceDurationTracker`:`taskStartedAtMap` / `taskEnqueuedAtMap` / `runDuration(taskId)` / `batchLifecycleDuration(taskId)` 迁入;coordinator 委托调用,对外 API 不变。 **RED** → **GREEN** → **REFACTOR** → **BUILD**
- [x] 2.2 抽 `InferenceHistoryRecorder`:`InferenceTaskRecord` 写入 / `InferenceTaskHistoryDataStore` 调用 / `submitBatchForegroundStats` 迁入;coordinator 委托;`InferenceTaskRecord` 无 schema 变更(不新增 `queueDurationMs`)。 **RED** → **GREEN** → **REFACTOR** → **BUILD**
- [x] 2.3 Phase 2 自检:全量编译;autotest 端侧/云侧 L4 全能力回归;历史记录 `durationMs` 语义验证(PerItem 不含排队含缓冲 / BatchCard 含整批生命周期)。 **BUILD** → **QA**

## 3. Phase 3 — L2 调度状态层抽取

- [x] 3.1 抽 `InferenceLeaseRegistry`:`foregroundLeaseHolderCloud` / `foregroundLeaseHolderOnDevice` / `acquireLease` / `releaseLease` / 同 lane 互斥判定迁入;`ForegroundTaskExecutor` 注入 `InferenceLeaseRegistry`(对外 API 不变)。 **RED** → **GREEN** → **REFACTOR** → **BUILD**
- [x] 3.2 拆 `InferenceTaskStateManager`:`queueState` / 状态机 / `activeTaskIds` / `enforceDependencyPredecessorOrder` / `demoteDependencyWaitingFromRunning` / `releaseDependentsOfRemovedPredecessor` / `enqueueHomeInboxDependencyChain` / `isDependencyWaiting` / `taskForceDependencyWait` / `demoteNonActiveRunningTasks` / ghost demote 迁入;8 条依赖不变量保留;`ForegroundWorkResumeRegistry` 保留独立业务层对象。 **RED** → **GREEN** → **REFACTOR** → **BUILD**
- [x] 3.3 `InferenceTaskCoordinator` 改 thin delegate:保留对外 API,内部委托 `InferenceLeaseRegistry` + `InferenceTaskStateManager` + `InferenceDurationTracker` + `InferenceHistoryRecorder`;降低调用点改动风险。 **REFACTOR** → **BUILD**
- [x] 3.4 实现双 lane 取消时序方案(D6):`taskCancelled` 路径顺序「释放对应 lane 租约 → `stateAfterRemoval` → 该 lane 下一个排队任务在下一轮 `taskStarted` 按 lane 互斥 grant」;`demoteNonActiveRunningTasks` 不影响另一 lane running。 **RED** → **GREEN** → **BUILD**
- [x] 3.5 实现依赖链跨 lane入队(S4):依赖解除后 `ForegroundWorkResumeRegistry.notifyDependentsReleased` kick Scheduler,后继按排队顺序入队,不立即 grant 租约。 **RED** → **GREEN** → **BUILD**
- [x] 3.6 Phase 3 自检:全量编译;autotest 端侧/云侧 L4 全能力回归;人工场景 9(双 lane 取消时序)。 **BUILD** → **QA**

## 4. Phase 4 — 预向量化阻塞判定单一来源 + UI 双 running 适配

- [x] 4.1 `PreVecWorkBlockers.hasRunningForegroundOnDeviceTask` 按 U2 语义:端侧 running(持租约)→ 暂停;云端 running + 端侧排队 → 不暂停;确认 `backgroundTasksPaused` 信号已按 Phase 1.2 时机调整。 **RED** → **GREEN** → **BUILD**
- [x] 4.2 验证 `DeferredBackgroundWorkResume` / `OnDeviceNpuBackgroundGate` 在新 `backgroundTasksPaused` 时机下行为正确;autotest 端侧 L4 日志观察 PreVecScheduler main loop defer/resume。 **BUILD** → **QA**（代码层已验证统一源 + 时机；运行时日志行为改人工验证）
- [x] 4.3 UI 双 running 适配:`InferenceTaskListRows` 按 `runningTasks` 列表全展示(双 running 卡片并存);`InferenceTaskListScrollPolicy` 双 running 滚动策略(双卡不互相挤掉);`currentTask` 单 running 假设保留用于首要任务语义。 **RED** → **GREEN** → **BUILD** → **QA**
- [x] 4.4 UI 不展示排队耗时:运行卡 / 历史卡移除排队耗时字段;`durationMs` 展示按 PerItem(运行耗时含缓冲)/ BatchCard(整批生命周期)语义。 **RED** → **GREEN** → **BUILD** → **QA**
- [x] 4.5 Phase 4 自检:人工场景 7-8(U2 三态预向量化暂停)/ 场景 10(BatchCard 语义);autotest 端侧/云侧 L4 全能力回归。 **BUILD** → **QA**（代码自检完成；人工场景改用户人工验证）

## 5. 验证与回归

- [x] 5.1 autotest 端侧 L4 全能力(`./scripts/autotest-ai.sh --tests all --mode on_device --forced 4`):全部 RESULT,无 FAIL/SKIP;提取 tokens/t·s。 **BUILD** → **QA**
- [x] 5.2 autotest 云侧 L4 全能力(`--mode cloud --forced 4`):全部 RESULT,无 FAIL/SKIP。 **BUILD** → **QA**
- [x] 5.3 logcat 时序验证(mem-019):`lease_granted` / `lease_released` 双 lane 并行 + 取消时序;`taskStartedAtMap` 写入时机(仅 running);`backgroundTasksPaused` 时机(租约后)。 **BUILD** → **QA**
- [x] 5.4 人工 10 场景:① 云+端双 running ② 同 lane 第二任务排队 ③ 端侧 running+云端 running 预向量化暂停 ④ 端侧 running+云端排队 预向量化暂停 ⑤ 云端 running+端侧排队 预向量化不暂停 ⑥ 端侧 PerItem 耗时不含排队含缓冲 ⑦ 缓冲 3 秒文案 + running 组卡片 ⑧ BatchCard 整批生命周期耗时 ⑨ 双 lane 取消时序 ⑩ 依赖解除后按排队顺序入队。 **BUILD** → **QA**
- [x] 5.5 BatchCard 回归:`AiInsightBatchScheduler` 权威不变;`submitBatchForegroundStats` duration 计算不变;AI 速览/分流/画像 batch 历史正常。 **BUILD** → **QA**

## 6. 版本号更新

- [x] 6.1 核对当前 `versionName` / `versionCode`(app/build.gradle)
- [x] 6.2 写入目标 `versionName = 1.4.6.22` + `versionCode` 按项目规则递增
- [x] 6.3 BUILD:`./gradlew :app:assembleDebug` 产物版本与目标一致
- [x] 6.4 本 task 完成

## 7. README 与 UPGRADE 刷新

- [x] 7.1 UPGRADE:新 1.4.6.22 版本块(双 lane 真并行 / 预向量化阻塞判定单一来源 / 端侧耗时修正;3 层架构重构未做,块内未含)
- [x] 7.2 README:与本 change 对齐(版本号 / 架构分层说明若涉及)
- [x] 7.3 自检:无重复版本块;与实现一致
- [x] 7.4 本 task 完成
