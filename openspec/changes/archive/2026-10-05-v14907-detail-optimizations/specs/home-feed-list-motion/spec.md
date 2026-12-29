## ADDED Requirements

### Requirement: Summary height moves the indicator and the feed together

When the home summary card changes height because the user swipes pages, the card content changes, or the card expands or collapses, the page indicator and the feed list below MUST move with that same height change. The indicator MUST NOT finish moving while the feed list waits on a later animation.

#### Scenario: Expand moves both

- **WHEN** the user expands or collapses the summary card
- **THEN** the indicator and the first feed row MUST change position together for that height change

#### Scenario: Page swipe moves both

- **WHEN** the user swipes from one summary page to another and the pages have different heights
- **THEN** the indicator and the feed list MUST follow the same height motion
