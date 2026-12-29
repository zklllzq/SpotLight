## ADDED Requirements

### Requirement: Full AI search results use the news-card soft motion band

The full AI search results page MUST apply the same news-card enter and leave band as the home feed: 450ms fade-plus-slide enter, 300ms fade-plus-scale-to-0.94 leave, and at most eight new identities staggered by 45ms. Result grouping titles MUST still come from the shared four-way mode function. The page MUST NOT invent a second flying-card animation channel.

#### Scenario: Full results cards enter on first paint of a new query

- **WHEN** the user opens the full AI search results page for a query that has hits
- **THEN** newly appearing result cards MUST use the news-card soft enter band
- **AND** MUST NOT pop in with no enter or leave

#### Scenario: Changing the query interrupts in-flight motion

- **WHEN** result identities change before the previous enter or leave finishes
- **THEN** the page MUST apply the latest identity set
- **AND** MUST NOT queue the previous generation
