## MODIFIED Requirements

### Requirement: Live photo paired asset resolution

Live photo display SHALL read pairedVideoUrl from ArticleMediaSidecarStore when videoBytes null. HDR/live coexistence rules SHALL remain: disabling HDR falls back SDR still image only; live motion continues when available.

#### Scenario: Network live photo with sidecar pair

- **WHEN** article image has sidecar pairedVideoUrl and live photo mode enabled
- **THEN** LivePhotoStillHost SHALL resolve video bytes via paired asset resolver
