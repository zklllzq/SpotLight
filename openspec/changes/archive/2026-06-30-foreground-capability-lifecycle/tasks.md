## 1. Lifecycle 架构

- [x] 1.1 新增 `ForegroundCapabilityLifecycle` + `foregroundWorkSlotForCapability`
- [x] 1.2 `ForegroundWorkResumeProvider` stop/resume 钩子 + Registry 路由
- [x] 1.3 `OnDeviceLlmDataStore` 改走 lifecycle（移除裸 evict）

## 2. Batch / PerItem

- [x] 2.1 `AiInsightBatchScheduler.stopForCapabilityDisabled` / `resumeAfterCapabilityReEnabled`
- [x] 2.2 `evictPerItemTasksForDisabledCapability` 与 batch 三卡分离
- [x] 2.3 `ForegroundTaskCapabilityGate` 入队门禁 + 依赖链过滤
- [x] 2.4 分流 `stopInboxTriageBatchForCapabilityDisabled`

## 3. Insight 数据

- [x] 3.1 `shouldReuseExistingInsight` 排除 capability_disabled stub
- [x] 3.2 `purgeCapabilityDisabledStubs` + `markRescheduleBatchPending`

## 4. 测试与 QA

- [x] 4.1 `ForegroundCapabilityLifecycleTest` + batch cancel 单测
- [x] 4.2 Release 真机 toggle：`stopForCapabilityDisabled` + re-enable `pending=25 claimed=true`（PMA120 02:55 log）
