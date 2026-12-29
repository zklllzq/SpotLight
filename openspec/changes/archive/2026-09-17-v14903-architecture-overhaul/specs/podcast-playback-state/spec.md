## ADDED Requirements

### Requirement: Playback position has no legacy fallback

Current playback position MUST come from the playback position store. Reading a legacy millisecond field as fallback is forbidden after a registered migration step copies existing values without overwriting newer store values.

#### Scenario: Upgrade keeps the old position

- **WHEN** a user upgrades with a position only in the legacy field
- **THEN** that position MUST appear in the position store
- **AND** subsequent reads MUST NOT use the legacy field
