## ADDED Requirements

### Requirement: Favorite tasks survive leaving an article

当一篇文章的 AI 收藏任务已在执行或已入队时，用户为另一篇入队收藏并稍后离开文章，系统 MUST 在任务列表中保留上一篇任务，且 MUST 仍执行该任务（除非用户取消或能力被禁用）。离开文章页 MUST NOT 取消收藏任务。

#### Scenario: Previous article remains listed

- **WHEN** 文章 A 的收藏任务运行中，用户打开文章 B 并入队收藏，停留后离开
- **THEN** 任务列表 MUST 仍能找到 A 的收藏任务
- **AND** A 的任务 MUST 不被仅因离开页面而 `taskCancelled`

#### Scenario: Queue is visible before UI claims running

- **WHEN** 收藏任务被启动
- **THEN** 协调器 MUST 在将该任务标为用户可见的排队或执行态之前完成入队
- **AND** 系统 MUST NOT 仅用全局单旗标 `favoriteAutoSummaryGenerating` 代表多篇任务

### Requirement: Favorite orchestration uses the shared lease

收藏任务的排队与执行 MUST 经 `ForegroundTaskExecutor` 统一租约。实现 MUST NOT 按 `taskType` 为收藏单独开旁路或特判取消逻辑。

#### Scenario: No favorite-only cancel bypass

- **WHEN** 检查收藏入队、取消、租约等待代码
- **THEN** MUST NOT 出现仅匹配收藏 `taskType` 的取消或摘队旁路
- **AND** 等待与中止 MUST 走与其它前台任务相同的租约 API
