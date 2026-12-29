## ADDED Requirements

### Requirement: UI layer persists only via ImageCacheRepository

All image cache **write** operations initiated from `app/src/main/java/**/ui/**` MUST use `ImageCacheRepository` and MUST NOT invoke `ImageCacheDataStore.set`, `setAll`, or `appendBatch` directly.

#### Scenario: Feed cover persists after load

- **WHEN** the home feed cover Coil listener persists a downloaded cover
- **THEN** it MUST call `ImageCacheRepository.set` (or equivalent suspend API) and MUST NOT reference `AppContainer.imageCacheDataStore.set`

#### Scenario: Static scan of UI sources

- **WHEN** CI or unit test scans `ui/**` Kotlin sources
- **THEN** no matches for `imageCacheDataStore.set` / `.setAll` / `.appendBatch` MUST remain

### Requirement: UnifiedImage callers wire onImageCached when offline persistence is required

When a composable uses `UnifiedImage` for remote content that should survive offline or configuration export, the caller MUST supply `onImageCached` that persists through `ImageCacheRepository`.

#### Scenario: Article body remote image

- **WHEN** `NativeArticleRenderer` displays a remote image that participates in article offline cache
- **THEN** `onImageCached` MUST be set and MUST write via `ImageCacheRepository`

## MODIFIED Requirements

### Requirement: Image cache repository parity

The app MUST provide an `ImageCacheRepository` (or equivalent) that preserves existing `imageCacheDataStore` behavior including configuration export/import fields.

#### Scenario: UnifiedImage loads remote image

- **WHEN** `UnifiedImage` successfully decodes a remote image and the caller requires persistence
- **THEN** it MUST NOT write to DataStore directly and MUST invoke `onImageCached` such that the caller persists via `ImageCacheRepository`

#### Scenario: Configuration export unchanged

- **WHEN** the user exports app configuration after migration
- **THEN** image cache entries MUST serialize identically to pre-migration exports for the same cached URLs

#### Scenario: Article auto-cache path

- **WHEN** `ArticleContentAutoCache` persists a fetched image
- **THEN** it MUST use `ImageCacheRepository` rather than `ImageCacheDataStore` directly
