## ADDED Requirements

### Requirement: Five-capability image cache pipeline

Image cache for feed covers, article static images, article GIFs, and fullscreen images MUST implement: persist original bytes, query before network, 7-day prune for non-favorited aged items, single-file per URL in repository store, and repository-first resolve.

#### Scenario: Offline article body image

- **WHEN** repository contains original bytes for an article body image URL and network is unavailable
- **THEN** UI MUST display from repository without HTTP fetch

#### Scenario: GIF persist and query

- **WHEN** an article GIF loads successfully once
- **THEN** system MUST persist original GIF bytes to repository
- **AND** subsequent loads MUST query repository before network

### Requirement: Repository delete and binary stream APIs

`ImageCacheRepository` MUST expose delete-by-URL and binary stream write APIs used by `ImageCacheWriter` without UI importing `ImageCacheDataStore` directly.

#### Scenario: Prune removes repository file

- **WHEN** prune policy marks a URL for eviction
- **THEN** system MUST delete the repository file for that URL and evict Coil disk entry

### Requirement: Referer single-key migration

Feed cover cache MUST use a single URL key per cover with in-request Referer retry on miss. Legacy dual-key Referer variants MUST be removed from `FeedCoverImageCacheKeys` and Coil cleaner retain sets.

#### Scenario: Upgrade after dual-key era

- **WHEN** user upgrades from a build that used separate Referer/no-Referer keys
- **THEN** first load MAY miss cache and re-fetch once with Referer retry
- **AND** UPGRADE.md MUST document one-time re-fetch behavior

#### Scenario: Referer-required CDN cover

- **WHEN** cover URL requires Referer header on first fetch
- **THEN** loader MUST retry with Referer on same canonical key before failing

### Requirement: No JPEG recompression on persist

Repository persist MUST store HTTP original bytes (or Coil disk stream copy). JPEG quality 85 recompression path MUST be removed for covers and article static images.

#### Scenario: Persist cover from Coil disk

- **WHEN** Coil disk holds downloaded cover bytes
- **THEN** writer MUST stream-copy bytes to repository without re-encoding
