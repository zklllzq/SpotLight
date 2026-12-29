## ADDED Requirements

### Requirement: List scroll session must not break cold-start feed defer

Changes to home list scroll session / FastScrolling wiring MUST NOT alter the cold-start stable window contract: list full replacement remains deferred for the stable window; background `refreshFeeds` network fetch MUST NOT be deferred by scroll-session work.

#### Scenario: Cold start still defers full list replace only

- **WHEN** the app cold-starts within the feed stable window
- **THEN** full list replace deferral behavior MUST remain as before this change
- **AND** scroll session providers MUST NOT mark feeds loaded early or cancel background refresh solely due to scroll wiring
