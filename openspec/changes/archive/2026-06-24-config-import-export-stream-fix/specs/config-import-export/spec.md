## ADDED Requirements

### Requirement: Streaming personal configuration import and export

The app MUST import and export personal configuration using streaming JSON (and ZIP bundle for podcasts) so that large `image_cache_data` and media payloads do not require holding the full config in heap memory.

#### Scenario: Large export completes without OOM

- **WHEN** the user exports configuration with hundreds of favorite articles and cached images
- **THEN** export MUST complete without process death and MUST write valid JSON (parseable `config.json` in ZIP)

#### Scenario: Import progress is monotonic

- **WHEN** import runs through decompress, parse, and apply stages
- **THEN** displayed progress percent MUST not decrease between stage updates

### Requirement: Additive configuration fields without CONFIG_VERSION bump

New export fields MUST be additive optional keys; `CONFIG_VERSION` MUST remain `1` unless explicitly bumped by a separate release decision.

#### Scenario: Legacy package without NI snapshots

- **WHEN** the user imports a package that has `not_interested` links but no `not_interested_feed_snapshots`
- **THEN** import MUST succeed and MUST backfill snapshots from feed/side caches where possible

### Requirement: Not-interested feed item snapshots round-trip

Export MUST include `not_interested_feed_snapshots` (link → `FeedItem`) for not-interested links when non-placeholder items exist in NI snapshot store or feed cache.

#### Scenario: NI list after import

- **WHEN** the user exports with not-interested entries that have titles, pub dates, and cover URLs
- **THEN** after import on a device without those items in live feed cache, the not-interested settings list MUST show the same title, date, and cover (not link-only 1970 placeholders)

### Requirement: LLM settings include foreground pre-vectorization switch

`llm_settings` MUST include `prevec_foreground_allowed` (boolean) for export and MUST restore it on import.

#### Scenario: Prevec foreground switch round-trip

- **WHEN** the user enables 「前台继续预向量化」 and exports configuration
- **THEN** import on another install MUST restore the switch to enabled
