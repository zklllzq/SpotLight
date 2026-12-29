## ADDED Requirements

### Requirement: Dialog scroll fade uses frosted overlay chain in overlay host

When unified dialog scroll content uses vertical fade with frosted mode inside overlay chrome host, fade MUST resolve haze via same-VRI frosted fallback chain as panels (mem-001 upper-layer mask, not DstIn content clip).

#### Scenario: Long dialog scroll fade

- **WHEN** unified dialog content overflows vertically with frosted fade enabled
- **THEN** top and bottom fades MUST use frosted upper-layer gradient masks when haze resolves within VRI
