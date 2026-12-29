## ADDED Requirements

### Requirement: Menu chrome haze prefers page content snapshot

`resolveMenuChromeHazeSnapshot()` MUST return `LocalPageContentHazeState.current` when non-null before `LocalTopBarHazeState`, `LocalFrostedBackdropHazeState`, or shell fallbacks.

#### Scenario: Podcast top bar plus menu

- **WHEN** user opens a top-bar overflow menu on a tab with frosted top bar and filter row
- **THEN** menu backdrop haze MUST sample the full page content snapshot including top bar and filter region
- **AND** MUST NOT sample only the page body below the top bar

#### Scenario: Page content unavailable fallback

- **WHEN** `LocalPageContentHazeState.current` is null
- **THEN** the resolver MUST fall back through the existing TopBar → FrostedBackdrop → shell chain without crashing

### Requirement: Vertical scroll fade frosted fallback in overlay host

When `LocalOverlayChromeHost.current` is true and `LocalOverlayHazeState` is null, `resolveVerticalScrollFadeHazeState()` MUST fall back to `LocalFrostedBackdropHazeState` then `LocalPageContentHazeState` within the same VRI. It MUST NOT sample cross-VRI page haze.

#### Scenario: Panel list vertical fade

- **WHEN** unified panel scroll content uses `VerticalScrollWithFadeEdge` with frosted edges inside overlay chrome host
- **THEN** fade overlays MUST use frosted upper-layer masks when a same-VRI haze source is available
- **AND** MUST NOT render solid-color fade bands when frosted chain resolves

### Requirement: Menu haze acceptance matrix

Release QA MUST verify menu haze sampling on: podcast top-bar plus menu, home top-bar menu, settings split-pane/subcompose menu, and article overlay menu. Subcompose scenarios MUST remain acceptable with fallback chain (no blank or frozen menu).

#### Scenario: Settings subpage menu

- **WHEN** user opens a menu on a settings subpage in split or subcompose layout
- **THEN** menu MUST render and dismiss without freeze
- **AND** haze MUST use PageContent or documented fallback without cross-VRI sampling
