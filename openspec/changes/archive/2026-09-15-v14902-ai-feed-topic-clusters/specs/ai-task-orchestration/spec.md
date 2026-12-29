## ADDED Requirements

### Requirement: Inbox triage covers all home articles and emits heaps

An inbox triage run used for AI-mode heaps MUST consider every current home-feed article, not only the 24-hour unread candidate slice. The same run MUST emit heap assignments and heap titles together with read / later / skip. MUST NOT shorten article body text sent to the model in order to make that richer output cheaper.

#### Scenario: Full feed in one run

- **WHEN** AI-mode heaps are (re)computed
- **THEN** articles on the current home feed MUST be eligible for a heap or 未分类
- **AND** the prompt MUST NOT drop body text solely to offset the extra heap fields

### Requirement: Triage must not invent extra contention waits

A fatter triage output MUST still ask only the existing native contention policy whether pre-vectorization should wait. MUST NOT insert an extra "wait until generation is fully idle" on mismatched lanes.

#### Scenario: Different lanes stay independent

- **WHEN** triage is running on one lane and pre-vectorization is on another
- **THEN** pre-vectorization MUST NOT be blocked by a new ad-hoc idle wait added for heap titles
- **AND** same-lane yield MUST still follow the existing policy

### Requirement: Skip-merge still yields the cloud insight lease

When an incoming inbox-triage schedule skips merging because the candidate key is unchanged, the running cloud insight worker MUST still release the cloud lane so triage can acquire it. Yielding MUST NOT be tied only to bumping batch generation.

#### Scenario: Unchanged candidates still preempt insight

- **WHEN** home skips queue merge for an incoming triage and a cloud insight job holds the cloud lease
- **THEN** that insight job MUST be preempted or otherwise release the lease
- **AND** triage MUST be able to acquire the cloud turn

### Requirement: Pre-vectorization yields only to on-device summary JNI

Pre-vectorization MUST yield to AI summary only while on-device Map-Reduce occupies native JNI. A cloud summary waiting on the cloud lease MUST NOT count as on-device work. Occupancy counters MUST decrement on every return path.

#### Scenario: Queued cloud summary is not a yield

- **WHEN** a cloud multi-summary is queued and no on-device summary JNI is running
- **THEN** pre-vectorization MUST NOT treat that queue as `onDeviceAiSummary`
- **AND** stall logs MAY record `cloudSummaryQueued` without feeding that bit into the yield predicate
