# tasks — upgrade-mnn-360

> TDD：RED → GREEN → BUILD → QA → 本 task 完成。Mobile QA：`installDebug` + manual-qa（禁 androidTest）。
> **Phase 5 策略**：`sync-tasks-from-code`（STOP_4 决策）；post-audit 真机修复纳入 §7。

## 0. 基线与迁移单测

### Task 0.1: 五档 legacy 迁移

- [x] **RED**：`ForcedTierMigrationTest` — 旧 2→3 OpenCL、旧 3→4 CPU、0/1 不变
- [x] **GREEN**：`OnDeviceLlmDataStore` migration + `coerceIn(0,4)` + export/import
- [x] **BUILD**：`:app:testDebugUnitTest` — BUILD SUCCESSFUL 2026-06-24
- [x] 本 task 完成

### Task 0.2: 自动档顺序单测

- [x] **RED**：`LlmTaskRouterAutoFallbackOrderTest` — Main auto 顺序 OpenCL 在 Vulkan 前
- [x] **GREEN**：`LlmTaskRouter.loadModelAutoFallback` 按 design D2
- [x] **BUILD**：unit test 绿
- [x] 本 task 完成

### Task 0.3: 配置 export/import 五档往返

- [x] **RED**：`ConfigExportImportLlmSettingsRoundTripTest` — capability_forced_levels 0–4 + embedding 五档
- [x] **GREEN**：export/import 保留五档值
- [x] **BUILD**：unit test 绿
- [x] 本 task 完成

### Task 0.4: coerceIn(0,3) / 0..3 扫尾

- [x] **GREEN**：`OnDeviceLlmDataStore`、`LlmTaskRouter`、`LlmSettingsViewModel`、`AiCapabilitySettingsScreen` 等至 0..4
- [x] **BUILD**：compile + 0.1 迁移测仍绿
- [x] 本 task 完成

## 1. MNN 3.6.0 构建链

### Task 1.1: setup-mnn-llm.sh 升级

- [x] **GREEN**：tag 3.6.0；KleidiAI sentinel；注释/echo 同步
- [x] **GREEN**：`scripts/patches/mnn-llm-encoder-3.6.0.patch` + auto-apply
- [x] **BUILD**：`setup-mnn-llm.sh --rebuild` 成功（manual-qa Phase A 证据）
- [x] 本 task 完成

### Task 1.2: Gradle 与 native 链接

- [x] **GREEN**：`app/build.gradle.kts` syncMnnJniLibs + APK libMNN SHA guard
- [x] **BUILD**：`./gradlew :app:assembleDebug` — BUILD SUCCESSFUL 2026-06-24
- [x] **BUILD**：vendor `lightspot/mnn-3.6.0` + fork `cancel_check` 修复
- [x] 本 task 完成

## 2. Main 五档路由

### Task 2.1: 强制档 2/3/4

- [x] **RED**：`ForcedBackendTier` + `ForcedTierBackendReuseTest`
- [x] **GREEN**：`LlmTaskRouter.ensureEngineLoaded` when 分支 0–4
- [x] **GREEN**：强制 GPU 失败 → CPU + Toast
- [x] **BUILD**：compile + unit test
- [x] 本 task 完成

### Task 2.2: UI 五档

- [x] **GREEN**：`AiCapabilitySettingsScreen.forcedLevelLabel` + 菜单 0..4
- [x] **GREEN**：`LlmSettingsViewModel.setForcedLevel` coerce 0..4
- [x] **BUILD**：`:app:compileDebugKotlin`
- [x] 本 task 完成

### Task 2.3: 推理标签

- [x] **GREEN**：`InferenceBackendLabels` / `InferenceTaskState` 区分 GPU (OpenCL) / GPU (Vulkan)
- [x] **BUILD**：compile
- [x] 本 task 完成

## 3. Embedding 五档

### Task 3.1: DataStore + UI

- [x] **GREEN**：`EmbeddingBackendMode` 五档 + `LlmSettingsScreen` 菜单
- [x] **BUILD**：compile
- [x] 本 task 完成

### Task 3.2: EmbeddingBackendPolicy + strict GPU

- [x] **RED**：`EmbeddingBackendPolicyFiveTierTest`
- [x] **GREEN**：Policy + native load 顺序（auto：NPU→OpenCL→Vulkan→CPU）
- [x] **GREEN**：strict GPU 失败语义 + NPU 探针
- [x] **BUILD**：unit test 绿
- [x] 本 task 完成

## 4. 版本号更新

- [x] 核对并写入 **1.4.6.17 / 14617**（`app/build.gradle.kts`）
- [x] **BUILD**：assembleDebug 产物版本一致
- [x] 本 task 完成

## 5. README 与 UPGRADE 刷新

- [x] UPGRADE：**1.4.6.17**（MNN 3.6.0、五档、Embedding NPU 说明）
- [x] README：MNN 3.6.0 + 五档 + 构建说明
- [x] 自检：与实现一致
- [x] 本 task 完成

## 6. QA sign-off

- [x] **QA Phase A**：setup rebuild + assembleDebug smoke（manual-qa 已勾）
- [x] **QA Phase B**：manual-qa 已填（**不做 autotest**；真机 log + unit test + 代码核对；GPU 强制档等待补抽测见 manual-qa「遗留」）
- [x] 更新 manual-qa 状态列
- [x] 本 task 完成（accept-risk：GPU 强制档 / 部分代表能力待补，不阻断 STOP_5）

## 7. Post-audit 真机修复（STOP_4-d-3 in-scope）

### Task 7.1: libMNN / cancel_check 同步

- [x] **GREEN**：MNN fork `cancel_check` ABI 修复；`syncMnnJniLibs` + APK SHA guard
- [x] **BUILD**：Release `System.loadLibrary` 成功；`loadModelNative backend=mnn_qnn`
- [x] 本 task 完成

### Task 7.2: Decode 性能与可观测性

- [x] **GREEN**：Release `InferencePerf` + `generateWithTimeout` tokens_s 日志
- [x] **GREEN**：`power=high`（摘要/翻译/播客/短 JSON）；power 变更触发 reload
- [x] **GREEN**：FULL 模式预向量化在 `aiSummary` 窗口让位
- [x] **BUILD**：assembleRelease + 真机主题分类 ~16 t/s decode（log 2026-06-24）
- [x] 本 task 完成

### Task 7.3: Embedding CPU 路径

- [x] **GREEN**：UPGRADE 注明 QNN Embedding 3.6.0 仍不可用；用户设 CPU
- [x] **BUILD**：真机 `Embedding backend mode set to cpu` + EmbedPerf ~1.7s/条
- [x] 本 task 完成

## 测试命令

```bash
bash scripts/setup-mnn-llm.sh --rebuild
./gradlew :app:compileDebugKotlin :app:testDebugUnitTest :app:assembleDebug
./gradlew :app:installDebug   # manual-qa Phase B
```
