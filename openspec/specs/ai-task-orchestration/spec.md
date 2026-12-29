# ai-task-orchestration

## Purpose

Unified orchestration for foreground AI tasks: dependency waiting, resource queueing, visible phase reconciliation, and cross-backend business priority (AI triage over AI insight).

## Requirements

### Requirement: Unified AI task display states

The system MUST represent foreground AI task display state with distinct states for dependency waiting, resource queueing, preparation, real execution, success, partial success, failure, and cancellation.

#### Scenario: Dependency wait is not shown as running
- **WHEN** an AI task is registered before its business dependency is satisfied
- **THEN** the task MUST be represented as waiting for dependency or queued
- **AND** the task MUST NOT be represented as real execution or generating

#### Scenario: Real execution starts only when worker or request starts
- **WHEN** a cloud request, on-device generate, or embedding encode actually starts
- **THEN** the coordinator MAY move the task to real execution
- **AND** the displayed phase MUST reflect the active execution step

### Requirement: AI triage priority over AI insight

AI inbox triage MUST have business priority over batch AI insight across cloud, on-device, and hybrid backend combinations.

#### Scenario: AI insight waits for active AI triage
- **WHEN** AI insight is scheduled while AI triage is running or queued
- **THEN** AI insight MUST wait for the AI triage dependency
- **AND** AI insight MUST NOT start item generation before AI triage reaches a terminal state

#### Scenario: Cross backend dependency is honored
- **WHEN** AI triage uses one backend lane and AI insight uses another backend lane
- **THEN** AI insight MUST still wait for AI triage
- **AND** backend lane independence MUST NOT bypass the business dependency

### Requirement: Dependency terminal policy

The system MUST define how dependent AI insight proceeds after AI triage succeeds, partially succeeds, fails, times out, or is cancelled.

#### Scenario: AI triage succeeds
- **WHEN** AI triage succeeds with bucket results
- **THEN** AI insight MUST filter or continue using the completed triage result

#### Scenario: AI triage fails or is cancelled
- **WHEN** AI triage reaches failed, timed out, or cancelled state
- **THEN** AI insight MUST leave dependency wait via a deterministic policy
- **AND** the policy MUST be visible in task state, logs, or history

### Requirement: Single orchestration authority for visible AI task order

Visible running and queued task order MUST be derived from the orchestration authority rather than from independent business-layer lifecycle calls.

#### Scenario: Business layer registers a batch task
- **WHEN** a business ViewModel registers a batch AI task before execution
- **THEN** the coordinator MUST determine its visible group and phase from dependency and lane state
- **AND** the business layer MUST NOT force it into generating state prematurely
- **AND** the business layer MUST NOT call `taskStarted` before `ForegroundTaskExecutor` grants the lease

#### Scenario: Worker order differs from placeholder order
- **WHEN** the real worker picks a task whose placeholder was queued
- **THEN** the coordinator MUST reconcile the visible state without leaving stale running or queued duplicates

### Requirement: Foreground execution lease before real work

The system MUST grant a foreground execution lease through `ForegroundTaskExecutor` before any foreground AI task performs cloud HTTP, on-device JNI generation, or coordinator phase updates that imply real execution.

#### Scenario: Batch AI insight holds one lease for the whole batch
- **WHEN** a batch AI insight worker runs multiple items under one task card
- **THEN** the worker MUST acquire the lease once for the batch task id
- **AND** the worker MUST release the lease only when the batch reaches a terminal state

#### Scenario: Cloud capability prompt does not bypass the lease
- **WHEN** a cloud capability runs with `reportToInferenceTaskList=false` inside an active batch or inference context
- **THEN** the request MUST still pass through the foreground executor or an enclosing `reportCloudTask` that calls `ensureTurnOrHeld`
- **AND** the system MUST NOT issue parallel cloud HTTP solely because the task is omitted from a per-item list card

### Requirement: Unified foreground mutual exclusion

Foreground tasks MUST be mutually exclusive **per backend lane**, with one written exception: the on-device lane MAY have two **running** tasks at the same time **only** when they are exactly one on-device LLM generation and one user-initiated AI search embedding. The on-device lane MUST NOT allow a second LLM generation, MUST NOT allow two AI search embeddings, and MUST NOT allow pre-vectorization encode to run while any on-device foreground task (generation or AI search embedding) is running. Queued and paused on-device tasks MAY exist. The cloud lane still allows at most one running cloud or cloud-hybrid foreground task and MAY run concurrently with the on-device exception pair. Cloud AI search MUST NOT take an on-device generation lease.

#### Scenario: Cloud daily summary waits for cloud AI insight batch lease

- **WHEN** a cloud daily summary is queued while a cloud AI insight batch holds the cloud lane foreground lease
- **THEN** the daily summary MUST NOT start cloud HTTP until the cloud lane lease is released
- **AND** the coordinator MUST NOT show the daily summary as generating before the cloud lane lease is granted

#### Scenario: Cloud task and on-device task run concurrently

- **WHEN** a cloud or cloud-hybrid foreground task holds the cloud lane lease and an on-device foreground task holds the on-device lane lease
- **THEN** both tasks MUST remain in the running group simultaneously
- **AND** neither task MUST block the other from real execution
- **AND** the UI MUST show both running cards at the same time

#### Scenario: Same lane second task waits

- **WHEN** a second cloud foreground task is queued while another cloud foreground task is running
- **THEN** the second task MUST wait in the queued group until the cloud lane lease is released
- **AND** the on-device lane MUST NOT be blocked by the cloud lane occupancy

#### Scenario: On-device LLM and prevec not both running

- **WHEN** on-device LLM generate is running
- **THEN** pre-vectorization encode MUST NOT also be running
- **AND** pre-vectorization MAY be queued or paused

#### Scenario: Generation plus AI search embedding

- **WHEN** an on-device LLM generation is running and the user starts on-device AI search
- **THEN** the coordinator MUST show both as running
- **AND** the search MUST use the embedding path only
- **AND** a second LLM generation MUST NOT start

#### Scenario: Pre-vectorization yields to the pair

- **WHEN** on-device generation or AI search embedding is running
- **THEN** pre-vectorization encode MUST NOT run
- **AND** MUST wait or yield until no on-device foreground running remains

#### Scenario: Cloud AI search with on-device generation

- **WHEN** a cloud AI search runs while an on-device generation is running
- **THEN** both MAY run
- **AND** the cloud search MUST NOT join the on-device generation queue

### Requirement: Queued task order follows dependency predecessor topology

The visible order of tasks in the queued group MUST be derived solely from `dependencyPredecessorTaskId` topology enforced by the orchestration authority.

#### Scenario: Enqueue writes predecessor links
- **WHEN** a foreground task is registered with a business predecessor
- **THEN** the coordinator MUST store `dependencyPredecessorTaskId` on the task state
- **AND** the queued group MUST place the task after its predecessor when the predecessor is also queued

#### Scenario: Queue mutations re-enforce topology
- **WHEN** any coordinator path mutates `queuedTasks`, including lane-blocked `taskStarted`, or promote after `taskCompleted`, `taskFailed`, or `taskCancelled`
- **THEN** the coordinator MUST re-apply dependency predecessor ordering before publishing queue state
- **AND** business layers MUST NOT hard-code task-type reordering or patch order in ViewModels

### Requirement: AI insight batch schedule single authority

AI insight batch pending queue merge, worker start, and triage handoff MUST be serialized through one scheduler authority with explicit schedule triggers. Business layers MUST NOT independently clear pending, kick workers, or merge queues outside that authority.

#### Scenario: Triage handoff starts worker after dependency cleared
- **WHEN** inbox triage batch completes and skip links are synchronized
- **THEN** the scheduler MUST run a `TriageHandoff` schedule pass
- **AND** the AI insight batch card MUST transition from dependency wait to real execution without disappearing from the queue

#### Scenario: Concurrent schedule passes do not steal worker pending
- **WHEN** a batch worker is starting or active
- **THEN** schedule merge MUST skip clearing or replacing pending owned by the worker
- **AND** the worker MUST consume a private claimed work queue decoupled from shared pending during execution

### Requirement: AI insight pending merge respects candidate authority

Pending merge for AI insight MUST treat freshly computed insight candidates from `listPendingInsightGenerationItems` as authoritative. Inbox triage skip-bucket links MUST NOT filter those candidates out of merge output.

#### Scenario: Handoff with skip bucket and pending candidates
- **WHEN** triage skip links intersect pending insight candidates after handoff
- **THEN** merge MUST still include the candidate items from `listPendingInsightGenerationItems`
- **AND** skip links MAY prune only stale `existingPending` entries queued before triage completion

#### Scenario: Empty queue without candidates
- **WHEN** merge yields no pending items and `listPendingInsightGenerationItems` is empty
- **THEN** the scheduler MAY dismiss the AI insight batch card deterministically
- **AND** the system MUST NOT retain a queued card indefinitely with zero pending

### Requirement: AI insight worker claim before async execution

The AI insight batch worker MUST claim pending work and publish an active worker job handle before launching long-running asynchronous execution.

#### Scenario: Worker claim is atomic
- **WHEN** schedule decides to start the batch worker
- **THEN** the scheduler MUST move pending items into a private worker queue under mutex
- **AND** MUST set the active worker job handle before any other schedule pass can merge pending

#### Scenario: Batch progress is monotonic after handoff
- **WHEN** the batch worker publishes progress after handoff
- **THEN** executed count and total MUST not regress from a previously displayed generating phase
- **AND** log evidence MUST show `claimed=true` followed by monotonic `生成中 n/N`

### Requirement: AI capability disable and re-enable foreground lifecycle

When an AI capability model choice transitions to or from `disabled`, the system MUST route foreground work through `ForegroundCapabilityLifecycle` rather than evicting batch tasks with bare `taskCancelled` that purges terminal snapshots.

#### Scenario: Disable batch capability while worker is running
- **WHEN** a batch foreground task (AI insight, inbox triage, or AI profile) is running and the user sets the corresponding capability to `disabled`
- **THEN** the matching `ForegroundWorkResumeProvider` MUST stop the batch via `stopForCapabilityDisabled`
- **AND** the system MUST preserve a work terminal snapshot and write partial batch history when progress exists
- **AND** the coordinator MUST NOT call bare `taskCancelled` on the running batch card before terminal completion

#### Scenario: Disable per-item capability tasks
- **WHEN** a non-batch foreground task type maps to a disabled capability
- **THEN** the coordinator MAY evict only per-item tasks via `evictPerItemTasksForDisabledCapability`
- **AND** batch slot task types MUST NOT be evicted through the per-item path

#### Scenario: Re-enable AI article quick read
- **WHEN** `ARTICLE_QUICK_READ` transitions from `disabled` to an enabled model choice
- **THEN** the system MUST purge capability-disabled insight stubs from local cache
- **AND** MUST mark batch reschedule pending and invoke `resumeAfterCapabilityReEnabled` on the AI insight provider
- **AND** MUST NOT leave `userStopRequested` set from the disable path

#### Scenario: Capability-disabled insight stubs are not reusable
- **WHEN** `listPendingInsightGenerationItems` evaluates an article with a cached insight whose staleness is capability-disabled
- **THEN** the item MUST remain a pending generation candidate
- **AND** MUST NOT be counted as reusable existing insight

#### Scenario: Enqueue gate blocks disabled capabilities
- **WHEN** a foreground task is enqueued while its mapped capability is `disabled`
- **THEN** `taskEnqueued` MUST reject the task
- **AND** dependency chains MUST filter disabled tasks and rewire remaining predecessors

### Requirement: Dual-lane foreground lease registry

The system MUST maintain a dedicated lease registry that tracks the foreground lease holder per backend lane (cloud lane and on-device lane) independently. The registry MUST grant a lease only when the target lane is free and the task is not in a dependency-waiting state. Lease acquisition MUST be the single gateway before any foreground AI task performs real execution work.

#### Scenario: Cloud and on-device leases are independent

- **WHEN** the cloud lane lease is held by a cloud task and an on-device task requests the on-device lane lease
- **THEN** the on-device lease MUST be granted without waiting for the cloud lease to release
- **AND** the registry MUST NOT reject the on-device lease solely because the cloud lane is occupied

#### Scenario: Dependency-waiting task does not acquire a lease

- **WHEN** a foreground task is registered with an unsatisfied business dependency predecessor
- **THEN** the lease registry MUST NOT grant a lease to that task
- **AND** the task MUST remain in the queued group with a dependency-waiting phase until the predecessor reaches a terminal state

### Requirement: Running-start timestamp written only on real running entry

The system MUST write the running-start timestamp (`taskStartedAtMap`) only after a task is confirmed to enter the running group (`activeTaskIds` addition). Tasks that are demoted back to queued (dependency wait, same-lane lease contention, or ghost demote) MUST NOT persist a running-start timestamp. The inter-inference-gap buffering phase (`waitInterInferenceGapIfNeeded`) MAY call `taskStarted` with a buffering phase label so the card appears in the running group with the buffer文案, and the timestamp written at that point is treated as the start of the running duration (buffering is part of the running duration).

#### Scenario: On-device task waits for cloud lane-occupying lease

- **WHEN** an on-device task is dequeued but the on-device lane lease is contended (for example the cloud lane is occupied and the on-device task must wait for its own lane to clear a prior on-device task)
- **THEN** the task MUST NOT have a `taskStartedAtMap` entry while it is waiting
- **AND** the historical `durationMs` recorded at completion MUST NOT include the queue-wait interval before the buffering phase began

#### Scenario: Buffering phase is included in running duration

- **WHEN** an on-device task enters the 3-second inter-inference-gap buffering phase and then proceeds to real generation
- **THEN** the card MUST appear in the running group with the buffering文案 during the 3 seconds
- **AND** the `taskStartedAtMap` timestamp written at buffering entry MUST be used as the running-start for `durationMs`
- **AND** the 3-second buffer interval MUST be included in `durationMs`

### Requirement: Per-item duration excludes queue wait, batch-card duration preserves lifecycle

Per-item foreground tasks (non-batch) MUST compute historical `durationMs` as `completedAt - taskStartedAtMap[taskId]` and MUST NOT fall back to `taskEnqueuedAtMap` when `taskStartedAtMap` is missing. Batch-card foreground tasks (batch history mode or `externalCoordinatorLifecycle = true`) MUST preserve the full batch lifecycle duration and MAY fall back to `taskEnqueuedAtMap[taskId]` when `taskStartedAtMap` is missing, because the batch worker does not call `taskStarted` per item.

#### Scenario: Per-item on-device task completion

- **WHEN** a per-item on-device task completes after real generation
- **THEN** the history `durationMs` MUST equal `completedAt - taskStartedAtMap[taskId]`
- **AND** MUST NOT include any interval before the buffering or running-start timestamp

#### Scenario: Batch-card task completion preserves lifecycle

- **WHEN** a batch-card foreground task completes or is stopped after partial progress
- **THEN** the history `durationMs` MAY use `taskEnqueuedAtMap[taskId]` as the start when `taskStartedAtMap[taskId]` is absent
- **AND** the recorded duration MUST reflect the full batch lifecycle including queue wait

### Requirement: Dual-lane cancel ordering

When a foreground task is cancelled while another lane has a running task, the system MUST release the cancelled task's lane lease before removing it from the running group, then must allow the next queued task on that lane to enter on a subsequent `taskStarted` pass. The cancel path MUST NOT demote or evict the running task on the other lane.

#### Scenario: Cancel on-device task while cloud task runs

- **WHEN** an on-device foreground task is cancelled while a cloud foreground task is running
- **THEN** the on-device lane lease MUST be released first
- **AND** the on-device task MUST be removed from the running group after lease release
- **AND** the cloud running task MUST remain unaffected in the running group
- **AND** the next queued on-device task MUST be eligible to enter on the next `taskStarted` pass

### Requirement: Background-tasks-paused signal reflects real running only

The on-device executor MUST set `backgroundTasksPaused = true` only after the foreground lease for the on-device lane has been acquired, not at task dequeue time. The `backgroundTasksPaused = false` release timing in the executor finally block MUST remain unchanged. This prevents a dequeued-but-waiting task from emitting a false pause signal to pre-vectorization.

#### Scenario: On-device task dequeued but waiting for lease

- **WHEN** an on-device task is dequeued and waits for the on-device lane lease (because a prior on-device task still holds it)
- **THEN** `backgroundTasksPaused` MUST NOT be set to true during the wait
- **AND** pre-vectorization MUST NOT be paused solely because the on-device task was dequeued

#### Scenario: On-device lease acquired

- **WHEN** the on-device task acquires the on-device lane lease and is about to begin real generation
- **THEN** `backgroundTasksPaused` MUST be set to true
- **AND** pre-vectorization blocking evaluation MUST see the on-device task as running

### Requirement: Three-layer inference orchestration architecture

The inference task orchestration system MUST be organized into three layers with strict responsibility boundaries. Layer 1 (execution) MUST contain only execution blocks (`OnDeviceInferenceExecutor`, `CloudInferenceExecutor`) and MUST NOT hold queue state, leases, or history. Layer 2 (scheduling and state) MUST contain `InferenceLeaseRegistry` (dual-lane leases) and `InferenceTaskStateManager` (queue state, state machine, dependency chain, ghost demote) and MUST NOT write history or invoke Layer 1 executors directly. Layer 3 (history) MUST contain `InferenceDurationTracker` (timestamps) and `InferenceHistoryRecorder` (history writes) and MUST only observe Layer 2 events. Business consumers (`LlmTaskRouter`, `PreVecScheduler`, `PreVecWorkBlockers`, `ForegroundWorkResumeRegistry`) MUST consume Layer 2 and Layer 3 services.

#### Scenario: Layer 1 does not hold orchestration state

- **WHEN** an on-device executor runs a generation block
- **THEN** the executor MUST acquire the lease via `InferenceLeaseRegistry` and report state via `InferenceTaskStateManager`
- **AND** the executor MUST NOT maintain its own queue state, lease state, or history records

#### Scenario: Layer 2 does not write history

- **WHEN** `InferenceTaskStateManager` transitions a task to a terminal state
- **THEN** the state manager MUST emit an event consumed by `InferenceHistoryRecorder`
- **AND** the state manager MUST NOT write history records directly

#### Scenario: Layer 3 only observes state events

- **WHEN** a task completes, fails, or is cancelled
- **THEN** `InferenceHistoryRecorder` MUST write the history record based on the event from Layer 2
- **AND** `InferenceDurationTracker` MUST compute `durationMs` from `taskStartedAtMap` (or `taskEnqueuedAtMap` for batch-card) and the completion timestamp
- **AND** neither Layer 3 component MUST mutate queue state or lease state

### Requirement: Dependency chain mechanisms preserved across layer split

The dependency chain mechanisms (predecessor ordering, dependency-waiting demote from running, dependents release on predecessor removal, home-inbox dependency chain enqueue, dependency-waiting state detection, forced dependency wait, and `taskStarted` dependency退回) MUST be preserved verbatim in `InferenceTaskStateManager`. After a dependency is released, the dependent task MUST re-enter the queue according to the dependency predecessor topology and queue order, and MUST NOT be granted a lease immediately bypassing the queue.

#### Scenario: Dependency released task re-enters queue in order

- **WHEN** a predecessor task reaches a terminal state and a dependent task is released
- **THEN** `ForegroundWorkResumeRegistry` MUST notify the corresponding scheduler
- **AND** the dependent task MUST re-enter the queued group according to the queue order
- **AND** the dependent task MUST NOT be granted a lease before its queue turn arrives via `taskStarted`

#### Scenario: Dependency-waiting state takes precedence over lane mutual exclusion

- **WHEN** a task with an unsatisfied dependency is dequeued and would otherwise be eligible for a lane lease
- **THEN** `taskStarted` MUST demote the task back to queued with a dependency-waiting phase
- **AND** the task MUST NOT acquire a lane lease until the dependency is released

### Requirement: Batch requeue after empty worker abort triggers immediate reschedule

When a foreground batch worker exits without producing a terminal outcome (empty abort, no-success skip, or stale generation), the coordinator MUST re-queue the batch task and immediately notify the background scheduler to resume scheduling. The re-queue MUST NOT rely on an external trigger (such as a model-load-end event or UI interaction) to resume scheduling, because such triggers may be delayed or absent, causing a multi-second empty window where the task sits in the queued group with no progress.

#### Scenario: Empty worker abort resumes scheduling immediately

- **WHEN** a foreground batch worker exits with an empty-abort or no-success outcome and `requeueForegroundBatchAfterEmptyWorkerAbort` re-queues the task
- **THEN** the coordinator MUST invoke the background work state notifier with a reason such as `batch-requeue-after-empty-abort` immediately after the re-queue state update
- **AND** the background scheduler MUST resume scheduling without waiting for an external trigger

#### Scenario: Requeue does not wait for model-load-end

- **WHEN** a batch worker exits during or after an on-device LLM model load and the task is re-queued
- **THEN** the reschedule MUST NOT depend on the `main-llm-load-end` event
- **AND** the task MUST be considered for the next scheduling pass immediately

### Requirement: Foreground task enqueue guards against duplicate task ids

The foreground enqueue operation MUST reject a task whose id already exists in either the running group or the queued group. A duplicate enqueue MUST be silently dropped (returning the unchanged state) and logged as a warning, so that a race between batch registration and re-queue does not produce the same task id in both groups. This guard is the root-cause defense against UI `LazyColumn` key duplication crashes.

#### Scenario: Duplicate running id is dropped

- **WHEN** a foreground task is enqueued and its task id already exists in `runningTasks`
- **THEN** the enqueue MUST return the state unchanged
- **AND** a warning MUST be logged identifying the duplicate task id and that it was already running

#### Scenario: Duplicate queued id is dropped

- **WHEN** a foreground task is enqueued and its task id already exists in `queuedTasks`
- **THEN** the enqueue MUST return the state unchanged
- **AND** a warning MUST be logged identifying the duplicate task id and that it was already queued

### Requirement: AI insight 24h window uses ingestion time

AI insight batch candidate filtering MUST evaluate the 24h time window against the article ingestion timestamp (`firstSeenAt`, the time LightSpot first observed the item) rather than the article publish timestamp (`pubDate`). When `firstSeenAt` is absent (legacy cache), the system MUST fall back to `pubDate` to preserve compatibility. This roots out RSSHub/aggregator sources that set `pubDate` to the fetch moment (≈now), which previously let entire source feeds pass the 24h window.

#### Scenario: RSSHub source with pubDate=now passes first refresh but not second
- **WHEN** an RSSHub source sets `pubDate` to the fetch moment and the user refreshes twice within 24h
- **THEN** the first refresh MUST pass items because `firstSeenAt` is just written to now
- **AND** the second refresh MUST exclude those items because `firstSeenAt` is now >0h old but within 24h only if truly fresh; items whose `firstSeenAt` exceeds 24h MUST be excluded even though `pubDate` is still ≈now

#### Scenario: Legacy cache without firstSeenAt falls back to pubDate
- **WHEN** an item has `firstSeenAt == 0` (legacy cache not yet re-saved)
- **THEN** the system MUST evaluate the 24h window using `pubDate`
- **AND** MUST NOT exclude all legacy items (which would empty the insight batch after upgrade)

### Requirement: AI insight batch excludes already-read articles

`listPendingInsightGenerationItems` MUST exclude articles whose link is in the read links set. The read links set MUST be loaded once at the start of the filtering call as a Set for O(1) lookup, not queried per item.

#### Scenario: Read article is not a pending candidate
- **WHEN** an article link is in `ReadLinksDataStore.getReadLinks()` and the article otherwise passes the 24h window and word count threshold
- **THEN** the article MUST NOT appear in `listPendingInsightGenerationItems` output
- **AND** the filtering log MUST count it under `readCount`

#### Scenario: Batch preload avoids per-item IO
- **WHEN** `listPendingInsightGenerationItems` runs over 60+ items
- **THEN** the read links set MUST be loaded exactly once before the loop
- **AND** the loop MUST NOT issue a separate `ReadLinksDataStore` query per item

### Requirement: AI insight failed generation fuse

`shouldReuseExistingInsight` MUST apply a fuse for articles whose cached insight has `stalenessHint == "生成失败"` (generation failed). When `recentFailureCount >= 2` and the time since `lastFailureAt` is less than 6 hours, the system MUST treat the existing insight as reusable (skip re-generation). After 6 hours the article MUST re-enter the candidate pool for one retry attempt. On success, `recentFailureCount` and `lastFailureAt` MUST be reset to 0.

#### Scenario: Twice-failed article within 6h is not re-scheduled
- **WHEN** an article's cached insight has `stalenessHint == "生成失败"`, `recentFailureCount == 2`, and `now - lastFailureAt < 6h`
- **THEN** `shouldReuseExistingInsight` MUST return true
- **AND** the article MUST NOT appear in `listPendingInsightGenerationItems` output

#### Scenario: Fuse expires after 6h
- **WHEN** an article's cached insight has `stalenessHint == "生成失败"`, `recentFailureCount == 2`, and `now - lastFailureAt >= 6h`
- **THEN** `shouldReuseExistingInsight` MUST return false
- **AND** the article MUST re-enter the candidate pool for one retry

#### Scenario: Single failure does not trigger fuse
- **WHEN** an article's cached insight has `stalenessHint == "生成失败"` and `recentFailureCount == 1`
- **THEN** `shouldReuseExistingInsight` MUST return false
- **AND** the article MUST remain a candidate for retry

### Requirement: AI insight word count excludes bare URL text

AI insight word count threshold calculation MUST exclude bare URL text (text nodes matching `https?://...`) from the effective length, because URLs are not user-visible meaningful prose. This applies to both the RSS fallback path (`rssPlainTextForInsightThreshold`) and the full-body blocks path (`shouldRunInsightLlmForArticlePagePlainBody`). The language detection path (`plainTextForInsightLanguageDetection` → `rssPlainTextForInsightThreshold`) MUST use the same URL-stripped text to keep threshold and language detection criteria aligned.

#### Scenario: RSS description with bare image URL is not counted as prose
- **WHEN** an RSS `description` contains a bare image URL like `<p>https://img.example.com/very/long/path/image.jpg</p>` and the rest of the text is short
- **THEN** the bare URL MUST be stripped before counting effective length
- **AND** the article MUST NOT pass the word count threshold solely because of the URL length

#### Scenario: Full-body blocks with anchor text as URL is not counted as prose
- **WHEN** a full-body article contains `<a href="url">https://example.com/long-url</a>` (anchor text is a URL) and the rest is short
- **THEN** the URL anchor text MUST be stripped before counting effective length in `shouldRunInsightLlmForArticlePagePlainBody`
- **AND** the article MUST NOT pass the threshold solely because of the URL anchor text

#### Scenario: Language detection uses URL-stripped text
- **WHEN** `isEnglishDominantForInsightThreshold` runs on content with bare URLs
- **THEN** the language detection MUST run on URL-stripped text (via `rssPlainTextForInsightThreshold`)
- **AND** the threshold and language detection criteria MUST stay aligned

### Requirement: AI insight batch inference order by ingestion time

`sortFeedItemsByNewestFirst` MUST order items by `firstSeenAt` descending (newest first), falling back to `pubDate` when `firstSeenAt == 0`. The batch worker MUST consume the pending queue in this order (via `workQueue.removeFirst()`), so inference runs from newest to earliest, matching the user's reading habit. This unifies the sort criterion with the 24h filter criterion (both use `firstSeenAt`).

#### Scenario: New batch items sorted before older pending
- **WHEN** a merge combines existing pending (older `firstSeenAt`) with new pending (newer `firstSeenAt`)
- **THEN** `mergeInsightPendingQueue` output MUST be sorted by `firstSeenAt` descending
- **AND** the worker MUST process newer items before older items

#### Scenario: Legacy items fall back to pubDate order
- **WHEN** some items have `firstSeenAt == 0` (legacy cache)
- **THEN** those items MUST be ordered by `pubDate` descending alongside items with `firstSeenAt > 0`
- **AND** the mixed ordering MUST remain deterministic

### Requirement: AI insight merge re-applies 24h window to carried-over pending

When `mergeInsightPendingQueue` merges `existingPending` (carried-over from a previous non-terminal worker exit, e.g. after AI inbox triage interrupted the batch) with `newPending`, the merge MUST re-apply the 24h time window filter to the entire eligible set (both existing and new). Items whose `effectiveTimeMs` (`firstSeenAt` preferred, `pubDate` fallback) falls outside the 24h window relative to the current merge time MUST be dropped from the merged queue. This prevents a carried-over item that aged past 24h between the previous batch start and the current merge from re-entering inference. The merge concatenation order (existingActionable + newActionable) MUST be preserved; only the 24h filter is added.

#### Scenario: Carried-over pending aged past 24h is dropped
- **WHEN** a previous batch was interrupted by inbox triage, leaving items in `pendingQueue` with `firstSeenAt` older than 24h relative to the current merge time
- **AND** a new batch merges `existingPending` (the aged items) with `newPending` (fresh items)
- **THEN** the aged items MUST be filtered out by the 24h window check
- **AND** only items within 24h MUST remain in the merged queue

#### Scenario: Fresh carried-over pending is preserved
- **WHEN** a previous batch was interrupted but the carried-over items still have `firstSeenAt` within 24h of the current merge time
- **THEN** those items MUST remain in the merged queue after the 24h filter
- **AND** they MUST be merged with `newPending` per the existing concatenation order

#### Scenario: Merge concatenation order preserved when 24h filter applied
- **WHEN** the 24h filter is applied during merge
- **THEN** the relative order of `existingActionable + newActionable` MUST be preserved (filter only drops items, does not reorder)
- **AND** the final sorted output MUST still use `sortFeedItemsByNewestFirst`

### Requirement: Inference foreground service notifications are silent

On-device inference foreground service notifications MUST use `IMPORTANCE_LOW` channel importance. MUST NOT trigger heads-up/banner alerts. Notifications MUST remain visible in notification shade and on lock screen without sound or vibration.

#### Scenario: On-device inference running

- **WHEN** `InferenceService` runs a foreground inference task
- **THEN** notification channel importance MUST be LOW
- **AND** notification MUST NOT pop up as heads-up banner on supported OEMs

#### Scenario: Legacy DEFAULT channel migration

- **WHEN** an existing installation has a DEFAULT importance channel for on-device inference
- **THEN** the app MUST migrate by deleting or replacing the channel so LOW importance applies

### Requirement: AI 分流结束后速览不补批次

AI 分流结束后 AI 速览 SHALL 经 `handoffAfterInboxTriage` 一次合并 pending 跑完，不得出现「结束后过段时间又补一个批次」。`HomeViewModel` handoff 顺序（`syncSkipLinksFromBuckets` + 更新 `lastAutoBumpKey` + `taskCompleted` + `handoffAfterInboxTriage`）SHALL 抽成不可重排序单一函数。`mergeInsightPendingQueue` SHALL 用最新 skip 集合，merged=0 空窗时显式结束当前批次。worker 结束 SHALL 严格判定 `completed == frozenTotal && pendingQueue.empty`，否则记录未完成原因。

#### Scenario: 分流结束后一次合并 pending 跑完

- **WHEN** AI 分流结束触发 `handoffAfterInboxTriage`
- **THEN** 速览一次合并 pending 跑完，结束后不再补批次

### Requirement: AI 速览严守 merge/worker 陷阱约束

系统 SHALL 严守：①（mem-020）skip 桶仅 prune existingPending，`listPendingInsightGenerationItems` 候选不得被 skip 过滤 ②（mem-021）worker 须 launch 前同步置 batchJob 并原子 claim workQueue，禁止 launch 体内才赋值 ③（mem-024）merge preserve 禁 skip/processed 幽灵，queueEmpty 禁 retain，dismiss 仅当 newPending 为空。重过滤与 I/O SHALL `withContext(Dispatchers.IO)`（mem-036）。

#### Scenario: worker 原子 claim workQueue

- **WHEN** worker 启动
- **THEN** worker 在 launch 前同步置 batchJob 并原子 claim workQueue，不出现 merge 清空 pending

### Requirement: bump 抑制改 idle detection

bump 代际抑制 SHALL 改用 idle detection：分流空闲 + N 秒（建议 3-5s）内无新文章才放行速览，替代固定 5s 窗口，避免速览饥饿。

#### Scenario: 分流空闲且无新文章放行速览

- **WHEN** 分流已结束且 N 秒内无新文章到来
- **THEN** 系统放行速览，不因固定窗口过期再次触发分流

#### Scenario: 新文章持续到来不饿死速览

- **WHEN** 分流结束后持续有新文章到来
- **THEN** 系统按 idle detection 等待真正空闲才放行速览，速览不被无限饿死（N 秒无新文章即放行）

### Requirement: Article podcast tasks survive leaving the article

用户在资讯内容页点击生成播客后离开该页，该文章播客任务 MUST 仍出现在推理任务列表的运行中或排队中，直到生成成功、失败或用户取消。成功或失败后 MUST 写入一条该任务的历史记录。离开资讯页 MUST NOT 取消该任务。推理列表当时未打开时，运行期缓存修剪 MUST NOT 清掉仍在协调器队列中的任务的开始时间；列表骨架 MUST 反映协调器队列，不得停在无人订阅时的空表。

#### Scenario: Leave article while podcast generates

- **WHEN** 用户在资讯内容页开始生成文章播客，然后离开该页并打开推理任务列表
- **THEN** 列表 MUST 显示该文章播客任务（运行中或排队中）
- **AND** 生成成功后 MUST 有一条该任务的历史记录
- **AND** 系统 MUST NOT 仅因离开资讯页调用 `taskCancelled`

#### Scenario: Cache prune keeps a queued podcast start timestamp

- **WHEN** 文章播客任务仍在协调器队列中，历史存储修剪运行期缓存且保留集未包含该任务 id
- **THEN** 该任务的开始时间戳 MUST 保留
- **AND** 之后的 `taskCompleted` MUST 写入一条历史记录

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

### Requirement: At most one running on-device inference

同一时刻端侧推理（含主 LLM generate 与预向量化 encode）MUST 最多只有一个处于**正在运行**。排队中、已暂停的端侧任务 MUST 允许同时存在。系统 MUST 遵循既有推理任务队列与端侧车道租约，MUST NOT 另起第二套并行端侧运行。云端车道与端侧车道仍可各有一个运行中任务。

#### Scenario: Second on-device stays queued

- **WHEN** 一个端侧推理正在运行且用户或系统再入队另一端侧推理（LLM 或预向量化）
- **THEN** 后者 MUST 保持排队或暂停
- **AND** MUST NOT 进入运行中/真正 JNI generate 或 encode

#### Scenario: Queued and paused may coexist

- **WHEN** 已有一个端侧任务运行中
- **THEN** 队列 MUST 仍可展示其他排队或已暂停的端侧任务
- **AND** 那些任务 MUST NOT 被当成「不能存在」而删除

### Requirement: AI 画像端侧阶段不被队列覆写

AI 画像等以外部协调器生命周期运行的端侧任务，其阶段文案 SHALL 由业务 Runner 推进；队列 worker 的占位阶段（如「准备中」）与模型加载阶段 SHALL NOT 覆写业务阶段；首轮生成开始前 SHALL 上报生成类阶段，使卡片与 LiveUpdate 不停留在「加载模型中」。

#### Scenario: 画像全程阶段可见

- **WHEN** 用户触发端侧 AI 画像
- **THEN** 推理卡片与 LiveUpdate 依次展示收集特征、分析、生成总结等真实阶段，不全程停留「加载模型中」

### Requirement: LiveUpdate icon 以主任务 pipeline 为准

AI 画像等主 LLM 任务的 LiveUpdate 图标 SHALL 以该任务主 LLM 的实际推理 backend 为准；SHALL NOT 仅因 Embedding 预向量化使用 OpenCL 而显示 OpenCL 图标。

#### Scenario: NPU 画像不显示 OpenCL 图标

- **WHEN** 画像主 LLM 走 NPU 而 Embedding 走 OpenCL
- **THEN** LiveUpdate 图标对应 NPU，而非 OpenCL

### Requirement: 调试自动化不得另开执行通道

调试命令或技能触发的前台 AI 工作 MUST 遵守本规格既有租约、车道互斥、依赖与历史记录规则。MUST NOT 因「正在自动化测试」而直调端侧生成、自开云端请求、强制端侧、或绕过前台租约。分流与档位 MUST 仍以用户设置页写入的值为准。

#### Scenario: 命令触发的摘要走租约

- **WHEN** 调试命令经用户入口触发一篇摘要
- **THEN** 该任务 MUST 经前台租约后才开始真正请求或生成
- **AND** MUST 在任务列表留下真实记录

#### Scenario: 不得因自动化强制端侧

- **WHEN** 用户设置该能力为云端或关闭
- **THEN** 调试命令 MUST NOT 把该能力改成端侧再跑
- **AND** MUST NOT 存在仅自动化使用的强制端侧开关

### Requirement: Inbox triage covers all home articles and emits heaps

An inbox triage run used for AI-mode heaps MUST consider every current home-feed article, not only the 24-hour unread candidate slice. The same run MUST emit heap assignments and heap titles together with read / later / skip. MUST NOT shorten article body text sent to the model in order to make that richer output cheaper.

#### Scenario: Full feed in one run

- **WHEN** AI-mode heaps are (re)computed
- **THEN** articles on the current home feed MUST be eligible for a heap or 未分类
- **AND** the prompt MUST NOT drop body text solely to offset the extra heap fields

### Requirement: Triage must not invent extra contention waits

A fatter triage output MUST still ask only the existing native contention policy whether pre-vectorization should wait. MUST NOT insert an extra "wait until generation is fully idle" on mismatched lanes.

#### Scenario: Different lanes stay independent

- **WHEN** triage is running on one lane and pre-vectorization is on another
- **THEN** pre-vectorization MUST NOT be blocked by a new ad-hoc idle wait added for heap titles
- **AND** same-lane yield MUST still follow the existing policy

### Requirement: Skip-merge still yields the cloud insight lease

When an incoming inbox-triage schedule skips merging because the candidate key is unchanged, the running cloud insight worker MUST still release the cloud lane so triage can acquire it. Yielding MUST NOT be tied only to bumping batch generation.

#### Scenario: Unchanged candidates still preempt insight

- **WHEN** home skips queue merge for an incoming triage and a cloud insight job holds the cloud lease
- **THEN** that insight job MUST be preempted or otherwise release the lease
- **AND** triage MUST be able to acquire the cloud turn

### Requirement: Pre-vectorization yields only to on-device summary JNI

Pre-vectorization MUST yield to AI summary only while on-device Map-Reduce occupies native JNI. A cloud summary waiting on the cloud lease MUST NOT count as on-device work. Occupancy counters MUST decrement on every return path.

#### Scenario: Queued cloud summary is not a yield

- **WHEN** a cloud multi-summary is queued and no on-device summary JNI is running
- **THEN** pre-vectorization MUST NOT treat that queue as `onDeviceAiSummary`
- **AND** stall logs MAY record `cloudSummaryQueued` without feeding that bit into the yield predicate

### Requirement: Router stays a facade

`LlmTaskRouter` MUST only decide on-device vs cloud, prepare engines, and expose generate/invoke primitives. Capability pipelines MUST live in per-capability Runners. Cloud queueing MUST NOT live inside the Router class.

#### Scenario: New capability does not add Router methods

- **WHEN** a capability pipeline is added or moved
- **THEN** work MUST land in that capability's Runner
- **AND** the Router facade guard MUST forbid new capability entry methods

### Requirement: Characterization locks user paths

Before moving Router code, tests MUST lock user-perceivable paths (a capability run starts, queues, and finishes with the same visible task states), not only source-structure guards.

#### Scenario: Move does not change visible task states

- **WHEN** Router queue code is extracted
- **THEN** existing visible task phases for a cloud run MUST still match the pre-move characterization
