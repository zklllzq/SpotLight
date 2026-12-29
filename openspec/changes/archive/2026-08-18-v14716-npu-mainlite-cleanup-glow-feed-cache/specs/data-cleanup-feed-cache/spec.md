## ADDED Requirements

### Requirement: Reset home feed filters after successful cleanup

资讯缓存清理**成功**后，系统 MUST 将资讯 TAB 筛选复位为全部：来源、状态、日期。复位 MUST 由 `FeedCacheCleanupOrchestrator`（或其所调用的单一清理步骤）写入筛选 DataStore（含 `SelectedSourceFilterDataStore`）并复位内存筛。清理**失败**时系统 MUST NOT 改动筛选。复位后首页 sections 缓存 MUST NOT 仍展示旧筛选切片（mem-011/012）。

#### Scenario: Success resets all three filters

- **WHEN** 清理资讯缓存成功并即将重启
- **THEN** 来源筛选 MUST 为全部来源
- **AND** 状态筛选 MUST 为全部状态
- **AND** 日期筛选 MUST 为全部日期

#### Scenario: Failure leaves filters unchanged

- **WHEN** 清理资讯缓存失败
- **THEN** 来源/状态/日期筛选 MUST 保持失败前的值
