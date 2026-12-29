## MODIFIED Requirements

### Requirement: Top bar frosted placement

UnifiedTopBar chrome SHALL be composed via Scaffold-level floating portal sharing the unified page glass sample source; per-screen dual listBackdrop/menuSampleBackdrop hosts SHALL be deprecated for top bar glass sampling.

#### Scenario: Home screen scroll

- **WHEN** user scrolls home feed with top bar visible
- **THEN** top bar blur SHALL not require a separate per-screen listBackdrop recording pass
