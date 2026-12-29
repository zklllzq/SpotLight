## MODIFIED Requirements

### Requirement: Batch foreground tasks write one history card when stopped with progress

Single-card batch foreground tasks (AI insight, AI inbox triage, background pre-vectorization lanes, etc.) MUST write **one** history record when terminated after at least one sub-item completed.

#### Scenario: User stops batch AI insight mid-run

- **WHEN** the user stops AI insight after one or more articles received valid insight output
- **THEN** the system MUST write one history record with `partialSuccess` and `itemCount` / `aiInsightArticleLinks` covering completed items only
- **AND** the history detail page and AI insight scope navigation MUST use that single record
- **AND** the write MUST complete even if the worker coroutine is cancelled

#### Scenario: User stops batch AI inbox triage mid-run

- **WHEN** the user stops on-device AI inbox triage after one or more batches were committed
- **THEN** the system MUST write one history record with `partialSuccess` and `itemCount` equal to committed links
- **AND** the inference overview page MUST remain available from that history card

#### Scenario: User stops before any sub-item completes

- **WHEN** the user stops a batch foreground task before any sub-item completes
- **THEN** the system MUST NOT write a batch success history record
