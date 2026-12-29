## ADDED Requirements

### Requirement: The keep-alive overlay leaves only when nothing is waiting

When the app is in the background, the small keep-alive overlay MUST stay while pre-vectorization still has remaining work, and MUST stay while the feed cache is not ready and pre-vectorization has not started. The overlay MUST be removed when there is no inference work, no remaining pre-vectorization work, and the system is not waiting on an unready feed cache. It MUST also be removed when pre-vectorization will not run because semantic search is disabled or the embedding model is not deployed. Removing the overlay MUST NOT be used as a substitute for keep-alive while work or that wait remains. Going to the background MUST still arm keep-alive.

#### Scenario: Pre-vectorization will not run

- **WHEN** the app is in the background and semantic search is disabled or the embedding model is not deployed
- **THEN** the keep-alive overlay is not showing

#### Scenario: Truly idle background

- **WHEN** the app is in the background, no inference task needs to run, pre-vectorization has nothing left, and the feed cache is already ready
- **THEN** the keep-alive overlay is not showing

#### Scenario: Waiting for cache

- **WHEN** the app is in the background and the feed cache is not ready so pre-vectorization has not started
- **THEN** the keep-alive overlay stays

#### Scenario: Work remains

- **WHEN** pre-vectorization still has remaining items while the app is in the background
- **THEN** the keep-alive overlay stays
