## MODIFIED Requirements

### Requirement: Rotation page state preserver

The system SHALL preserve per-page filter, presented, and scroll state across remount. User-visible behavior MUST match the rotation pack taken from the install that was on main **before** this feature branch. Implementation MAY move holders into the navigation owner's SavedStateHandle. Using a pre-rotation screenshot, FillBounds stretch, or lengthening freeze to cover flashes is forbidden.

#### Scenario: L2 topic classification retains selection across rotation

- **WHEN** the user selects a topic and tags on Topic Classification L2 and rotates the device
- **THEN** selected filters SHALL match pre-rotation values
- **AND** the rotation pack vs the pre-branch mainline install SHALL pass

#### Scenario: Article heavy content gate equivalence

- **WHEN** `ArticleHeavyContentGateMemory.markPresented(contentKey)` is called
- **THEN** the corresponding Preserver page state `presented` SHALL be true
- **AND** regression tests SHALL assert equivalence with legacy gate behavior for the same contentKey
