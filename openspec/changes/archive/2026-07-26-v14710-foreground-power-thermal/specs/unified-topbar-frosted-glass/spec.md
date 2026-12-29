## ADDED Requirements

### Requirement: Top bar frosted dirty gate input

The top bar frosted consumer SHALL accept `GlassSampleDirtyGate` input (scroll state, press state, overlay state, rotation state, first-frame state) and follow the shell dirty gate policy from `liquid-glass-rendering`. The top bar blur/lens/transform parameters SHALL NOT change.

#### Scenario: Top bar follows shell gate

- **WHEN** shell dirty gate is live
- **THEN** top bar frosted consumer samples live (existing behavior)

#### Scenario: Top bar reuses previous frame when idle

- **WHEN** shell dirty gate is frozen (idle, no overlay, no rotation)
- **THEN** top bar frosted consumer reuses the previous frame's blur sample; visible frosted quality is unchanged

#### Scenario: Top bar forced live during overlay

- **WHEN** a Dialog / Panel / Menu overlay is open or animating
- **THEN** top bar frosted consumer is forced live (no stale frame while glass-on-glass overlay is visible)
