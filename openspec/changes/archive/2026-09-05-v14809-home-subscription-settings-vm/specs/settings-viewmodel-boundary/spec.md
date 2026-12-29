# settings-viewmodel-boundary

## Purpose

设置子页 ViewModel 边界：各设置 Screen 只订阅本页 ViewModel；Screen 禁止直读 `AppContainer`（进程门控豁免清单除外），保证可测性与架构一致。

## ADDED Requirements

### Requirement: Settings screens consume a dedicated ViewModel

每个设置子页 Screen MUST 只订阅本页 ViewModel 的 UiState/StateFlow；MUST NOT 在 Screen Composable 函数体内直接读写 `AppContainer.*DataStore` / `*Repository` / `*Coordinator`（豁免清单除外）。

#### Scenario: RSS settings screen

- **WHEN** `RssSettingsScreen` 组合
- **THEN** 源列表与增删改 MUST 经 `RssSettingsViewModel`
- **AND** Screen MUST NOT 直接调用 `AppContainer.rssSourceDataStore` 或 `AppContainer.feedRepository`

#### Scenario: Cloud LLM settings screen

- **WHEN** `CloudLlmSettingsScreen` 组合
- **THEN** DeepSeek / 火山 Key、余额、历史 MUST 经 `CloudLlmSettingsViewModel`
- **AND** Screen MUST NOT 直接调用 `AppContainer.deepSeekDataStore` 或 `AppContainer.volcEngineTtsDataStore`

#### Scenario: More settings screen

- **WHEN** `MoreSettingsScreen` 组合
- **THEN** 自动缓存 / HDR / 横屏调试 / OpenCL 预热 MUST 经 `MoreSettingsViewModel`

#### Scenario: Config import/export screen

- **WHEN** `ConfigImportExportScreen` 组合
- **THEN** 导入/导出依赖装配 MUST 经 `ConfigImportExportViewModel` + Factory 注入
- **AND** Screen MUST NOT 直接枚举 `AppContainer.*DataStore` 列表

### Requirement: Existing-VM settings screens stop direct AppContainer reads

已有 ViewModel 的设置 Screen（清理数据、AI 能力、我的画像）MUST 把仍直读 `AppContainer` 的状态/操作收进对应 ViewModel。

#### Scenario: Data cleanup auto-clean toggle

- **WHEN** `DataCleanupScreen` 显示「垃圾时自动清 mmap」开关
- **THEN** 开关状态与切换 MUST 经 `DataCleanupViewModel`
- **AND** Screen MUST NOT 直接订阅或写入 `AppContainer.onDeviceLlmDataStore`

#### Scenario: AI capability screen triggers embedding load

- **WHEN** `AiCapabilitySettingsScreen` 需要加载 Embedding
- **THEN** MUST 经 `LlmSettingsViewModel` 调用
- **AND** Screen MUST NOT 直接调用 `AppContainer.llmTaskRouter.ensureEmbeddingLoaded`

#### Scenario: My AI profile screen

- **WHEN** `MyAiProfileScreen` 组合
- **THEN** `cachedItemsFlow` / `readLinks` / `favoriteLinks` MUST 经 `MyAiProfileViewModel`

### Requirement: Settings ViewModels are Activity-scoped

设置子页 ViewModel MUST 挂在宿主 Activity 作用域，横屏切换子页 MUST NOT 丢未保存输入。

#### Scenario: Landscape switch preserves in-progress input

- **WHEN** 横屏下从 RSS 子页切到云端 Key 子页再切回
- **THEN** RSS 子页未保存的输入 MUST 保留

### Requirement: Import/export tasks survive leaving the screen

导入/导出任务 MUST 由 `ConfigImportExportViewModel` 经注入的 `appScope` + 前台 Service 持有；MUST NOT 因子页 Composable 销毁而取消。

#### Scenario: Export continues after leaving screen

- **WHEN** 导出进行中用户退出导入导出子页
- **THEN** 导出 MUST 继续
- **AND** 进度 MUST 仍由前台 Service 上报

### Requirement: Dead DeepSeek settings screen is removed

无路由的 `DeepSeekSettingsScreen.kt` MUST 删除；云端 Key 能力 MUST 只保留在 `CloudLlmSettingsScreen`。

#### Scenario: No references remain

- **WHEN** 删除后
- **THEN** 工程内 MUST NOT 存在对 `DeepSeekSettingsScreen` 的引用
- **AND** `SettingsCardRowConventionTest` 清单 MUST NOT 再包含该路径
