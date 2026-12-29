## ADDED Requirements

### Requirement: AI-mode filter results must not poison section cache

When date, source, or status filters are applied in AI mode, the home `feedSectionsAndLabels` asynchronous cache MUST NOT store the filtered heap list as the unfiltered sections snapshot. Switching back to "all sources" or leaving AI mode MUST recompute from unfiltered feed data.

#### Scenario: Leave AI mode after filtering

- **WHEN** the user filters sources in AI mode and then switches back to the ordinary list with all sources
- **THEN** the ordinary list MUST show the unfiltered feed
- **AND** MUST NOT reuse the filtered heap snapshot as cached sections

### Requirement: New-article triage flush is visible this session

When new home articles trigger an automatic triage rerun, the visible AI-mode list MUST receive the new heaps in the current session. The app MUST NOT mark last-loaded complete in a way that requires a second cold start to see the new heaps.

#### Scenario: New articles appear without second cold start

- **WHEN** a refresh brings new articles and automatic triage finishes
- **THEN** the AI-mode list MUST show heaps that include those articles before the process is killed
- **AND** MUST NOT require a second cold start solely to flush that result

### Requirement: AI-mode list updates when feed items apply

When auto or manual refresh writes new home-feed items, the AI-mode visible heaps MUST recompute in the same write. New or leftover articles MUST appear without waiting for a later combine tick or a second cold start.

#### Scenario: Auto refresh while AI list is showing

- **WHEN** the user is in AI mode and an automatic feed refresh applies new items
- **THEN** the AI-mode list MUST show those items in an existing heap or 未分类 in the same session
- **AND** MUST NOT keep the pre-refresh heap snapshot as the only visible list
