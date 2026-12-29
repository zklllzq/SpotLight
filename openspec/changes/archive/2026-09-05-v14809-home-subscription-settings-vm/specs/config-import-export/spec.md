# config-import-export (delta)

## ADDED Requirements

### Requirement: Import/export screen consumes a dedicated ViewModel

`ConfigImportExportScreen` MUST 经 `ConfigImportExportViewModel` 装配导入/导出依赖；Screen MUST NOT 在 Composable 函数体内直接枚举 `AppContainer.*DataStore` 列表。导入/导出任务 MUST 由 ViewModel 经注入的 `appScope` + 前台 Service 持有，不随子页 Composable 销毁而取消。

#### Scenario: Screen does not enumerate AppContainer stores

- **WHEN** `ConfigImportExportScreen` 组合
- **THEN** 导入/导出所需 DataStore/Repository 列表 MUST 由 `ConfigImportExportViewModel` 的 Factory 装配
- **AND** Screen MUST NOT 直接列出 `AppContainer.favoritesDataStore` 等依赖

#### Scenario: Export continues after leaving screen

- **WHEN** 导出进行中用户退出导入导出子页
- **THEN** 导出 MUST 继续
- **AND** 进度 MUST 仍由前台 Service 上报
