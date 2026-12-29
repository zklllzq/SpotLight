## ADDED Requirements

### Requirement: Rotation remount state preservation architecture

The adaptive UI layer SHALL preserve in-page state across portrait/landscape remount for L2/L3/L4 settings and child panes via `RotationPageStatePreserver` and `RotationDataBootstrap`, without merging portrait overlay and landscape pane Compose trees or changing BackHandler/substack push-pop routes.

#### Scenario: Remount does not reset hoisted list scroll

- **WHEN** a settings L2 page with hoisted `LazyListState` rotates
- **THEN** main list scroll position SHALL remain as before rotation

### Requirement: Landscape settings L2 push navigation animation

Landscape settings L2 SHALL use push-style horizontal transitions for subpage open/close in the right pane, aligned with portrait L2 slide expectations.

#### Scenario: Landscape subpage slide matches portrait intent

- **WHEN** opening the same L2 subpage in landscape and portrait
- **THEN** both orientations SHALL present horizontal slide enter animation (not fade-only replace)
