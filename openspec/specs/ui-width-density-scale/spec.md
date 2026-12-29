# ui-width-density-scale Specification

## Purpose

按 `Configuration.smallestScreenWidthDp` 缩放 Compose `Density`，并在大屏最小宽度上冻结比例，避免控件过小。

## Requirements

### Requirement: Large smallest-width density freeze

Compose UI width density scaling MUST use design baseline `360` for `Configuration.smallestScreenWidthDp` at or below `600`. When `smallestScreenWidthDp` is greater than `600`, the scale MUST freeze at the midpoint between `360/411` and `1.0` (approximately `0.938`) instead of continuing to shrink toward the previous `0.75` floor. Overlay/Dialog hosts MUST continue to re-apply `ProvideUiWidthDensity` when their VRI falls back to platform density.

#### Scenario: Tablet sw freezes mid scale

- **WHEN** `smallestScreenWidthDp` is `700`
- **THEN** `uiWidthDensityScale(700)` MUST equal `(360/411 + 1) / 2`
- **AND** MUST NOT equal `0.75`

#### Scenario: Phone sw unchanged

- **WHEN** `smallestScreenWidthDp` is `411`
- **THEN** `uiWidthDensityScale(411)` MUST equal `360/411`
