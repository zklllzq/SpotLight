## ADDED Requirements

### Requirement: Feed cover load coordination across screens

The app MUST use a single global coordinator so all `FeedCard` instances sharing a cover URL observe the same load generation, failure state, and recovery.

#### Scenario: Cover succeeds on home list

- **WHEN** a feed cover URL loads successfully on the home screen
- **THEN** any other screen showing the same URL via `FeedCard` MUST display that cover without initiating a redundant network fetch if `ImageCacheRepository` already holds the image

#### Scenario: Cover fails then retries with backoff while visible

- **WHEN** a cover URL fails (Coil error after referer retry) and the card shows source logo fallback
- **THEN** the coordinator MUST schedule a retry when the card becomes visible again and the backoff interval has elapsed
- **AND** the UI MAY keep showing logo while retry runs in background

#### Scenario: Permanent logo after repeated failure

- **WHEN** a cover URL exhausts the configured maximum retry rounds without success
- **THEN** all `FeedCard` instances for that URL MUST show logo fallback until the user manually refreshes the feed list or a feed refresh completes that bumps the URL generation

#### Scenario: FeedItem metadata consistency

- **WHEN** two screens render `FeedCard` for the same `FeedItem.id`
- **THEN** title, cover URL, and displayed cover pixels MUST derive from the same `FeedItem` fields without screen-local alternate sources

### Requirement: DataStore authoritative cache for feed covers

When `ImageCacheRepository` contains an entry for a cover URL, the app MUST treat the image as cached even if Coil memory/disk caches were cleared.

#### Scenario: Coil cleared but DataStore hit

- **WHEN** Coil caches for a cover URL are empty but `ImageCacheRepository.getSync(url)` returns data
- **THEN** the feed cover loader MUST populate Coil from repository data and MUST NOT download from the network except during an active timeout-retry window for that URL
