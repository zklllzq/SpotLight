## ADDED Requirements

### Requirement: Podcast transport tint-only chrome

Podcast card secondary buttons and full-screen player transport controls (except primary play when using solid container) SHALL NOT perform live backdrop blur sampling; they SHALL retain Solution C visual tokens (scrim, elevation, interactive chrome deform). Live blur MUST NOT be suppressed as a press-time tint-only fallback (ANR cheat).

#### Scenario: Podcast card on scheme C

- **WHEN** user views podcast feed card
- **THEN** circle transport buttons SHALL render with tint-only profile without layerBackdrop sampling

#### Scenario: Pressed transport button

- **WHEN** user presses a podcast transport button
- **THEN** interactive chrome deform and glow SHALL remain enabled; live blur SHALL NOT be suppressed as tint-only press fallback

### Requirement: Dense tag tint-only chrome

Large selectable UnifiedTag in follow-topic page and tag selection panel grids SHALL NOT use live frosted blur; unselected state SHALL use strengthened secondaryContainer background while preserving interactive chrome.

#### Scenario: Unselected tag in selection panel

- **WHEN** user views tag selection panel with unselected tags
- **THEN** tags SHALL show visible unselected background fill without live blur sampling

#### Scenario: Tag long press menu

- **WHEN** user long-presses a tag and opens UnifiedMenu
- **THEN** menu SHALL sample the current full-page source (no MenuSampleOrigin split)
