## ADDED Requirements

### Requirement: AI-mode home ships catalog, guide, and serial meals together

Shipping the AI-mode list MUST update `CliProductSurface` and `CliCatalog` together, plus `CliUserPath`, `CliAgentGuide`, the lightspot-cli skill, and `lsctl help|collect`. Adding a user-tappable control MUST update those surfaces in the same batch as the UI change. MUST NOT land the control first and backfill commands later. Serial meals MUST only chain already-registered commands via `lsctl serial --id <scene> --run`. MUST NOT add `journey.*` commands. Landscape home judgements MUST use left / right / leftover panes and MUST treat home as the left pane.

#### Scenario: New control ships with its command

- **WHEN** a new tappable home heap or filter-row control is added
- **THEN** its catalog id, portrait chain, landscape chain, and on-screen hit MUST exist in the same source change
- **AND** MUST NOT be deferred to a later command-only task

#### Scenario: Guide still mentions the old triage card

- **WHEN** the inbox triage card is gone
- **THEN** agent guide, skill, and `lsctl help` MUST NOT tell the operator to tap that card
- **AND** they MUST describe the circular top-bar mode control, the inference-history rerun control, the heap-title panel, follow, `home.heap.more`, and anomaly mark-read

#### Scenario: Serial meal uses hits not placeholder URLs

- **WHEN** a serial meal opens an article from an AI-mode heap
- **THEN** the meal MUST fill the link from `$HIT_ARTICLE` or an equivalent live hit
- **AND** MUST NOT embed a placeholder URL
