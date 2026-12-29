# tasks — perf-arch-ai-profile-14619

> TDD：RED → GREEN → BUILD → QA → 本 task 完成。Mobile QA：`installDebug` + manual-qa（禁 androidTest）。

## 0. 画像设置 — 单测基线

### Task 0.1: AiProfileSettings + Scheduler cap/debounce

- [x] **RED**：`AiProfileSchedulerSettingsTest`
- [x] **GREEN**：`AiProfileSettings.kt` + DataStore + Scheduler
- [x] **BUILD**：unit test 绿
- [x] 本 task 完成

### Task 0.2: ConfigImport mode9 strip

- [x] **GREEN**：ConfigImport 忽略 `debug_attention_mode_9`
- [x] **BUILD**：`ConfigExportImportLegacyFieldsTest` + round-trip test
- [x] 本 task 完成

## 1. 架构 — MyAiProfileViewModel + core 协调层

### Task 1.1: ViewModel + 架构 snapshot

- [x] **GREEN**：`MyAiProfileViewModel`；`FeedCacheWarmupCoordinator`；`UiPerformanceCoordinator`；`LightSpotArchitecture`
- [x] **GREEN**：`docs/architecture-snapshot-14619.md`
- [x] **BUILD**：compile + unit test
- [ ] **QA**：manual — 习惯页加载/空态/刷新
- [x] 本 task 完成（QA 待 Phase 6）

## 2. 画像频率 UI + 逻辑

### Task 2.1: 习惯页设置行

- [x] **GREEN**：设置行 + Scheduler 注入 + cap hint
- [x] **BUILD**：compile
- [ ] **QA**：manual
- [x] 本 task 完成（QA 待 Phase 6）

## 3. 习惯页 UI

### Task 3.1: 卡片美化 + 阅读跳转

- [x] **GREEN**：`ProfileAccentSectionCard`；阅读跳转；readLinks 及时刷新
- [x] **BUILD**：compile
- [ ] **QA**：manual
- [x] 本 task 完成（QA 待 Phase 6）

## 4. MNN — OP_ENCODER + mode9

### Task 4.1 / 4.2

- [x] **GREEN**：Release 高级项 + `NpuOpEncoderTuningGate`；mode9 删除
- [x] **BUILD**：unit + assembleDebug
- [ ] **QA**：manual
- [x] 本 task 完成（QA 待 Phase 6）

## 5. 端侧 perf / 启动（增量）

### Task 5.1: Queue / 启动微优化

- [x] **GREEN**：批内跳过 3s 间隔；Embedding defer；早期 feed warmup；刷新期 defer list replace
- [x] **BUILD**：assembleDebug + FeedRefreshUnchangedTest + FeedCacheWarmupCoordinatorTest
- [ ] **QA**：manual — 冷启动有缓存；刷新中滑动
- [x] 本 task 完成（QA 待 Phase 6）

## 6. 文档 architecture

### Task 6.1

- [x] **GREEN**：matrix + architecture-snapshot + design 对齐
- [x] 本 task 完成

## 7–9. 版本 / README / Spec

- [x] 1.4.6.19 / 14619
- [x] UPGRADE / README
- [x] spec delta（ai-profile-settings、config-import-export）

## 10. Phase 6 门禁

- [ ] `installDebug` + manual-qa 14 条 + logcat（需真机）
