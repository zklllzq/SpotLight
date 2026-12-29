## ADDED Requirements

### Requirement: Inference edit capsule uses press-only island

The inference task list edit-mode `UnifiedBottomCapsuleBar` MUST use the shared island capsule: no island until press; drag to neighbor activates on release. The screen MUST NOT build a duplicate frosted bar.

#### Scenario: Edit delete row press shows island

- **WHEN** the user presses an edit action on the inference list capsule
- **THEN** the island MUST appear on that slot and the bar MUST still be `UnifiedBottomCapsuleBar`
