## ADDED Requirements

### Requirement: Tag long press opens unified menu via overlay publish

Topic classification tag chips MUST open `UnifiedMenu` through the global overlay publish path when the user long-presses a tag. Implementation MUST NOT add duplicate `UnifiedMenuOverlayProvider` at screen level when root provider exists.

#### Scenario: Follow topic tag long press

- **WHEN** user long-presses a tag in `TopicTagChipWithMenuGrid` on the follow-topics screen
- **THEN** logcat MUST show `UniMenuFix publish` with TopStart alignment
- **AND** menu items for hide/rename/reassign MUST be visible

#### Scenario: Top bar menu still works

- **WHEN** user opens the follow-topics top-bar more menu on the same screen
- **THEN** menu MUST publish and render as before

### Requirement: Tag menu uses persistent UnifiedMenu composition

Tag context menus MUST keep `UnifiedMenu` in composition with `expanded` driven by state (same pattern as top-bar menus), not conditional first-compose inside long-press branch only.

#### Scenario: Pager page two tag menu

- **WHEN** user long-presses a tag on page two of the tag pager
- **THEN** menu MUST publish with valid non-zero anchor bounds
