## MODIFIED Requirements

### Requirement: Anomaly heaps stay first with evidence-gated opens

Each anomaly MUST be its own heap at the top of the AI-mode list (existing same-run cap of two). The heap title MUST be the anomaly text. A timeline evidence row MUST open the local article when that row already stores the article link, or when its URL matches a current home-list article after ignoring a leading `www.` and a trailing slash. That local link, source, and publication date MUST be written when the evidence chain is stored on the group. Assembling the heap MUST fill a blank stored link from the current home list and MUST NOT replace a link that is already stored. Opening the home list MUST NOT run another pass that rematches every evidence row. When no local article matches, tapping that evidence MUST NOT open an article.

#### Scenario: Evidence not on the home list

- **WHEN** the first evidence link is not a current home-list article and no stored local article link is set
- **THEN** tapping that evidence MUST NOT open an article
- **AND** the anomaly heap MUST still appear at the top

#### Scenario: Timeline opens the stored local article

- **WHEN** a timeline evidence row already stores a local article link
- **THEN** tapping that row MUST open that local article

#### Scenario: Writing the chain stores the local article

- **WHEN** the evidence chain is written onto the group and a source URL matches a current feed article, ignoring a leading `www.` and a trailing slash
- **THEN** the stored local article link MUST be that feed article's link
