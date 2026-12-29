## ADDED Requirements

### Requirement: Panel scroll fade appears only when content overflows

When unified panel scrollable content does not overflow its allocated maximum height, the system MUST NOT display top or bottom fade overlays.

#### Scenario: Content fits without scrolling

- **WHEN** a GlobalPanel content body height is less than or equal to its maximum allocated scroll height
- **THEN** neither top nor bottom fade overlays MUST be visible

#### Scenario: Content overflows downward

- **WHEN** the user can scroll down because content extends below the visible area
- **THEN** a bottom fade overlay MUST appear using a 16dp upper-layer gradient mask

#### Scenario: Content overflows upward

- **WHEN** the user has scrolled down and content exists above the visible area
- **THEN** a top fade overlay MUST appear using a 16dp upper-layer gradient mask

### Requirement: Fade uses overlay not content clipping

Fade overlays MUST be drawn above scrollable content without DstIn clipping of chip press scaling.

#### Scenario: Scroll gestures in fade band

- **WHEN** the user drags within the top or bottom fade band
- **THEN** the underlying scroll container MUST still receive scroll gestures

### Requirement: LazyColumn panel contents use unified fade wrapper

Info selection and AI insight scope panels MUST use the shared Lazy-column fade wrapper instead of a bare LazyColumn without edge fade.

#### Scenario: Long info selection list

- **WHEN** the info selection panel list requires scrolling
- **THEN** edge fade MUST follow the same overflow-only visibility rules as the tag selection panel

### Requirement: Hidden tags panel included

When hidden tags exceed available panel height, the tag region MUST scroll with the same overflow-only edge fade behavior.

#### Scenario: Many hidden tags

- **WHEN** hidden tags overflow the allocated body height below the header
- **THEN** vertical scrolling MUST be enabled with overflow-only top and bottom fade overlays

### Requirement: Scope limited to unified panel system

This capability MUST apply only to UnifiedPanel and GlobalPanelHost panel contents. Other screens and components MUST NOT be modified for scroll fade in this change.

#### Scenario: Non-panel UI unchanged

- **WHEN** the user views podcast fullscreen subtitles or other non-panel scroll areas
- **THEN** those areas MUST retain their existing behavior without changes from this capability

### Requirement: Panel header remains outside fade region

Panel title bars and primary actions MUST remain outside the fade-wrapped scroll region.

#### Scenario: Panel with header and scroll body

- **WHEN** any GlobalPanel content with a header is shown
- **THEN** the header MUST remain fully opaque above the fade-wrapped scroll body
