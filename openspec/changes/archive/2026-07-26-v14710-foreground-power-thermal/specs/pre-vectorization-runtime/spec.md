## ADDED Requirements

### Requirement: PreVec mode telemetry

`PreVecRunModeGate` mode transitions (`PAUSED_INTERACTIVE` / `RUNNING_CONCESSION` / `RUNNING_FULL`) SHALL be emitted via `LightSpot/Power` telemetry. The foreground default (`PAUSED_INTERACTIVE` when `prevec_foreground_allowed` is off) SHALL NOT be changed by this change.

#### Scenario: Mode transition event

- **WHEN** `PreVecRunModeGate` transitions between modes
- **THEN** a `Log.i` line `prevecMode=<mode>` is emitted with the transition reason

#### Scenario: Foreground default unchanged

- **WHEN** app is foreground interactive and `prevec_foreground_allowed` is off (default)
- **THEN** PreVec stays `PAUSED_INTERACTIVE`; this change does not flip the default

### Requirement: No contention policy change

`NativeInferenceContentionPolicy` and `PreVecWorkBlockers` contention/yield logic (mem-034) SHALL NOT be modified by this change. Telemetry is observation-only.

#### Scenario: Contention policy untouched

- **WHEN** PreVec telemetry is added
- **THEN** `shouldPreVectorizationYieldToOnDeviceWork`, `isBlockedByMainLlmModelLoad`, and `embeddingTouchesNpu` are not modified
