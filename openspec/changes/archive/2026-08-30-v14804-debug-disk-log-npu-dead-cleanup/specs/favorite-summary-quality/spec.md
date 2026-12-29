## ADDED Requirements

### Requirement: Empty favorite JSON shell may retry once

On-device favorite one-line generation that returns a syntactically empty JSON shell (`{"摘要":"","标签":[]}` or equivalent empty fields) MUST allow at most one cheap regenerate in the same loaded session. The empty shell MUST NOT unload the model. The retry phase MUST be generation (`生成中（重新生成）`), not a model-load phase. A successful non-empty result MUST NOT schedule another automatic generate.

#### Scenario: First empty shell retries once

- **WHEN** the first favorite generate in a session returns an empty JSON shell
- **THEN** the router MUST run at most one more generate without unloading
- **AND** the visible phase MUST indicate regeneration, not model loading

#### Scenario: Success does not auto-retry

- **WHEN** favorite generate returns a valid non-empty summary
- **THEN** the system MUST NOT enqueue another automatic generate for that item
