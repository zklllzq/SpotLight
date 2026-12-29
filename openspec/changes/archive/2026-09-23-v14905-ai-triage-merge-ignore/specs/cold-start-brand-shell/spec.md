## ADDED Requirements

### Requirement: First paint must not delay related work to chase a time number

Cold start first paint SHOULD be fast on the existing brand-shell path. A measured first paint around 366–377ms is accepted and is NOT a ship blocker. Related work (feed refresh, inbox triage, pre-vectorization) MUST NOT be extra-delayed to chase a lower number. The list-replace stability window MUST be 1 second and MUST only defer a whole in-memory list replace; it MUST NOT defer those related jobs. After first paint, tab switches, scrolling, navigation, filters, search, and visible motion MUST stay on the existing silky path. Glass, press spring, and frozen chip padding MUST NOT be stripped to chase launch time. Offscreen tabs that the user can switch to MUST stay mounted so the first switch does not build the whole page at click time.

#### Scenario: First paint does not postpone triage

- **WHEN** a normal cold start hands off from the platform splash to home
- **THEN** first paint MAY exceed 350ms when the measured time stays near the accepted 366–377ms band
- **AND** inbox triage, feed refresh, and pre-vectorization MUST NOT be scheduled later than they are today solely to protect first paint
