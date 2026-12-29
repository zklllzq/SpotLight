# app-architecture-snapshot (delta)

## MODIFIED Requirements

### Requirement: MyAiProfile ViewModel boundary

我的习惯 page MUST use a dedicated ViewModel for profile and refresh state instead of reading `AppContainer` directly from Composables. 本要求推广到全部设置子页与首页：任何 Screen Composable MUST NOT 直读 `AppContainer.*DataStore` / `*Repository` / `*Coordinator` 获取页面数据，MUST 经本页 ViewModel；仅进程门控/导航壳层调用（`setUiPerformanceProtected` / `appResumedFlow` / `ensureEmbeddingLoaded`）豁免。

#### Scenario: Screen consumes UiState

- **WHEN** `MyAiProfileScreen` is displayed
- **THEN** profile data and refresh UI state MUST be provided by `MyAiProfileViewModel`
- **AND** navigation callbacks MUST remain orchestrated at Screen layer

#### Scenario: Any settings screen consumes its own ViewModel

- **WHEN** 任一设置子页 Screen 组合
- **THEN** 页面数据 MUST 来自本页 ViewModel
- **AND** Screen MUST NOT 直读 `AppContainer` 数据层（豁免清单除外）

#### Scenario: HomeScreen consumes ViewModel slices

- **WHEN** `HomeScreen` 组合
- **THEN** 页面数据 MUST 来自 `HomeViewModel` 切片 StateFlow
- **AND** Screen MUST NOT 直读 `AppContainer` 数据层（豁免清单除外）

#### Scenario: Design documents data flow

- **WHEN** developer reads change `design.md`
- **THEN** it MUST include MyAiProfile Screen → ViewModel → DataStore/Scheduler diagram
