## ADDED Requirements

### Requirement: Per-capability cloud DeepSeek model in export

`ExportedLlmSettings` MUST include optional `capability_cloud_models: Map<String, String>? = null` mapping capability key to `deepseek-v4-pro` or `deepseek-v4-flash`. Import MUST use `?.let` write-back. **`CONFIG_VERSION` MUST remain 1**.

#### Scenario: Export includes cloud models

- **WHEN** user exports personal configuration with per-capability cloud models set
- **THEN** JSON MUST include `capability_cloud_models` map
- **AND** `version` field MUST remain 1

#### Scenario: Legacy import without cloud models

- **WHEN** user imports configuration without `capability_cloud_models`
- **THEN** import MUST succeed
- **AND** existing cloud model settings MUST NOT be cleared

#### Scenario: Invalid model id on import

- **WHEN** import contains unknown model id for a capability
- **THEN** system MUST coerce to valid Flash or Pro or fall back to default mapping for that capability
