## ADDED Requirements

### Requirement: Residency telemetry alignment

`OnDeviceModelResidencyController` skip-unload state and `LlmTaskRouter.preloadSummaryForResidency` skip reasons SHALL be emitted via `LightSpot/Power` telemetry. Residency SHALL NOT be shortened or unloaded by this change; only telemetry and redundant preload scheduling are affected.

#### Scenario: Skip-unload event

- **WHEN** `shouldSkipSummaryIdleUnload` transitions
- **THEN** a `Log.i` line `residency=<skip|unload>` is emitted with the reason

#### Scenario: Preload skip reason

- **WHEN** `preloadSummaryForResidency` skips (queue busy / prevec active / NPU background gate / non-AUTO forced tiers)
- **THEN** a `Log.i` line `preloadSkip=<reason>` is emitted

### Requirement: Preload idle-spin guard

The system SHALL only suppress preload scheduling that is both (a) without pending user tasks AND (b) outside the first-task warmup window. Preload that serves residency first-task latency SHALL NOT be suppressed.

#### Scenario: Redundant preload suppressed

- **WHEN** preload is scheduled with no pending tasks and outside first-task warmup and a recent preload already ran
- **THEN** the redundant scheduling is suppressed and a `Log.i` line `preloadSkip=redundant` is emitted

#### Scenario: First-task warmup preload preserved

- **WHEN** preload is within the first-task warmup window or there are pending user tasks
- **THEN** preload is NOT suppressed; residency first-task latency is not degraded

### Requirement: No residency unload for power

The change SHALL NOT unload resident models or reduce NPU/OpenCL inference quality to lower power. The thermal floor of residency is acknowledged as non-reducible under this change's constraints.

#### Scenario: No unload for power

- **WHEN** power/thermal telemetry is added
- **THEN** no resident model is unloaded and no inference power mode is downgraded solely for power saving

#### Scenario: No NPU contention policy change

- **WHEN** bypass telemetry is added
- **THEN** `NativeInferenceContentionPolicy` and `EmbeddingNpuGate` contention logic (mem-034) are not modified
