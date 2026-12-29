## Why

1.4.6.18 已修复 MNN 3.6 端侧稳定性（驻留 retry、GPU crash、失败文案）。14619 在稳定基线上交付六域增量：**有界架构**、MNN Debug 清理、端侧 perf、冷启动/流畅、**AI 画像刷新频率用户可控**、**我的习惯页**体验升级。

## What Changes

- **架构（目标 1）**
  - 新增 `MyAiProfileViewModel`；习惯页经 VM 喂参，不再直读 `AppContainer`
  - `design.md` architecture snapshot + `docs/ai-profile-integration-matrix.md` 增量
- **MNN Debug（目标 2）**
  - OP_ENCODER：Debug 保留；Release **高级设置**「允许 NPU 首次调优」默认 OFF，安全窗内才 tuning
  - **删除** attention_mode=9 全链路；ConfigImport 忽略旧键
- **端侧 LLM/Embedding（目标 3）**
  - 14618 基线上 queue/stuck/prefill-decode 微调（不重复 GPU/驻留大改）
- **冷启动/流畅（目标 4）**
  - DataStore 预热顺序等 1 项可测优化；保持 `uiPerformanceProtected` defer 链
  - 硬 KPI：autotest L4 三简报 + manual-qa 不退步
- **画像频率（目标 5）**
  - debounce 四档 + 每日 cap 四档；Scheduler 层约束云/端自动 enqueue
  - 习惯页内 `UnifiedMenuSettingRow`；ConfigExportImport 同步
- **习惯页 UI（目标 6）**
  - Unified 卡片美化；阅读行可点击 → ArticleScreen（cache miss Toast）
- **版本**：`1.4.6.19` / `14619`
- **文档**：README、UPGRADE 新块

## NOT in scope

- MNN 版本再次升级
- 全 Screen 去 AppContainer / 全 `ui/components` 迁移
- Unified/chip 边距铁律变更
- 重复 14618 GPU SIGSEGV / 驻留 retry 主修复
- androidTest / Espresso
- graphify update（Phase 7）

## Capabilities

### New Capabilities

- `ai-profile-settings`：增量刷新 debounce + 每日 cap 用户设置与 Scheduler 集成

### Modified Capabilities

- `on-device-mnn-inference`：OP_ENCODER Release 高级项；删除 mode9
- `app-architecture-snapshot`：MyAiProfile VM 边界与数据流

## Impact

- `ui/screens/MyAiProfileScreen.kt` + 新 `MyAiProfileViewModel.kt`
- `data/llm/aiprofile/AiProfileScheduler.kt` + 新/扩 DataStore
- `data/prefs/OnDeviceLlmDataStore.kt` / `ConfigExportImport.kt`
- `data/llm/LlmTaskRouter.kt` / `app/src/main/cpp/mnn_jni.cpp`
- `ui/screens/LlmSettingsScreen.kt` / `LlmSettingsViewModel.kt`
- `AppContainer.kt` / `HomeViewModel.kt` / `LightSpotApp.kt`（启动/流畅）
- `app/build.gradle.kts`、README.md、UPGRADE.md
- `app/src/test/...`（Scheduler cap、encoder 策略、VM）

## 版本变更

| 字段 | 当前 | 目标 |
|------|------|------|
| versionName | 1.4.6.18 | **1.4.6.19** |
| versionCode | 14618 | **14619** |

## 文档刷新

- **UPGRADE**：新块 `1.4.6.19` — 六域摘要
- **README**：画像频率设置、MNN 高级项、习惯页改进

## Mitigation

- revised-requirements.md 锁定边界；分 task TDD
- **Phase 6**：用户手动验收 + debug 包 logcat 分析（**不以 autotest 为门禁**；用户决策 stop4-d-1）
- mode9 删除 + import 忽略防回归
- Release NPU tuning 默认 OFF + 安全窗
