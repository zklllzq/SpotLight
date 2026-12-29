## MODIFIED Requirements

### Requirement: Unified chrome profiles

UnifiedButton and UnifiedTag SHALL support UnifiedChromeProfile (or equivalent) including PodcastTransport and DenseTag profiles that disable live frosted sampling while preserving interactive chrome and scheme tokens.

#### Scenario: Podcast card buttons

- **WHEN** UnifiedPodcastCard renders secondary circle buttons on scheme C
- **THEN** buttons SHALL use PodcastTransport profile without live backdrop sampling
