## ADDED Requirements

### Requirement: Interactive chrome z-band contract

The system SHALL define a normative z-band contract for interactive chrome in the Activity single-window VRI: content 0 → child-pane 4-5 → rail 7 → tab 8 → scaffold 9 → panel 10 → topbar-host (list 0 / bar 2) → menu 94 → press-elevate 95 → dialog 96 → orientation-freeze 100. `UnifiedInteractiveChromeElevatedZIndex=95` SHALL be higher than menu (94) and lower than dialog (96). Press elevation SHALL cover the full spring-back duration, not only the pressed frame.

#### Scenario: Pressed tag overlays adjacent menu

- **WHEN** a UnifiedTag is pressed while a UnifiedMenu is visible in the same area
- **THEN** the tag SHALL render at z=95, above the menu at z=94
- **AND** the tag SHALL remain elevated until spring-back completes (scale ≤ 1.001f and |translation| ≤ 0.5f)

#### Scenario: Dialog overlays pressed chrome

- **WHEN** a UnifiedDialog opens while a tag is in spring-back elevation
- **THEN** the dialog SHALL render at z=96, above the elevated chrome at z=95

### Requirement: L4 UnifiedInteractiveChromeHost adoption

The system SHALL consolidate `UnifiedTag` and `UnifiedButton` (Capsule/Circle) interactive chrome into `UnifiedInteractiveChromeHost` (or a shared builder extracted from it). The Host SHALL absorb ClipEscape (for Tag) and hit-visual separation (for Circle/Capsule). Production code MUST NOT use `InteractiveChipPressPopup` (legacy Popup). The `chipPressPopup` parameter on UnifiedTag SHALL be a no-op deprecated parameter.

#### Scenario: Tag uses Host not Popup

- **WHEN** an interactive UnifiedTag is composed
- **THEN** it SHALL route through UnifiedInteractiveChromeHost (or shared builder)
- **AND** MUST NOT mount InteractiveChipPressPopup

#### Scenario: CircleButton hit-visual separation preserved in Host

- **WHEN** a UnifiedCircleButton is composed via Host
- **THEN** the Host SHALL preserve the outer hit-box vs inner visual-box separation
- **AND** the glass/shape SHALL render on the visual box, gestures on the hit box

#### Scenario: ClipEscape absorbed into Host

- **WHEN** a UnifiedTag in a horizontal scroll row overflows on press
- **THEN** the Host SHALL route through UnifiedInteractiveChromeClipEscapeHost
- **AND** the placeholder layer SHALL hideVisual (alpha=0) while the escape layer renders full glass + deform
