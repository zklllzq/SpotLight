## ADDED Requirements

### Requirement: Pre-vectorization watchdog clears encode lock on stall cancel

When the pre-vectorization watchdog cancels a stalled native encode batch, the system MUST clear pre-vectorization encode/load active flags and MUST restart the scheduler main loop so progress cannot remain stuck at zero indefinitely.

#### Scenario: Native first progress timeout

- **WHEN** `checkPreVectorizationWatchdogStall` fires due to native first progress timeout
- **THEN** the active batch job MUST be cancelled
- **AND** `setPreVectorizationEncodeActive(false)` and embedding load flags MUST be cleared via the same path as `cancelActiveBatch()`
- **AND** `ensureRunning` MUST be invoked to recover the main loop

#### Scenario: Encode progress stall timeout

- **WHEN** the watchdog fires due to no encode progress for the configured stall threshold
- **THEN** the same encode lock clear and main loop recovery MUST occur
