## ADDED Requirements

### Requirement: Reading depth uses 500 characters per minute

Reading engagement MUST be dwell time divided by the estimated time to read the stored word count. The estimate MUST use 500 characters per minute. Stored facts that were computed at 350 characters per minute MUST be recomputed from their stored dwell and word count by the version migration step. The same step MUST run again after a personal-config import. The system MUST NOT recompute them as a side effect of reading the profile. The system MUST NOT invent a new reading signal.

#### Scenario: New session uses 500

- **WHEN** a reading fact is written after this version
- **THEN** engagement MUST use 500 characters per minute

#### Scenario: Old facts are refreshed on upgrade and config import

- **WHEN** the app upgrades to this version, or a personal config is imported, and stored reading facts still use another speed
- **THEN** those facts' engagement values MUST be recomputed from stored dwell and word count at 500 characters per minute
- **AND** opening the profile MUST NOT be what triggers the recompute

### Requirement: A saved profile replaces raw follow and not-interested extras

When a profile exists, inbox triage MUST use the profile summary. It MUST NOT also attach live follow topics and tags, not-interested links, or vector affinity. Those extras MUST be used only when no profile is stored. Reading-fact titles MUST NOT be listed again once they are already inside the profile summary.

#### Scenario: Profile present does not repeat raw extras

- **WHEN** a profile is already stored and triage runs
- **THEN** the triage prompt MUST NOT add live follow topics, not-interested links, or vector affinity on top of the profile
- **AND** those extras MUST still be available when no profile is stored
