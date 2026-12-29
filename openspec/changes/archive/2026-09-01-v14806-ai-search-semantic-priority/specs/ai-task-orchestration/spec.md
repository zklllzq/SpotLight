## MODIFIED Requirements

### Requirement: Unified foreground mutual exclusion

Foreground tasks MUST be mutually exclusive **per backend lane**, with one written exception: the on-device lane MAY have two **running** tasks at the same time **only** when they are exactly one on-device LLM generation and one user-initiated AI search embedding. The on-device lane MUST NOT allow a second LLM generation, MUST NOT allow two AI search embeddings, and MUST NOT allow pre-vectorization encode to run while any on-device foreground task (generation or AI search embedding) is running. Queued and paused on-device tasks MAY exist. The cloud lane still allows at most one running cloud or cloud-hybrid foreground task and MAY run concurrently with the on-device exception pair. Cloud AI search MUST NOT take an on-device generation lease.

#### Scenario: Generation plus AI search embedding

- **WHEN** an on-device LLM generation is running and the user starts on-device AI search
- **THEN** the coordinator MUST show both as running
- **AND** the search MUST use the embedding path only
- **AND** a second LLM generation MUST NOT start

#### Scenario: Pre-vectorization yields to the pair

- **WHEN** on-device generation or AI search embedding is running
- **THEN** pre-vectorization encode MUST NOT run
- **AND** MUST wait or yield until no on-device foreground running remains

#### Scenario: Cloud AI search with on-device generation

- **WHEN** a cloud AI search runs while an on-device generation is running
- **THEN** both MAY run
- **AND** the cloud search MUST NOT join the on-device generation queue
