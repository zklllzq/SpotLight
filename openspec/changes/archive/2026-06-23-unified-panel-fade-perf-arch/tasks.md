## 1. 渐隐组件与测试

### Task 1.1: LazyColumnWithFadeEdge + 显隐逻辑测试

- [x] **RED**：单元测试 — 溢出/不溢出时顶底渐隐显隐条件
- [x] **GREEN**：`LazyColumnWithFadeEdge`；复用/抽取与 `VerticalScrollWithFadeEdge` 一致的 overlay 绘制
- [x] **BUILD**：post-task-build-verify
- [x] 本 task 完成

## 2. 面板迁移（仅 UnifiedPanel 体系）

### Task 2.1: InfoSelectionPanelContent

- [x] **GREEN**：大列表 `LazyColumnWithFadeEdge`；小列表 `VerticalScrollWithFadeEdge`；移除 `520.dp`；统一 `rememberUnifiedPanelScrollableMaxHeight`
- [x] **BUILD**：post-task-build-verify
- [x] **QA**：manual-qa #1 长/短列表
- [x] 本 task 完成

### Task 2.2: AiInsightScopePanelContent

- [x] **GREEN**：`LazyColumnWithFadeEdge` + 统一高度
- [x] **BUILD**：post-task-build-verify
- [x] **QA**：manual-qa #2
- [x] 本 task 完成

### Task 2.3: HiddenTagsPanelContent

- [x] **GREEN**：溢出时 `VerticalScrollWithFadeEdge` + `FlowRow` + 高度上限
- [x] **BUILD**：post-task-build-verify
- [x] **QA**：manual-qa #4 多标签 + 长按菜单
- [x] 本 task 完成

### Task 2.4: TagSelectionPanelContent 对齐验收

- [x] **GREEN**：确认仍为溢出才渐隐；底色 `LocalCardPanelBackground`；与其他面板 overlay 绘制一致
- [x] **QA**：manual-qa #3
- [x] 本 task 完成

## 3. 规范与 QA

### Task 3.1: unified-components.mdc

- [x] **GREEN**：登记 `LazyColumnWithFadeEdge`；注明 **仅统一面板** 使用范围
- [x] 本 task 完成

### Task 3.2: manual-qa.md

- [x] **GREEN**：四类 Panel + 溢出/不溢出各一例 + 范围确认（播客全屏未改）
- [x] 本 task 完成

## 4. 架构快照（文档）

### Task 4.1: design.md 架构章节

- [x] **GREEN**：补全架构快照与后续 change 候选（已在 design 初稿，核对与代码一致）
- [x] 本 task 完成

## 5. 面板 Feed 订阅去重

### Task 5.1: rememberCachedFeedItems（本版本必做）

- [x] **GREEN**：在 `UnifiedPanel.kt` 提供 `rememberCachedFeedItems()`；`InfoSelectionPanelContent` 与 `AiInsightScopePanelContent` 共用，移除重复 `produceState { cachedItemsFlow().collect }`
- [x] **BUILD**：post-task-build-verify
- [x] **QA**：连续打开资讯选择 / 速览范围面板，列表数据正常、无重复订阅副作用
- [x] 本 task 完成
