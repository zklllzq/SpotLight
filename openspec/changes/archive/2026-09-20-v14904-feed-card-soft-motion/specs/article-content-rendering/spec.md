## ADDED Requirements

### Requirement: Source-site verification tip closes when full text is already present

The in-article source-site verification tip MUST hide as soon as full article text is already in the holder or in preloaded full-text blocks. The tip MUST NOT stay on a WAF unlock countdown after the body is already full text. The article page MUST NOT add a separate tip-only API or switch to close that banner.

#### Scenario: Body already full while unlock still running

- **WHEN** the user opens an article whose holder or preloaded blocks already contain full text, and a source-site unlock task is still in progress
- **THEN** the verification tip MUST NOT remain visible
- **AND** MUST NOT keep counting down to the unlock deadline

#### Scenario: Partial body still waiting on unlock

- **WHEN** the article body is still not full text and source-site unlock is in progress
- **THEN** the existing verification tip MAY remain until full text arrives
