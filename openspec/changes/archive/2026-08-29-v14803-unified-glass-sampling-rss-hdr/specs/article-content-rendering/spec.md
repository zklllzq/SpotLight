## MODIFIED Requirements

### Requirement: Article image URL normalization

Article content pipeline SHALL apply ArticleMediaUrlPolicy after resolveBlockMediaUrls and before persisting blocks or building Coil ImageRequest for body images.

#### Scenario: Parser output to sidecar

- **WHEN** ArticleContentParser emits ImageBlock with CDN processed url
- **THEN** normalized fetch url SHALL be stored in sidecar and used for Coil fetch
