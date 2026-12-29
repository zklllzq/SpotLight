# Proposal: unified-panel-gesture-ai-insight-batch-closeout

## Why

用户验收统一面板跟手遮罩/把手回弹与 AI 速览中途停止写「部分运行成功」历史；需将 stabilize 后续实现与面板手势修复一并闭环入库。

## What

- UnifiedPanel：遮罩/模糊跟手展开与收起；正文 nestedScroll 不驱动 sheet 收起；把手中途上滑松手回弹展开。
- AI 速览批量：`BatchForegroundInferenceHistoryWriter` 在取消且已有成功条目时写单条 partialSuccess 历史。
- PanelCoordinator：`readLinks` 同步至 AI 速览范围面板已读样式。
- 延续 stabilize 变更中未提交的协调器/预向量化/分流排队修复与测试。

## Capabilities

- `unified-panel-scroll-fade`（扩展面板手势与遮罩）
- `global-panel-coordinator`（readLinks）
- `ai-task-orchestration` / `inference-task-list-ui`（批量停止写历史）

## Surface

android-native

## Visual preview

visual-review-no（用户已真机验收）
