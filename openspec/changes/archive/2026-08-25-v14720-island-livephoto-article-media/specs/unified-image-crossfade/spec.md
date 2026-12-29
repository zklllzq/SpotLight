## ADDED Requirements

### Requirement: Live frame changes follow still/GIF crossfade rules

Cover, playing, last-frame, and release-to-cover transitions for Live Photo MUST follow `unified-image-crossfade` rules for still vs animated content. The system MUST NOT flash an unrelated crossfade on Cached article stills or skip GIF exclusions.

#### Scenario: Release returns to cover without flash

- **WHEN** the user releases after Live playback
- **THEN** the cover frame MUST return without a full-image static crossfade flash on cached article stills
