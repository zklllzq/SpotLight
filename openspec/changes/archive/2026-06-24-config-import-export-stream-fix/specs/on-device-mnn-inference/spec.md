## ADDED Requirements

### Requirement: Personal configuration exports pre-vectorization foreground switch

Personal configuration export/import MUST include the 「前台继续预向量化」 setting as `llm_settings.prevec_foreground_allowed`.

#### Scenario: Export includes prevec foreground flag

- **WHEN** the user exports personal configuration
- **THEN** `llm_settings` JSON MUST contain `prevec_foreground_allowed` reflecting the current DataStore value
