## ADDED Requirements

### Requirement: HDR and Live badges use display copy

Visible badge strings HDR and Live MUST be formatted only through DisplayCopyGateway and rendered with DisplayText or equivalent display wrappers. Screen/business MUST NOT use raw Material Text for those badges.

#### Scenario: Dual badges spaced

- **WHEN** an in-scope image is both Live and HDR-rendering
- **THEN** both badges MUST appear top-start in a row with 8.dp gap and display-copy rendering
