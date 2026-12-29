## ADDED Requirements

### Requirement: Article blocks formatted via Gateway

All six article block write paths MUST produce display-ready blocks through `DisplayCopyGateway.articleBlocksForDisplay`. `ArticleHelper.resolveDisplayBlocksForUi` MUST be removed or reduced to Gateway delegation.

#### Scenario: Open article from feed

- **WHEN** user opens an article with cached sidecar blocks
- **THEN** displayed blocks MUST match Gateway output for the same raw blocks and fingerprint

### Requirement: NativeArticleRenderer repository-first images

Article body images in `NativeArticleRenderer` MUST consult `ImageCacheRepository` before network and persist via Writer on success, without breaking `ArticleImageBlockContent` unified entry (mem-031).

#### Scenario: Body image cache hit

- **WHEN** repository has body image bytes for URL
- **THEN** `ArticleImageBlockContent` MUST render cached phase without redundant network
