## ADDED Requirements

### Requirement: Repository-first feed cover resolve

Feed cover loading MUST consult `ImageCacheRepository` before issuing a network Coil request for the same URL.

#### Scenario: Repository hit skips network

- **WHEN** `FeedCardCoverImage` resolves a cover URL and repository contains valid image data
- **THEN** the loader MUST decode from repository data into Coil without a network fetch outside active retry policy

## MODIFIED Requirements

### Requirement: Image cache repository parity

The app MUST provide an `ImageCacheRepository` (or equivalent) that preserves existing `imageCacheDataStore` behavior including configuration export/import fields.

#### Scenario: DataStore authoritative after Coil eviction

- **WHEN** Coil disk or memory cache for a URL is cleared but repository still holds the entry
- **THEN** UI loaders MUST repopulate Coil from repository and MUST NOT treat the URL as uncached for network purposes

#### Scenario: Configuration export unchanged

- **WHEN** the user exports app configuration after this change
- **THEN** image cache entries MUST serialize identically to pre-change exports for the same cached URLs
