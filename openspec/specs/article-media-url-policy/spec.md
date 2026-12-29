# article-media-url-policy

## Purpose

1.4.8.03 RSS/article image URL policy, sidecar metadata, live-photo paired fetch, and audit scripts so HDR/Live bytes are not stripped by CDN rewrite.

## Requirements

### Requirement: ArticleMediaUrlPolicy CDN rewrite

The system SHALL rewrite article image URLs through ArticleMediaUrlPolicy before Coil request and before persisting normalized blocks, removing known CDN degradation parameters for configured hosts (ithome, sspai, leiphone, ifanr, WordPress patterns).

#### Scenario: IT之家 BCE process strip

- **WHEN** image URL contains `img.ithome.com` with `x-bce-process` query
- **THEN** policy SHALL strip process parameters before fetch

### Requirement: ArticleMediaSidecarStore

The system SHALL persist per-image metadata (HEIC hints, pairedVideoUrl, fetchUrl) in ArticleMediaSidecarStore keyed by article link and image URL without bumping ARTICLE_BLOCK_CACHE_VERSION.

#### Scenario: HTML paired HEIC and MOV

- **WHEN** parser detects paired HEIC image and MOV link in same region
- **THEN** sidecar SHALL store pairedVideoUrl separately from ImageBlock.url

### Requirement: P2 original bytes and paired MOV fetch

LivePhotoOriginalBytes SHALL attempt fetchUrl direct OkHttp pull when distinct from display url. LivePhotoPairedAssetResolver SHALL fetch paired MOV when sidecar or XMP provides identifier.

#### Scenario: Apple live photo network path

- **WHEN** sidecar contains pairedVideoUrl for article image
- **THEN** live photo playback SHALL obtain video bytes without requiring pre-cached Coil thumbnail only

### Requirement: RSS media audit script

The project SHALL ship scripts/audit-rss-media-urls.sh (or equivalent) producing per-host Markdown/JSON report of Content-Type and gainmap/live sniff results for preset feeds.

#### Scenario: Preset feed audit

- **WHEN** maintainer runs audit script against preset RSS sources
- **THEN** report SHALL list hosts with zero HEIC/Motion hits consistent with baseline survey
