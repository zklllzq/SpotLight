## ADDED Requirements

### Requirement: Overlay backdrop blur fades from zero and back to zero

Unified Panel and Unified Dialog page-backdrop blur MUST start at intensity 0 when the overlay begins to appear, and MUST return to 0 when the overlay finishes hiding. Dim may keep its existing eased curve. Blur MUST NOT jump from a mid-fade value to 0 when the overlay is dismissed. Live Solution C backdrop MUST remain; tint-only, Haze, and `FLAG_BLUR_BEHIND` MUST NOT be used to hide the snap.

#### Scenario: Opening fades blur in from 0

- **WHEN** the user opens a Unified Panel or Unified Dialog
- **THEN** overlay backdrop blur intensity MUST begin at 0 and increase with the overlay progress
- **AND** MUST NOT start at a non-zero quantized step while the overlay is still appearing from hidden

#### Scenario: Closing fades blur to 0 without a snap

- **WHEN** the user dismisses that overlay
- **THEN** overlay backdrop blur MUST decrease continuously to 0
- **AND** MUST NOT fade part-way and then jump to 0
