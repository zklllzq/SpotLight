## ADDED Requirements

### Requirement: Image cache repository parity

The app MUST provide an `ImageCacheRepository` (or equivalent) that preserves existing `imageCacheDataStore` behavior including configuration export/import fields.

#### Scenario: UnifiedImage loads remote image

- **WHEN** `UnifiedImage` successfully decodes a remote image
- **THEN** it MUST NOT write to DataStore directly and MUST invoke a caller-provided callback or use case that persists via `ImageCacheRepository`

#### Scenario: Configuration export unchanged

- **WHEN** the user exports app configuration after migration
- **THEN** image cache entries MUST serialize identically to pre-migration exports for the same cached URLs

### Requirement: UnifiedImage visual layer only

`UnifiedImage` composable MUST remain in the unified visual layer without `data.*` imports after migration.

#### Scenario: Static analysis of UnifiedImage

- **WHEN** reviewing `UnifiedImage` source after migration
- **THEN** it MUST NOT import `com.xmankevin.lightspot.data.*`
