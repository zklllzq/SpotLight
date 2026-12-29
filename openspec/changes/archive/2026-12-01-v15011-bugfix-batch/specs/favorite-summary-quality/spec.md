## ADDED Requirements

### Requirement: Parse failure is distinct from empty-shell regenerate

A favorite on-device result that cannot be parsed as a JSON object MUST follow the structured-parse force-unload retry policy. The existing empty JSON shell regenerate (empty fields inside a valid object) MUST remain limited to one cheap regenerate without unload.

#### Scenario: no_json_object is not empty-shell path

- **WHEN** favorite parse fails because no JSON object is present
- **THEN** the system MUST NOT treat that failure as the empty-shell single regenerate path
- **AND** MUST use the structured-parse recovery that force-unloads on retry
