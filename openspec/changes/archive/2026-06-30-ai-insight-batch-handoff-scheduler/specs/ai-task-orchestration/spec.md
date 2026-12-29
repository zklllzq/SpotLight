## ADDED Requirements

### Requirement: AI insight batch schedule single authority

AI insight batch pending queue merge, worker start, and triage handoff MUST be serialized through one scheduler authority with explicit schedule triggers. Business layers MUST NOT independently clear pending, kick workers, or merge queues outside that authority.

#### Scenario: Triage handoff starts worker after dependency cleared
- **WHEN** inbox triage batch completes and skip links are synchronized
- **THEN** the scheduler MUST run a `TriageHandoff` schedule pass
- **AND** the AI insight batch card MUST transition from dependency wait to real execution without disappearing from the queue

#### Scenario: Concurrent schedule passes do not steal worker pending
- **WHEN** a batch worker is starting or active
- **THEN** schedule merge MUST skip clearing or replacing pending owned by the worker
- **AND** the worker MUST consume a private claimed work queue decoupled from shared pending during execution

### Requirement: AI insight pending merge respects candidate authority

Pending merge for AI insight MUST treat freshly computed insight candidates from `listPendingInsightGenerationItems` as authoritative. Inbox triage skip-bucket links MUST NOT filter those candidates out of merge output.

#### Scenario: Handoff with skip bucket and pending candidates
- **WHEN** triage skip links intersect pending insight candidates after handoff
- **THEN** merge MUST still include the candidate items from `listPendingInsightGenerationItems`
- **AND** skip links MAY prune only stale `existingPending` entries queued before triage completion

#### Scenario: Empty queue without candidates
- **WHEN** merge yields no pending items and `listPendingInsightGenerationItems` is empty
- **THEN** the scheduler MAY dismiss the AI insight batch card deterministically
- **AND** the system MUST NOT retain a queued card indefinitely with zero pending

### Requirement: AI insight worker claim before async execution

The AI insight batch worker MUST claim pending work and publish an active worker job handle before launching long-running asynchronous execution.

#### Scenario: Worker claim is atomic
- **WHEN** schedule decides to start the batch worker
- **THEN** the scheduler MUST move pending items into a private worker queue under mutex
- **AND** MUST set the active worker job handle before any other schedule pass can merge pending

#### Scenario: Batch progress is monotonic after handoff
- **WHEN** the batch worker publishes progress after handoff
- **THEN** executed count and total MUST not regress from a previously displayed generating phase
- **AND** log evidence MUST show `claimed=true` followed by monotonic `生成中 n/N`
