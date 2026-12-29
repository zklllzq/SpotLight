## MODIFIED Requirements

### Requirement: Pre-vectorization blocking has a single source of truth

The pre-vectorization scheduler MUST delegate all blocking decisions to `PreVecWorkBlockers` and MUST NOT apply independent pending-count, queue-depth, or dequeue-signal deferral checks alongside the blocker evaluation. The on-device executor's `backgroundTasksPaused` signal MUST be set only after the on-device lane lease is acquired, so that `PreVecWorkBlockers` observes a task as running only when it is truly running.

NPU contention between the main on-device LLM model load and pre-vectorization embedding MUST be evaluated through a single source of truth: `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`, which combines the global main-LLM-model-load-active flag with the pre-vectorization embedding backend's NPU touch flag. The embedding-backend NPU touch flag (`embeddingTouchesNpu`) MUST be owned by `PreVecWorkBlockers` (not by a global container) and refreshed from the embedding backend mode preference. When the embedding backend does not touch NPU (for example CPU or OpenCL), pre-vectorization MUST NOT be paused merely because the main LLM model is loading, so that pre-vectorization can continue at low priority during model warm-up.

#### Scenario: Scheduler does not duplicate blocker logic

- **WHEN** the pre-vectorization scheduler decides whether to defer a pre-vectorization batch
- **THEN** the scheduler MUST consult `PreVecWorkBlockers` as the sole blocking authority
- **AND** MUST NOT independently check `pendingCount > 0` or queue depth to defer

#### Scenario: Dequeued-but-waiting on-device task does not trigger pause

- **WHEN** an on-device task is dequeued but has not yet acquired the on-device lane lease
- **THEN** `PreVecWorkBlockers` MUST NOT observe the task as running
- **AND** pre-vectorization MUST NOT pause solely because the on-device executor dequeued the task

#### Scenario: NPU embedding backend pauses during main LLM model load

- **WHEN** the pre-vectorization embedding backend touches NPU and the main on-device LLM model is loading
- **THEN** `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()` MUST return true
- **AND** pre-vectorization MUST pause to avoid NPU contention

#### Scenario: Non-NPU embedding backend does not pause during main LLM model load

- **WHEN** the pre-vectorization embedding backend is CPU or OpenCL (does not touch NPU) and the main on-device LLM model is loading
- **THEN** `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()` MUST return false
- **AND** pre-vectorization MUST NOT be paused solely due to the model load
- **AND** pre-vectorization MAY continue at low priority if no other blocker applies

#### Scenario: Embedding NPU touch flag is owned by the pre-vectorization module

- **WHEN** the embedding backend mode preference changes
- **THEN** `PreVecWorkBlockers.refreshEmbeddingTouchesNpu(dataStore)` MUST update the `embeddingTouchesNpu` flag
- **AND** the global application container MUST NOT hold a parallel `preVecEmbeddingTouchesNpu` field
- **AND** all NPU contention checks MUST route through `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`
