## ADDED Requirements

### Requirement: Ordinary list refresh still follows triage when capability enabled

When inbox triage capability is enabled and a feed refresh produces pending triage candidates, the system MUST notify triage follow-after-refresh and MAY arm the pull-refresh triage capsule even if the home list mode is ordinary. List mode MUST NOT be used as an early-return gate that skips notify. Switching between AI and ordinary list modes MUST NOT reorder topic heaps as a side effect of this follow path.

#### Scenario: Ordinary mode still notifies

- **WHEN** triage capability is enabled
- **AND** the home list mode is ordinary
- **AND** a refresh finishes with pending triage candidates
- **THEN** the system MUST call the same notify-after-refresh path used for AI mode follow
- **AND** MUST NOT skip notify solely because list mode is ordinary

#### Scenario: Follow does not reorder heaps

- **WHEN** ordinary-mode refresh triggers triage follow
- **THEN** the system MUST NOT reorder existing topic heaps solely due to the list-mode value
