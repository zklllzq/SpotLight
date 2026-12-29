## ADDED Requirements

### Requirement: Commands read owner state

Commands that switch tabs, open or close articles, or close panels MUST drive the same owner APIs as the finger. Adapters MUST NOT assign selected tab, open subpage, or scroll-to-item as a shortcut.

#### Scenario: Close article uses product close

- **WHEN** a command closes an article
- **THEN** it MUST go through the article session owner's close path
- **AND** MUST NOT only clear a local overlay flag

### Requirement: Tappable hits avoid chrome occlusion

A list-card tap MUST use the chrome-clipped tappable box, not the raw registered box. Overlay chrome such as article close and article menu MUST NOT be clipped by the underlying home top bar. A hit id appearing in the on-screen hit list MUST NOT be treated as tappable when the remaining height is below the tap floor.

#### Scenario: Card under the top bar is not tapped on chrome

- **WHEN** the first feed card sits under the home top bar
- **THEN** open-article MUST tap the remaining tappable region or report missing content
- **AND** MUST NOT press the top-bar chrome as if it were the card

#### Scenario: Overlay close stays tappable

- **WHEN** an article is open in the portrait overlay
- **THEN** close-article MUST still find a tappable article-close hit
- **AND** MUST NOT treat the home top-bar occlusion as covering that overlay button
