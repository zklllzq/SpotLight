## ADDED Requirements

### Requirement: Topic more list uses the news-card soft motion band

The topic-heap “查看更多” L2 MUST apply the same news-card enter and leave band as the home feed: 450ms fade-plus-slide enter, 300ms fade-plus-scale-to-0.94 leave, and at most eight new identities staggered by 45ms. The L2 MUST continue to use the same ordinary feed cards, Display Copy, and cache path. Fixing near-top back-to-top stutter on that L2 is out of scope for this change.

#### Scenario: Opening 查看更多 plays the same enter band

- **WHEN** the user opens 查看更多 for a heap with more than three articles
- **THEN** newly appearing cards on that L2 MUST use the news-card soft enter band
- **AND** MUST NOT appear with no item enter or leave at all

#### Scenario: Back-to-top stutter is not this change

- **WHEN** the user taps back-to-top on the 查看更多 L2
- **THEN** this change MUST NOT treat remaining near-top pause as a motion-band defect
- **AND** MUST NOT disable far pre-jump or add near-top lite warmup to “fix” that pause

### Requirement: Heap member titles never use RSS raw as precomputed display copy

Anomaly-heap evidence and other heap members on the first AI-mode screen MUST take visible titles from snapshot or sidecar display copy. The assembler MUST NOT write `item.title` into the formatted-title map. A title that equals the RSS raw string MUST be treated as not yet formatted and MUST NOT be shown as a precomputed title.

#### Scenario: Anomaly heap first frame uses display copy

- **WHEN** the home AI list first paints an anomaly heap whose snapshot has display-copy titles
- **THEN** evidence row titles MUST be those display-copy strings
- **AND** MUST NOT be the RSS raw titles
