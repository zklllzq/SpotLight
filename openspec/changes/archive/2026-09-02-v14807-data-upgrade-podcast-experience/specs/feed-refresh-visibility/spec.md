## ADDED Requirements

### Requirement: Visible list ahead of incoming snapshot must not be replaced

When the in-memory home feed already contains article links that an incoming warmup or disk snapshot lacks, the app MUST NOT replace the whole visible list with that older snapshot. Launch auto-refresh and manual refresh MUST share one job so tapping refresh cancels auto-refresh.

#### Scenario: New cards must not vanish under older cache

- **WHEN** the visible list already shows links that the incoming cache snapshot does not contain
- **THEN** `loadFromCacheOnly` and deferred flush MUST skip whole-list replacement
- **AND** MUST NOT rewrite last-loaded signatures as if the older snapshot won

#### Scenario: Manual refresh cancels launch auto-refresh

- **WHEN** the user pulls to refresh while launch auto-refresh is still running
- **THEN** the auto-refresh job MUST be cancelled
- **AND** the manual refresh MUST own the shared refresh job
