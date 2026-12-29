# inference-task-list-ui

## Purpose

Inference task list screen: running/queued/history cards, filters, and pending-retry UX.

## Requirements

### Requirement: Pending retry section without reason filter chips

The inference task list MUST NOT show a horizontal row of retry-reason filter chips inside the pending-retry section.

#### Scenario: Pending retry tasks visible

- **WHEN** the user opens the inference task list with interrupted (pending retry) tasks
- **THEN** the pending-retry section MUST show section label and task cards only
- **AND** MUST NOT show `RetryReasonFilter` chip row below the section header

#### Scenario: Top bar pending retry filter retained

- **WHEN** the user selects「待重试」in the top status filter
- **THEN** only pending-retry tasks MUST be shown (existing behavior unchanged)

### Requirement: Dependency-waiting AI insight appears in queued group

Batch AI insight that is waiting for AI inbox triage MUST appear in the queued group, not the running group.

#### Scenario: AI insight waits for triage
- **WHEN** batch AI insight is registered while AI inbox triage is running or queued
- **THEN** the inference task list MUST show the AI insight card in the queued group
- **AND** the card MUST NOT show a generating phase such as `生成中 0/N`

#### Scenario: Dependency clears
- **WHEN** AI inbox triage reaches a terminal state and AI insight begins real generation
- **THEN** the AI insight card MAY move to the running group
- **AND** the phase MUST reflect actual generation progress

### Requirement: Queued dependency reason is visible

The inference task list MUST make dependency waiting distinguishable from ordinary resource queueing.

#### Scenario: Waiting for AI triage
- **WHEN** AI insight is queued because it is waiting for AI inbox triage
- **THEN** the card MUST expose a dependency reason such as waiting for AI triage
- **AND** the queue order MUST keep AI triage ahead of AI insight

#### Scenario: Waiting for backend resource
- **WHEN** a task is queued only because the cloud or on-device lane is occupied
- **THEN** the card MUST use a resource queueing phase distinct from dependency waiting

### Requirement: Cancelling queued AI insight does not cancel AI triage

Cancelling an AI insight task that is waiting for AI triage MUST cancel only the AI insight batch and MUST NOT cancel the AI triage task.

#### Scenario: User cancels waiting AI insight
- **WHEN** the user cancels AI insight while it is waiting for AI triage
- **THEN** the AI insight card MUST leave the active queue
- **AND** AI triage MUST continue unaffected

### Requirement: AI insight history records only terminal batch outcomes

AI insight MUST write history only for terminal batch outcomes, not for dependency-waiting registration.

#### Scenario: AI insight waits but is cancelled
- **WHEN** AI insight is registered, waits for AI triage, and is then cancelled before generation
- **THEN** history MUST record a cancellation only if existing history policy records cancelled active tasks
- **AND** it MUST NOT record a successful AI insight batch

#### Scenario: AI insight completes after waiting
- **WHEN** AI insight starts after AI triage and completes some or all items
- **THEN** history MUST reflect the actual completed, partial, failed, or cancelled batch outcome

### Requirement: Batch foreground tasks write one history card when stopped with progress

Single-card batch foreground tasks (AI insight, AI inbox triage, background pre-vectorization lanes, etc.) MUST write **one** history record when terminated after at least one sub-item completed.

#### Scenario: User stops batch AI insight mid-run
- **WHEN** the user stops AI insight after one or more articles received valid insight output
- **THEN** the system MUST write one history record with `partialSuccess` and `itemCount` / `aiInsightArticleLinks` covering completed items only
- **AND** the history detail page and AI insight scope navigation MUST use that single record
- **AND** the write MUST complete even if the worker coroutine is cancelled

#### Scenario: User stops batch AI inbox triage mid-run
- **WHEN** the user stops on-device AI inbox triage after one or more batches were committed
- **THEN** the system MUST write one history record with `partialSuccess` and `itemCount` equal to committed links
- **AND** the inference overview page MUST remain available from that history card

#### Scenario: User stops before any sub-item completes
- **WHEN** the user stops a batch foreground task before any sub-item completes
- **THEN** the system MUST NOT write a batch success history record

### Requirement: Dual running cards for cloud and on-device lanes

The inference task list MUST display all currently running foreground tasks concurrently. When both the cloud lane and the on-device lane have a running foreground task, the list MUST show two running cards at the same time in the running group. The list MUST NOT collapse dual running tasks into a single card or hide one lane's running task behind the other. The `currentTask` single-running assumption MAY be retained for primary-task semantics but MUST NOT be used to filter the running group display.

#### Scenario: Cloud and on-device running simultaneously

- **WHEN** a cloud or cloud-hybrid foreground task and an on-device foreground task are both in the running group
- **THEN** the inference task list MUST render both cards in the running group at the same time
- **AND** neither card MUST be hidden or collapsed

#### Scenario: Single running task remains unchanged

- **WHEN** only one foreground task is running on either lane
- **THEN** the inference task list MUST render that single running card as before
- **AND** the scroll policy MUST NOT reserve space for a second running card

#### Scenario: Running group scroll policy accommodates dual cards

- **WHEN** the running group contains two running cards and the queued group also has cards
- **THEN** `InferenceTaskListScrollPolicy` MUST keep both running cards visible without auto-scrolling one off-screen
- **AND** the queued group MUST remain accessible below the running group

### Requirement: Queue wait duration not displayed

The inference task list and inference task history MUST NOT display a queue wait duration field for any task. The historical `durationMs` shown to the user MUST reflect the running duration (per-item: from running-start timestamp including buffering; batch-card: full batch lifecycle) and MUST NOT show a separate queue-wait interval.

#### Scenario: Running card does not show queue wait

- **WHEN** a task card is displayed in the running or queued group
- **THEN** the card MUST NOT render a queue-wait duration field
- **AND** the card MAY show a running elapsed time computed from the running-start timestamp

#### Scenario: History card does not show queue wait

- **WHEN** a completed task record is shown in the history group
- **THEN** the history card MUST show only the total `durationMs` (running duration for per-item, lifecycle for batch-card)
- **AND** MUST NOT show a separate queue-wait duration field

### Requirement: Dual running cards stay unique

推理任务列表 MUST 允许同时展示一张正在生成的卡片和一张正在进行的 AI 搜索卡片。系统 MUST 在状态层入队与列表结构两层去掉重复 taskId。刷新 AI 搜索 MUST NOT 再插入一张相同 key 的进行中卡片。

#### Scenario: Two running cards

- **WHEN** 端侧摘要正在生成且用户开始端侧 AI 搜索
- **THEN** 进行中分组 MUST 同时出现两张卡片
- **AND** 两张卡片的列表 key MUST 不同
- **AND** 列表 MUST NOT 因重复 key 崩溃

#### Scenario: Refresh does not duplicate

- **WHEN** 用户在同一次 AI 搜索仍在进行时点刷新
- **THEN** 进行中分组 MUST 仍只有一张该搜索卡片
- **AND** 历史预览与运行态竞态 MUST 仍被去重守卫挡住

### Requirement: Foreground queue structure deduplicates task ids

The foreground queue structure binding (`toForegroundStructure`) MUST guarantee that a task id appears in at most one of the running or queued id lists. Running ids MUST be deduplicated, and queued ids MUST be filtered to remove any id that already appears in the running ids before deduplication. This is the UI-side defense against `LazyColumn` key duplication crashes when a race between state layers leaks the same id into both groups.

#### Scenario: Running and queued do not share ids

- **WHEN** the queue state contains the same task id in both `runningTasks` and `queuedTasks` due to a race
- **THEN** `toForegroundStructure` MUST NOT include that id in `queuedTaskIds`
- **AND** `runningTaskIds` MUST be deduplicated
- **AND** `queuedTaskIds` MUST be deduplicated after removing any id present in `runningTaskIds`

#### Scenario: LazyColumn keys remain unique

- **WHEN** the UI renders the foreground queue structure as a `LazyColumn` keyed by `inf_fg_$taskId`
- **THEN** no two items in the column MUST share the same key
- **AND** the binding MUST NOT throw `IllegalArgumentException: Key was already used`

### Requirement: Home feed filter motion matches inference task list policy

Home feed card list filter transitions MUST use the same motion timing as inference task list: 320ms fade+placement for newly entering items, 520ms placement-only for group moves. This requirement cross-references `feed-refresh-visibility` stable key policy.

#### Scenario: Motion spec parity

- **WHEN** feed filter animation runs
- **THEN** new enter duration MUST be 320ms
- **AND** reposition duration MUST be 520ms
- **AND** MUST match `InferenceTaskListItemAnimations` policy constants

### Requirement: Inference edit capsule uses press-only island

The inference task list edit-mode `UnifiedBottomCapsuleBar` MUST use the shared island capsule: no island until press; drag to neighbor activates on release. The screen MUST NOT build a duplicate frosted bar.

#### Scenario: Edit delete row press shows island

- **WHEN** the user presses an edit action on the inference list capsule
- **THEN** the island MUST appear on that slot and the bar MUST still be `UnifiedBottomCapsuleBar`

### Requirement: CPU backend tag uses a distinct icon

Inference task backend tags MUST distinguish CPU from the generic on-device tag. CPU / `mnn_cpu` MUST use `Icons.Outlined.DeveloperBoard`. The generic on-device tag MUST keep Memory. GPU / OpenCL MUST keep Speed.

#### Scenario: CPU task is not the Memory icon

- **WHEN** a history or running card shows a CPU or `mnn_cpu` backend tag
- **THEN** the icon MUST be `DeveloperBoard`
- **AND** MUST NOT reuse the on-device Memory icon

### Requirement: 推理详情温度采用热控真实口径

推理任务详情的机身温度与热状态 SHALL 采用与热控决策一致的口径（电池温度、CPU 限频比、热档），不得仅展示系统 thermal status 枚举；任务完成时的执行日志 SHALL 包含该温度摘要，debug 本地日志采集与导出 SHALL 覆盖同一口径。

#### Scenario: 详情页显示真实温度

- **WHEN** 用户打开任一已完成端侧推理任务的详情
- **THEN** 热状态区展示电池温度数值/热档，而非恒为「正常」的枚举文案

### Requirement: 时间轴阶段描述动态分段

推理时间轴的阶段描述文案在一行无法完整显示所有阶段时，SHALL 按可用宽度动态拆成多行分段显示，不得截断或溢出。

#### Scenario: 多阶段自动换行

- **WHEN** 某任务阶段数乘以文案宽度超过时间轴可用宽度
- **THEN** 阶段描述拆为多行展示，每阶段文案完整可读

### Requirement: 时间轴阶段颜色可区分

推理时间轴 SHALL 为更多阶段提供可区分颜色（扩展调色板或按阶段标识稳定映射），不得在第 6 段起统一回落同一灰色。

#### Scenario: 八阶段颜色两两可区分

- **WHEN** 任务含 8 个或以上阶段
- **THEN** 各阶段颜色两两可区分，无连续同色段

### Requirement: 执行日志展开收起圆钮间距与暗色表面色

推理任务详情执行日志的展开/收起圆钮间距 MUST 与摘要卡收起/展开边缘间距对齐规则一致。暗色主题下该圆钮 MUST 使用更高一档表面色，MUST NOT 为此拆掉玻璃来源。

#### Scenario: 展开收起间距一致

- **WHEN** 用户展开执行日志再收起
- **THEN** 圆钮距内容区边缘的间距 MUST 与收起态展开钮一致口径
