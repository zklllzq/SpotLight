## MODIFIED Requirements

### Requirement: Image cache repository parity

The app MUST provide an `ImageCacheRepository` (or equivalent) that preserves existing `imageCacheDataStore` behavior including configuration export/import fields.

#### Scenario: Configuration export unchanged

- **WHEN** the user exports app configuration after migration
- **THEN** image cache entries MUST serialize identically to pre-migration exports for the same cached URLs

#### Scenario: Article auto-cache path

- **WHEN** `ArticleContentAutoCache` persists a fetched image
- **THEN** it MUST use `ImageCacheRepository` rather than `ImageCacheDataStore` directly

#### Scenario: Not-interested cover URLs retained on import

- **WHEN** configuration import includes `not_interested_feed_snapshots` with cover URLs and matching `image_cache_data` entries
- **THEN** stream import MUST NOT delete those image cache entries during post-import allowlist cleanup
