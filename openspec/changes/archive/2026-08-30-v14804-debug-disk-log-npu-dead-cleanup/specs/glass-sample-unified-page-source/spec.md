## ADDED Requirements

### Requirement: Page-body capsules skip nested live sample

A `UnifiedCapsuleButton` drawn in page body without an explicit in-card/top-bar/panel chrome background MUST set `LocalSkipNestedGlassSampling` so it does not live-sample the page cover or video. Call sites that already use a capsule for speed or “open in …” MUST keep `UnifiedCapsuleButton`. They MUST NOT be rewritten to `UnifiedOptionValue` to fix color.

#### Scenario: Podcast fullscreen speed stays a capsule

- **WHEN** the podcast fullscreen speed control is shown over cover art
- **THEN** it MUST remain a `UnifiedCapsuleButton`
- **AND** MUST skip nested live glass sampling so its chrome matches in-card capsules

#### Scenario: Feed video open-in capsule matches card

- **WHEN** an in-page “在 XXX 打开” capsule is drawn over video or cover
- **THEN** it MUST skip nested live glass sampling
- **AND** MUST NOT swap the component type to fix color
