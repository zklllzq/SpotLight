## ADDED Requirements

### Requirement: Inference foreground service notifications are silent

On-device inference foreground service notifications MUST use `IMPORTANCE_LOW` channel importance. MUST NOT trigger heads-up/banner alerts. Notifications MUST remain visible in notification shade and on lock screen without sound or vibration.

#### Scenario: On-device inference running

- **WHEN** `InferenceService` runs a foreground inference task
- **THEN** notification channel importance MUST be LOW
- **AND** notification MUST NOT pop up as heads-up banner on supported OEMs

#### Scenario: Legacy DEFAULT channel migration

- **WHEN** an existing installation has a DEFAULT importance channel for on-device inference
- **THEN** the app MUST migrate by deleting or replacing the channel so LOW importance applies
