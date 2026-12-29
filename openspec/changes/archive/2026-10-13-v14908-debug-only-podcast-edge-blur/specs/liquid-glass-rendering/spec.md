## ADDED Requirements

### Requirement: Edge blur stays strong without crossing a pane boundary

Unified glass that sits near a screen edge, or near the landscape parent-child split, MUST keep a blur strength comparable to the middle of that same glass. The fix MUST cover the blur kernel with an opaque edge of that pane's own background inside the existing single recording. It MUST NOT redraw the recorded sample extra times. The glass MUST NOT be drawn across the parent-child split or the side rail to fake a stronger edge. The system MUST NOT add a new sample-recording layer for this fix. The system MUST NOT remove Backdrop, switch to tint-only, or lower the blur floor to hide the weak edge.

#### Scenario: Screen edge

- **WHEN** a unified glass surface is drawn against a screen edge
- **THEN** the blur at that edge is not visibly weaker than the blur in the middle of the same surface

#### Scenario: Landscape split

- **WHEN** unified glass is drawn beside the landscape parent-child split
- **THEN** the blur beside the split is not visibly weaker than the middle
- **AND** the glass does not paint across the split into the other pane
