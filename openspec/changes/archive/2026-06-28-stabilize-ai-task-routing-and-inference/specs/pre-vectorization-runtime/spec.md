## ADDED Requirements

### Requirement: Pre-vectorization runtime state separates intent from progress

Pre-vectorization MUST distinguish runnable intent from actual encode progress and blocked states.

#### Scenario: Runnable but blocked
- **WHEN** pre-vectorization mode permits work but encode cannot proceed due to a gate, mutex, native busy state, model load, foreground AI work, or UI protection
- **THEN** the user-visible/runtime state MUST identify the blocking category
- **AND** the state MUST NOT claim active encode progress

#### Scenario: Actual encode progress
- **WHEN** a pre-vectorization batch is actively encoding items
- **THEN** the runtime state MUST expose progress based on executed work
- **AND** heartbeat or last-progress timestamps MUST advance

### Requirement: Foreground continue mode is low impact but not fake running

When foreground continue pre-vectorization is enabled, the system MUST avoid interfering with foreground AI tasks and interaction while still proving whether work is progressing or waiting.

#### Scenario: Foreground work blocks concession mode
- **WHEN** foreground AI work or UI protection blocks pre-vectorization in concession mode
- **THEN** pre-vectorization MUST show a waiting or yielding state
- **AND** it MUST NOT remain in a generic running state with no progress reason

#### Scenario: No blockers in concession mode
- **WHEN** foreground continue is enabled and there are no foreground AI, UI protection, mutex, or native blockers
- **THEN** pre-vectorization MUST attempt bounded encode progress
- **AND** a watchdog or progress marker MUST be able to verify the attempt

### Requirement: Background and screen-off keep-alive is observable

When pre-vectorization enters full background or screen-off mode, the system MUST make keep-alive acquisition, failure, and recovery observable.

#### Scenario: Full mode starts with pending work
- **WHEN** pre-vectorization enters full mode with pending work
- **THEN** the system MUST attempt the required foreground-service or wake-lock keep-alive path as early as possible
- **AND** the runtime state MUST record whether keep-alive is active, unavailable, or restricted

#### Scenario: System restriction prevents progress
- **WHEN** system or OEM restriction prevents background progress
- **THEN** pre-vectorization MUST enter a restricted or recovering state
- **AND** it MUST schedule a deterministic retry or resume trigger

### Requirement: Pre-vectorization stall recovery is bounded

Pre-vectorization MUST avoid indefinite running states when no encode progress occurs.

#### Scenario: Gate wait exceeds threshold
- **WHEN** gate or yield waiting exceeds the configured threshold
- **THEN** the system MUST log the current gate reason
- **AND** it MUST either proceed under a bounded fallback policy or transition to a non-running blocked state

#### Scenario: Native work appears active without progress
- **WHEN** native encode or load is marked active but no progress is observed beyond the stall threshold
- **THEN** the system MUST record that native activity is the reason watchdog did not cancel
- **AND** recovery MUST be attempted when the native activity clears or the app resumes
