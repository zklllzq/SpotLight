## ADDED Requirements

### Requirement: List card pool follows B/C dispatch

List sessions that optionally provide `UnifiedCard` backdrop pools MUST create the pool only under Solution C (liquid glass on). Under Solution B, pool creation MUST short-circuit. Scroll performance work MUST NOT disable visible card glass, force tint-only chrome, strip Haze on Solution B page sources, or remove press transforms.

#### Scenario: No tint-only while list scrolling

- **WHEN** the user scrolls a list that shows UnifiedCards with glass
- **THEN** visible card chrome MUST keep the active B/C blur backend
- **AND** MUST NOT switch to tint-only for the duration of scrolling

#### Scenario: Scheme B list session skips pool

- **WHEN** Solution B is active
- **THEN** list scroll session MUST NOT build a Solution C card backdrop pool
