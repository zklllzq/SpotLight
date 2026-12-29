## ADDED Requirements

### Requirement: My Habits page group cards unified

The "我的习惯" (MyAiProfileScreen) page's three groups — 关注主题 (followed topics) / 关注标签 (followed tags) / 近期阅读 (recent reads) — MUST be refactored from `UnifiedCardContainer` + card-internal custom Row titles to `UnifiedSectionLabel` group labels + `UnifiedCard` content cards. Internal tags MUST continue using `UnifiedTag`. Recent reads list items MUST preserve per-item click via `UnifiedCard(onClick = {})` empty click + internal `Column.clickable`, NOT whole-card onClick.

#### Scenario: Three groups use UnifiedSectionLabel + UnifiedCard

- **WHEN** the user opens the "我的习惯" page
- **THEN** each of the three groups (关注主题 / 关注标签 / 近期阅读) MUST render a `UnifiedSectionLabel` group label followed by a `UnifiedCard` content card
- **AND** MUST NOT use card-internal custom Row titles for group headers

#### Scenario: Recent reads per-item click preserved

- **WHEN** the user taps an individual recent-read item inside the 近期阅读 card
- **THEN** the per-item click handler MUST fire (navigating to the article)
- **AND** the whole-card `UnifiedCard(onClick = {})` MUST be empty (no whole-card navigation)
- **AND** the card press animation MUST NOT interfere with the per-item click
