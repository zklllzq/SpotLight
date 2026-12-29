## ADDED Requirements

### Requirement: Panel scrim and blur follow sheet drag fraction

When the user drags the UnifiedPanel sheet handle or performs a follow-hand collapse, the backdrop scrim opacity and background blur MUST track the sheet visible fraction continuously.

#### Scenario: Follow-hand expand

- **WHEN** the user drags the panel from hidden toward expanded
- **THEN** scrim darkness and background blur MUST increase proportionally with sheet fraction
- **AND** MUST NOT jump to full brightness before the sheet reaches expanded

#### Scenario: Follow-hand collapse

- **WHEN** the user drags the panel from expanded toward hidden
- **THEN** scrim and blur MUST decrease proportionally until hidden

### Requirement: Panel body scroll does not collapse sheet

Vertical scrolling inside panel body content MUST NOT drive BottomSheet collapse when content overflows.

#### Scenario: Long panel list scroll

- **WHEN** the user scrolls panel body content that exceeds allocated height
- **THEN** only the inner scroll container MUST scroll
- **AND** the sheet MUST NOT collapse from body drag gestures

### Requirement: Handle upward release re-expands partial collapse

When the user partially collapses the panel via the handle and then drags upward before fully hidden, releasing MUST restore expanded state.

#### Scenario: Partial collapse then upward flick

- **WHEN** the user drags the handle down but not to hidden, then drags upward and releases
- **THEN** the panel MUST animate back to expanded
- **AND** MUST NOT continue collapsing to hidden
