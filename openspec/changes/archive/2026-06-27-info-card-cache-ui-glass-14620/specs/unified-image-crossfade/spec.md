## ADDED Requirements

### Requirement: Static remote images crossfade on upgrade

Static remote images MUST transition with alpha crossfade when upgrading from placeholder, thumbnail, preview, or cache-miss state to the final decoded bitmap.

#### Scenario: Article body preview to HD

- **WHEN** an article static image block displays a preview then loads a higher-resolution decode
- **THEN** the transition MUST use alpha animation without a visible hard flash

#### Scenario: Feed cover network to cached bitmap

- **WHEN** a feed card cover transitions from logo/placeholder to downloaded or DataStore-backed bitmap
- **THEN** the transition MUST use alpha crossfade

#### Scenario: Video poster load

- **WHEN** `UnifiedImage` displays a remote video poster or player cover
- **THEN** successful decode MUST crossfade from loading/placeholder state when `crossfadeDurationMs > 0`

#### Scenario: GIF excluded

- **WHEN** content is rendered with `UnifiedAnimatedImage` or animated GIF
- **THEN** crossfade requirements MUST NOT apply and animation behavior MUST remain unchanged
