## ADDED Requirements

### Requirement: Section labels may host two trailing actions without changing frozen padding

`UnifiedSectionLabelItem` MUST accept a second trailing action so heap labels can show 合并+关注 or 忽略+已读. The title MAY wrap. Callers MUST NOT invent a private `Row` + `SpaceBetween` for those two actions. Frozen chip/top-bar padding values MUST stay unchanged.

#### Scenario: Second trailing is a Unified parameter

- **WHEN** a heap section label needs two actions
- **THEN** both MUST be provided through `UnifiedSectionLabelItem`
- **AND** the screen MUST NOT add a private space-between row to host the extra button
