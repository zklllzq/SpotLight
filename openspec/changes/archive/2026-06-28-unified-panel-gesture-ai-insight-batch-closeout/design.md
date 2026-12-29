# Design

## UnifiedPanel gesture

- `rememberUnifiedPanelDisplayFraction`：`snapTo(sheetFraction)` 使 scrim/blur 跟手。
- 正文 `nestedScroll` + `draggable` 吸收垂直拖拽，避免 LazyColumn 驱动 BottomSheet 收起。
- 把手：`VelocityTracker` + `unifiedPanelHandleReleaseShouldExpand`；`confirmValueChange` 拦截 Hidden 并 `sheetState.show()`。

## AI insight batch history

- `runAiInsightBatchWorker` 收尾在 `NonCancellable` 写历史。
- `shouldWriteAiInsightBatchHistory` 取消时计入 `processedLinkCount`。
- 抽取 `BatchForegroundInferenceHistory` / `BatchForegroundInferenceHistoryWriter` 供复用。

## Panel coordinator

- `PanelCoordinatorViewModel` 暴露 `readLinks`；`AiInsightScopePanelContent` 传 `isRead`。
