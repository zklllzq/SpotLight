## ADDED Requirements

### Requirement: UnifiedDialog overflow-only vertical edge fade

When `UnifiedDialog` scrollable content exceeds its maximum height, the dialog MUST show top and/or bottom 16dp overlay fades using the same overflow-only rules as `VerticalScrollWithFadeEdge`.

#### Scenario: Short dialog content

- **WHEN** dialog title, body, and custom content fit within the scroll area without scrolling
- **THEN** no top or bottom fade overlays MUST be visible

#### Scenario: Long dialog content scrolled

- **WHEN** the user can scroll dialog content vertically
- **THEN** fade overlays MUST appear only at edges where additional content exists off-screen
- **AND** overlays MUST NOT use DstIn content clipping

#### Scenario: Keyboard changes scroll extent

- **WHEN** the software keyboard opens or closes and changes scroll max value
- **THEN** fade visibility MUST update according to the current scroll state without crashing
