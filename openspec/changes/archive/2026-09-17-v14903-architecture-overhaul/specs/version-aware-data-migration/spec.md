## ADDED Requirements

### Requirement: Overhaul migrations are registered steps

Podcast position copy, on-device LLM settings/runtime split, and config-import adapters MUST be registered migration steps. The 1.4.9.03 release MUST declare storage changes. Stages 3 and 6 MUST be verified with an upgrade install from the previous release, not only a fresh install.

#### Scenario: Upgrade from 1.4.9.02

- **WHEN** a user upgrades from 1.4.9.02 to a build that includes those steps
- **THEN** inspect/execute/validate MUST record the new steps
- **AND** existing podcast position and LLM settings MUST remain usable
