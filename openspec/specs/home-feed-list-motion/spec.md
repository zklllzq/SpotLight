# home-feed-list-motion Specification

## Purpose
Defines the card-list soft motion band for LightSpot: soft enter and leave on news cards (home tab versus search on one list), topic-follow cards, read-later cards, inference-task cards, the podcast TAB list, and the RSS subscription list. Shared names MUST describe this band (`CardListSoft*`), not home-feed-only owners. Staggered arrival of new cards, no enter on the first cold-start home appearance, and the same band on AI full-results and topic “查看更多” lists. Displacement keeps the existing bouncy placement. Remaining lists that still use the unified default MUST keep 320ms tween placement.

## Requirements

### Requirement: News cards use the soft enter and leave band

Cards on the home news list, topic-follow list, read-later list, inference-task list, podcast TAB list, and RSS subscription list MUST enter with a 450ms fade plus a short upward slide, and MUST leave with a 300ms fade plus a scale to 0.94. Cards that stay on screen MUST keep the existing low-stiffness medium-bouncy placement. Card height MUST NOT use a spring. Those lists MUST call the shared `CardListSoft*` enter, leave, stagger, and spring-placement definitions; they MUST NOT re-implement the timings, and the shared names MUST NOT be home-feed-only (`HomeFeed*` / `newsFeed*`). Remaining unified default lists MUST keep 320ms tween placement.

#### Scenario: Mode switch keeps staying cards and soft-leaves the rest

- **WHEN** the user switches between the ordinary home list and AI topic heaps
- **THEN** cards that remain MUST move with the existing bouncy placement
- **AND** cards that leave MUST fade out over 300ms and scale to 0.94
- **AND** newly appearing cards MUST fade in over 450ms with a short upward slide

#### Scenario: Ordinary date filter brings off-screen cards to the top

- **WHEN** the ordinary home list is filtered so remaining cards were not on screen (for example two or more days earlier)
- **THEN** those cards MUST enter with the 450ms fade and short upward slide at their new position
- **AND** MUST NOT spring from their old far-away list index
- **AND** cards that were already on screen MUST keep the existing bouncy placement

#### Scenario: Off-screen staying cards enter in place on every soft-band list

- **WHEN** a shared card-list soft-band list is filtered, regrouped, added to, or deleted from so remaining cards were not on screen
- **THEN** those cards MUST enter with the 450ms fade and short upward slide at their new position
- **AND** MUST NOT spring from their old far-away list index
- **AND** this MUST apply to home, followed-topic, read-later, inference-task, podcast TAB, RSS, AI full-results, and topic “查看更多”
- **AND** cards that were already on screen MUST keep the existing bouncy placement

#### Scenario: Followed-topic, read-later, inference-task, podcast TAB, and RSS lists share the soft band

- **WHEN** the user filters followed-topic cards, filters or swipe-dismisses read-later cards, adds / regroups inference tasks, filters / adds / deletes podcast TAB cards, or adds / deletes RSS sources
- **THEN** those lists MUST use the same card-list soft enter, leave, and bouncy placement as the home news list
- **AND** MUST NOT keep a private 200ms / 140ms / 320ms tween or 0ms snap for those card identity changes

### Requirement: New cards stagger at most eight then arrive together

Only newly appearing item identities MAY stagger. Stagger MUST be 45ms per new identity, covering at most the first eight new identities. Any additional new identities MUST appear together with the eighth. That outcome MUST count as done. Staying identities MUST NOT receive stagger delay.

#### Scenario: More than eight new cards

- **WHEN** a list update introduces more than eight new card identities
- **THEN** the first eight new identities MUST stagger by 45ms each
- **AND** the remaining new identities MUST become visible together with the eighth
- **AND** this MUST be treated as a successful soft arrival, not a defect

#### Scenario: Staying cards are not delayed

- **WHEN** a list update keeps some cards and adds new ones
- **THEN** staying cards MUST NOT wait on the new-card stagger clock

### Requirement: Latest search keys interrupt in-flight motion

When the home search query changes and a new set of list identities arrives before the previous enter or leave has finished, the system MUST apply the latest identity set immediately. The system MUST NOT queue the previous generation until it finishes.

#### Scenario: User types another character during enter

- **WHEN** the user changes the search text while cards are still entering or leaving
- **THEN** the list MUST start enter and leave from the newest identity set
- **AND** MUST NOT finish the previous generation first

### Requirement: Cold-start first appearance has no enter

The first time the home news list appears after a cold start, cards MUST be shown in their settled state with no enter fade, slide, or stagger. Later list transformations after that first appearance MAY use the soft band, except while back-to-top, fling, or an overlay hold is suppressing motion.

#### Scenario: First home list draw after process start

- **WHEN** the app cold-starts and the home news list first becomes visible
- **THEN** cards MUST appear without enter fade, slide, or stagger
- **AND** a later ordinary-to-AI switch MUST still use the soft enter and leave band

### Requirement: Home and search stay one list with instant snap when already scrolled

The home tab and home search MUST share one news list. Card identities for the same article link MUST stay stable across search mode so staying cards can reflow. If the list is already scrolled away from the top when search opens, the list MUST jump to the top instantly. The system MUST NOT play the 380ms back-to-top animation for that search-enter case. If the list is already at the top, staying cards MAY reflow with the soft band.

#### Scenario: Search from a scrolled list

- **WHEN** the user opens home search after scrolling the home list down
- **THEN** the list MUST arrive at the top in one instant snap
- **AND** MUST NOT play the 380ms back-to-top animation

#### Scenario: Same article stays across search

- **WHEN** an article remains in both the home list and the search results
- **THEN** that card MUST keep a stable identity and reflow in place
- **AND** MUST NOT unmount and replay a full enter as a new card

### Requirement: Soft motion MUST NOT degrade glass or chip chrome

If list motion feels heavy, the system MUST keep Solution C live blur, press bounce, and frozen chip margins. Using tint-only glass, stripping press bounce, or changing frozen chip padding or row height to make the list feel smoother is a failed delivery of this capability.

#### Scenario: Jank is not solved by stripping visuals

- **WHEN** news-card enter and leave are lengthened
- **THEN** list cards MUST still use live blur when a page backdrop exists
- **AND** press bounce on tags and buttons MUST remain visible
- **AND** chip row padding and height MUST stay at the frozen values

### Requirement: Empty soft-band lists keep the column mounted

Podcast TAB and inference-task lists that use the soft band MUST keep their `LazyColumn` mounted when the item list is empty. The empty-state UI MUST overlay that column. Unmounting the column into an empty `Box` to skip leave motion is a failed delivery.

#### Scenario: Empty podcast or inference list still has a column

- **WHEN** the podcast TAB or inference-task list has no cards
- **THEN** the existing `LazyColumn` MUST remain composed
- **AND** the empty-state label MUST appear over it
- **AND** the page MUST NOT replace the column with an empty `Box`

### Requirement: Read-later category change does not steal scroll

When the read-later list changes category, the list MUST rebind the first visible item to index 0 only if the list is already at the start (`firstVisibleItemIndex == 0` and `firstVisibleItemScrollOffset == 0`). If the user has already scrolled away, the system MUST NOT jump back to the top.

#### Scenario: Switch category while already at the start

- **WHEN** the read-later list is at the start and the user switches category
- **THEN** the new batch MUST be pinned at index 0

#### Scenario: Switch category after scrolling

- **WHEN** the user has scrolled the read-later list away from the start and then switches category
- **THEN** the list MUST NOT request scroll to item 0

### Requirement: Summary height moves the indicator and the feed together

When the home summary card changes height because the user swipes pages, the card content changes, or the card expands or collapses, the page indicator and the feed list below MUST move with that same height change. The indicator MUST NOT finish moving while the feed list waits on a later animation.

#### Scenario: Expand moves both

- **WHEN** the user expands or collapses the summary card
- **THEN** the indicator and the first feed row MUST change position together for that height change

#### Scenario: Page swipe moves both

- **WHEN** the user swipes from one summary page to another and the pages have different heights
- **THEN** the indicator and the feed list MUST follow the same height motion
