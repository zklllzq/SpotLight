## 1. Foreground lease core

- [x] 1.1 RED: `ForegroundTaskExecutorLeaseTest` / `ForegroundTaskExecutorDependencyChainTest`
- [x] 1.2 GREEN: `ForegroundTaskExecutor` + coordinator lease API
- [x] 1.3 GREEN: unified `blocksSameForegroundLane`（任意前台互斥）

## 2. Cloud / on-device entry wiring

- [x] 2.1 GREEN: `LlmTaskRouter` reportCloudTask + 消灭裸 HTTP
- [x] 2.2 GREEN: `OnDeviceTaskQueue` worker `ensureTurnOrHeld`
- [x] 2.3 GREEN: `SummaryHelper` / 速览 batch / AI 搜索 / 播客

## 3. Dependency injection

- [x] 3.1 GREEN: `HomeViewModelDependencies.foregroundTaskExecutor`
- [x] 3.2 GREEN: `SummaryHelper` inboxTriage + vectorStore + embedding 注入

## 4. Delivery

- [x] 4.1 BUILD: `./gradlew :app:compileDebugKotlin :app:testDebugUnitTest`（llm 包）
- [x] 4.2 QA: debug 真机 log `lease_granted`/`lease_released` 串行；installDebug + installRelease
- [x] 4.3 README / UPGRADE 刷新（无版本 bump）
- [x] 4.4 openspec sync + archive + project-memory + OKF + graphify + git commit
