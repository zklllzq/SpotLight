# settings-viewmodel-boundary Specification

## Purpose
设置子页 ViewModel 边界：各设置 Screen 只订阅本页 ViewModel；Screen 禁止直读 `AppContainer`（进程门控豁免清单除外），保证可测性与架构一致。

## Requirements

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

### Requirement: 清偿 Screen 直读 AppContainer 既有违规

全部 Screen（含首页、文章页及列表页）SHALL 只订阅本页 ViewModel 获取页面数据；既有直读 `AppContainer` 的违规点 SHALL 在本 change 内逐页收口清偿，守卫测试违规清单 SHALL 清空；进程门控三豁免（性能保护窗、回到前台、embedding 加载触发）保持不变。

#### Scenario: 首页数据全部经 ViewModel

- **WHEN** 首页需要稍后读/分流等页面数据
- **THEN** 数据来自 `HomeViewModel` 切片，Screen 代码无任何 `AppContainer` 数据直读

#### Scenario: 文章页数据全部经 ViewModel

- **WHEN** 文章页需要仓库/缓存/主题分类等数据
- **THEN** 数据来自本页 ViewModel（或共享 VM 的切片），Screen 代码无任何 `AppContainer` 数据直读

#### Scenario: 守卫测试违规清单为空

- **WHEN** 运行 `HomeScreenSubscriptionGuardTest` 与 `SettingsScreenNoAppContainerGuardTest`
- **THEN** 两测试通过且既有违规豁免清单为空

### Requirement: One settings L2 content tree

Portrait and landscape settings L2 MUST render the same settings content composable. Portrait MUST NOT keep a second copy of twenty-odd visibility blocks for the same pages.

#### Scenario: Open data cleanup in both orientations

- **WHEN** the user opens the same settings L2 page in portrait and in landscape
- **THEN** both MUST show that page from the shared content tree
- **AND** page data MUST still come from that page's ViewModel

### Requirement: 书房主列表订阅本页 ViewModel

书房主列表 MUST 新建并只订阅本页 ViewModel。使用时长和习惯摘要卡数据 MUST 经该 ViewModel。MUST NOT 在书房主列表 Screen 里直接读写应用容器里的存储或仓库。

#### Scenario: 书房主列表组合

- **WHEN** 书房主列表组合
- **THEN** 使用时长和摘要卡 MUST 经书房本页 ViewModel
- **AND** Screen MUST NOT 直接读取应用容器里的时长存储或画像仓库

### Requirement: 书房和习惯页经本页 ViewModel 读画像里的洞察子集

书房主列表和我的习惯页 MUST 只订阅本页 ViewModel。洞察周期快照 MUST 从画像存储经该 ViewModel 读出。MUST NOT 再订独立洞察库。Screen MUST NOT 直接读取应用容器里的洞察或画像存储。

#### Scenario: 书房摘要从画像读本周洞察

- **WHEN** 书房摘要卡展示本周读过、平均深度、盲点和主题占比
- **THEN** 这些数字 MUST 经书房本页 ViewModel 从画像存储读出
- **AND** MUST NOT 再走独立洞察库

#### Scenario: 习惯页洞察从画像读

- **WHEN** 用户打开我的习惯页并切换周期
- **THEN** 洞察内容 MUST 经习惯页 ViewModel 从画像存储读出
- **AND** Screen MUST NOT 直接读取应用容器

### Requirement: 书房摘要卡顶部小字写本周我的习惯

书房摘要卡顶部小字 MUST 写「本周我的习惯」。MUST NOT 再写 AI 画像或阅读洞察。

#### Scenario: 打开书房看到摘要卡小字

- **WHEN** 用户打开书房且摘要卡已有本周洞察
- **THEN** 摘要卡顶部小字 MUST 是「本周我的习惯」
