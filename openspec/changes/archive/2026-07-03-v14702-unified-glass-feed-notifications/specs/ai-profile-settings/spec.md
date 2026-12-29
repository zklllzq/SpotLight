## ADDED Requirements

### Requirement: Per-capability cloud DeepSeek tier picker

AI Capability Management settings MUST provide a cloud tier picker per capability styled like the on-device forced-level picker, offering **DeepSeek V4 Flash** and **DeepSeek V4 Pro** (names consistent with existing cloud labels). Picker MUST be enabled when capability run mode uses cloud inference.

#### Scenario: User selects Pro for daily summary

- **WHEN** user sets MULTI_SUMMARY capability cloud tier to DeepSeek V4 Pro
- **THEN** cloud routing for that capability MUST use `deepseek-v4-pro`
- **AND** task list pipeline label MUST reflect Pro

### Requirement: Cloud model routing follows capability settings only

The system MUST NOT use separate trigger-based defaults (such as full refresh Pro / incremental Flash) for AI profile cloud calls. All cloud model selection MUST follow the per-capability setting in AI Capability Management, including AI_USER_PROFILE.

#### Scenario: AI profile cloud call uses capability setting

- **WHEN** AI profile cloud refresh runs
- **THEN** model id MUST come from AI_USER_PROFILE capability cloud tier setting
- **AND** MUST NOT use independent trigger-based model selection

#### Scenario: Search helper uses capability setting

- **WHEN** semantic search invokes cloud DeepSeek
- **THEN** model id MUST respect SEMANTIC_SEARCH capability cloud tier setting
