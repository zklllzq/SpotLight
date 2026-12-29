## MODIFIED Requirements

### Requirement: Dialog placement below top bar

UnifiedDialog root card placement SHALL enforce vertical offset such that dialog top ≥ current measured top bar height. In landscape split, dialog SHALL anchor in right pane (x ≥ split boundary).

#### Scenario: Dialog under top bar intercept

- **WHEN** dialog would render overlapping top bar chrome
- **THEN** layout SHALL clamp dialog top below top bar measured height
