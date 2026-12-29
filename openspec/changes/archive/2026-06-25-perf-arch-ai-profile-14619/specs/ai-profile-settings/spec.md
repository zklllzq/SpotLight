# ai-profile-settings — delta (1.4.6.19)

## ADDED Requirements

### Requirement: User-configurable incremental profile refresh debounce

The app MUST allow users to configure AI profile automatic refresh debounce from 我的习惯 page via `UnifiedMenuSettingRow`.

#### Scenario: Debounce tiers

- **WHEN** user selects debounce tier IMMEDIATE, STANDARD (30s), POWER_SAVE (5min), or MANUAL_ONLY
- **THEN** `AiProfileScheduler` MUST apply the corresponding debounce delay to all automatic profile enqueue paths
- **AND** MANUAL_ONLY MUST suppress automatic enqueue except exempt triggers

#### Scenario: Default debounce

- **WHEN** user has never changed the setting
- **THEN** debounce MUST default to STANDARD (30 seconds)

### Requirement: Daily incremental profile refresh cap

The app MUST allow users to configure a daily cap on automatic incremental profile refreshes.

#### Scenario: Cap tiers

- **WHEN** user selects cap UNLIMITED, LOOSE (5), STANDARD (3), or MINIMAL (1) per calendar day
- **THEN** automatic incremental enqueues beyond the cap MUST be skipped until next local midnight
- **AND** the app MUST show a subtle message on 我的习惯 when cap is reached

#### Scenario: Exempt triggers

- **WHEN** trigger is ManualRefresh, DailyBeforeInboxTriage, FullAfterClassification, AfterCleanup, or first-time Full
- **THEN** cap and MANUAL_ONLY debounce MUST NOT block execution

#### Scenario: Pending merge after cap

- **WHEN** cap blocks an automatic refresh but profile-relevant data changed
- **THEN** pending changes MUST merge and MAY run after cap resets

### Requirement: Cloud and on-device unified scheduler gating

Profile refresh frequency settings MUST apply at `AiProfileScheduler` before cloud or on-device routing.

#### Scenario: Cloud incremental obeys debounce

- **WHEN** incremental profile routes to cloud Flash/Pro
- **THEN** debounce and daily cap MUST still apply at enqueue time

### Requirement: Settings export and import

Personal configuration export/import MUST include profile refresh debounce and daily cap keys.

#### Scenario: Export includes new keys

- **WHEN** user exports personal configuration
- **THEN** export MUST include profile refresh settings with stable key names
