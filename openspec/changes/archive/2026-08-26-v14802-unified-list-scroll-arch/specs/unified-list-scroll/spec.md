## ADDED Requirements

### Requirement: Unified list scroll session entry

The app MUST expose a single Compose entry `ProvideUnifiedListScroll` under `ui/unified/` that establishes `LocalFastScrolling` / `LocalListScrollInProgress` / list scroll session for consumer lists. News, podcast, settings main LazyColumn, and settings Lazy subpage scaffolds MUST obtain FastScrolling through this entry (thin wrappers allowed). DEBUG builds MAY emit `UnifiedListScrollDiag` diagnostics for attach/session/scroll/jank without changing release behavior.

#### Scenario: Settings main list is not a bare LazyColumn session

- **WHEN** `SettingsScreen` main list is composed
- **THEN** it MUST be wrapped by the unified list scroll entry (or a thin wrapper that only calls that entry)
- **AND** MUST NOT rely on an unscoped bare `LazyColumn` without FastScrolling locals

#### Scenario: News and podcast keep thin wrappers

- **WHEN** home feed or podcast list scroll providers are composed
- **THEN** they MAY keep `ProvideNewsFeedListScroll` / `ProvidePodcastListScroll` names
- **AND** those wrappers MUST delegate session establishment to the unified entry
- **AND** news MAY still pass BackToTop Lite session parameters through the wrapper

### Requirement: No uiPerformanceProtected on list scroll edges

List scroll start/stop paths that go through the unified entry MUST NOT call `UiPerformanceCoordinator.setUiPerformanceProtected` (or equivalent) solely because the user is scrolling a list.

#### Scenario: Guard forbids scroll-tied protect window

- **WHEN** unit/source guards for unified list scroll run
- **THEN** they MUST fail if the unified entry (or its thin wrappers) reintroduce scroll-edge `setUiPerformanceProtected` for list scrolling

### Requirement: Card motion skip follows FastScrolling only

Unified cards inside lists under the unified entry MUST NOT flip whole-list `animateItem` / radius tween solely from `LocalListScrollInProgress` slow-scroll edges. Skip-motion MUST follow `LocalFastScrolling` plus programmatic / overlay-hold / pane-drag policies already established for cards.

#### Scenario: Slow scroll does not rebuild whole-table card motion

- **WHEN** the user scrolls slowly with FastScrolling false
- **THEN** list cards MUST NOT globally toggle card motion/radius animation from scroll-in-progress alone

### Requirement: Solution C card backdrop pool gating

When liquid glass Solution C is enabled and the list hosts `UnifiedCard` consumers that need pooled backdrop, the unified entry MUST provide (or nest) the card backdrop pool. When Solution B is active, the pool MUST short-circuit and MUST NOT be created for that list session.

#### Scenario: Scheme B does not build settings card pool

- **WHEN** liquid glass is off (Solution B) and Settings main list is shown
- **THEN** the unified entry MUST NOT require creating a Solution C card backdrop pool

#### Scenario: Scheme C settings main list pools cards

- **WHEN** liquid glass is on (Solution C) and Settings main list shows UnifiedCards
- **THEN** the unified entry MUST enable the card backdrop pool path for that list

### Requirement: Non-Lazy settings subpage scroll bridge

`SettingsSubpageScaffold` (Column + `verticalScroll`) MUST publish a lightweight list-scroll-in-progress bridge compatible with the unified session semantics so glass/card consumers do not see a permanent idle or stuck scrolling state. The bridge MUST NOT invent FastScrolling true without real user scroll. Minimum manual QA coverage MUST include: LLM settings, AI capability settings, Cloud LLM settings, DeepSeek settings.

#### Scenario: Non-Lazy subpage scroll marks in-progress only while scrolling

- **WHEN** the user drags a `SettingsSubpageScaffold` column
- **THEN** scroll-in-progress local MUST become true during the gesture/fling window
- **AND** MUST return to false after settle
- **AND** MUST NOT stay true while idle

#### Scenario: Bridge failure does not fake continuous scrolling

- **WHEN** the non-Lazy bridge cannot observe scroll reliably
- **THEN** it MUST degrade to idle (false) rather than stuck true
- **AND** MUST NOT force FastScrolling true

### Requirement: Dead toolbar scroll state must not drive composition

Tab shell nestedScroll handlers MUST NOT keep writing a `toolbarVisible`-style state that no longer drives the portrait bottom tab visibility. Bottom tab show/hide MUST continue to use the existing `portraitBottomTabScrollVisible` (or successor) path. Before removing writes, implementation MUST verify no remaining readers of the dead state beyond restore-on-tab-change helpers being deleted with it.

#### Scenario: Portrait bottom tab ignores removed toolbarVisible

- **WHEN** the user scrolls home/podcast/settings lists in portrait
- **THEN** bottom tab visibility MUST still follow the existing non-dead scroll policy
- **AND** MUST NOT regress to depending on the removed toolbarVisible write path

### Requirement: Session WIP absorbed with guards

`HomeSnapshotDrawMode.DirectDraw` for normal scrolling, podcast list card pool + constant snap `animateItem`, and off-screen home tab unload (`composeHomeTabLayer` / keep-alive) MUST ship in the same change as the unified entry, each covered by unit guards or existing regression tests named in tasks.

#### Scenario: DirectDraw remains for normal scroll

- **WHEN** home snapshot layer draws during normal list scrolling (not freeze/blit window)
- **THEN** draw mode MUST remain DirectDraw (`drawContent`) per existing helper contract
