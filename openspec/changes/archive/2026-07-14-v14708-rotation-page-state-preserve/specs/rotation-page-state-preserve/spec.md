## ADDED Requirements

### Requirement: Rotation page state preserver

The system SHALL provide `RotationPageStatePreserver` in `ui/adaptive` storing per `pageKey` process-level `selectedFilter`, `selectedFilterTags`, and `presented`. `rememberRotationPageState(pageKey)` SHALL expose read/write for Composable layers. `SettingsSubPageRemountMemory` and `ArticleHeavyContentGateMemory` SHALL delegate to this preserver without removing their public APIs.

#### Scenario: L2 topic classification retains selection across rotation

- **WHEN** the user selects a topic and tags on Topic Classification L2 and rotates the device
- **THEN** `selectedFilter` and `selectedFilterTags` SHALL match pre-rotation values
- **AND** `presented` SHALL be true so heavy content gate is skipped on remount

#### Scenario: Article heavy content gate equivalence

- **WHEN** `ArticleHeavyContentGateMemory.markPresented(contentKey)` is called
- **THEN** the corresponding Preserver page state `presented` SHALL be true
- **AND** regression tests SHALL assert equivalence with legacy gate behavior for the same contentKey

### Requirement: Rotation data bootstrap

The system SHALL provide `collectAsStateWithBootstrap` in `ui/adaptive/RotationDataBootstrap.kt` using process-level `lastValue` holders updated on each Flow emission. ReadLater, NotInterested, Topic classification flows, and InferenceTaskDetail historyRecords SHALL use bootstrap to avoid empty initial flash and erroneous selection reset.

#### Scenario: Read later entries bootstrap on remount

- **WHEN** Read Later L2 remounts after rotation before Flow emits
- **THEN** UI SHALL initial-render from bootstrap lastValue
- **AND** SHALL NOT flash empty state if bootstrap had entries

### Requirement: Selection settle gate

The system SHALL expose `shouldResetSelection(currentSelected, validKeys, dataSettled)` in `ui/unified/UnifiedListAnimations.kt`. Reset SHALL occur only when `dataSettled` is true and `currentSelected` is not in `validKeys`.

#### Scenario: Unsettled data does not reset selection

- **WHEN** `dataSettled` is false and `currentSelected` is non-null
- **THEN** `shouldResetSelection` SHALL return false

### Requirement: Remount list animation suppression

When Preserver `presented` is true for a page, the system SHALL provide `LocalHomeFeedSkipInitialListAnimations = true` only within that page's Composable subtree (not at Home/Feed root). MyAiProfile SHALL NOT use a fixed 480ms delay to restore animations.

#### Scenario: Remount skips initial animateItem only

- **WHEN** a presented L2 page remounts after rotation
- **THEN** list item placement animation SHALL be suppressed for the remount frame window
- **AND** subsequent data changes MAY animate normally

### Requirement: Filter row scroll hoist

`AdaptivePaneScrollStates` SHALL provide saveable `LazyListState` for topic classification topic row and read later category row, passed to `UnifiedTopBarFilterTagRow`.

#### Scenario: Topic row scroll retained across rotation

- **WHEN** the user scrolls the topic filter row horizontally and rotates
- **THEN** the filter row scroll position SHALL be restored

### Requirement: Podcast tab article scroll namespace

Podcast tab article scroll SHALL use a single saveable namespace `podcast:article_pane` for both portrait overlay and landscape child stack article pane.

#### Scenario: Portrait and landscape share article scroll

- **WHEN** the user scrolls an article in podcast tab portrait and rotates to landscape on the same article
- **THEN** scroll position SHALL be preserved via the unified namespace

### Requirement: Landscape settings L2 push transition

Landscape settings L2 subpages in `LightSpotHomeTabPagerLayers` SHALL use `PaneNavDirection.Push` (horizontal slide enter/exit) instead of Replace-only fade.

#### Scenario: Landscape L2 enters with slide

- **WHEN** the user opens a settings L2 subpage in landscape
- **THEN** the subpage SHALL enter with horizontal slide animation consistent with portrait L2

### Requirement: Portrait L2 overlay enter animation

`PortraitForegroundPageCaptureHost` SHALL preserve a stable composition path when `active` toggles so inner `AnimatedVisibility` L2 enter/exit slide animations are not swallowed; the host Box SHALL NOT draw full-screen opaque background before the sliding content.

#### Scenario: L1 visible during L2 enter

- **WHEN** the user opens a settings L2 subpage in portrait
- **THEN** the settings L1 list SHALL remain visible underneath while L2 slides in

## MODIFIED Requirements

### Requirement: Adaptive pane scroll state registry

The adaptive scroll state registry SHALL include filter-row LazyListState keys for settings L2 topic and read-later category rows, and SHALL register podcast article pane under `podcast:article_pane` for both portrait and landscape podcast article surfaces.

#### Scenario: Settings subpage scroll keys unchanged

- **WHEN** existing settings L2 main list scroll states are restored
- **THEN** existing `settings:*` saveable keys SHALL continue to work
