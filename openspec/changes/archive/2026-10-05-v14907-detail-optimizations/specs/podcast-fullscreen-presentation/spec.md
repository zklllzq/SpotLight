## ADDED Requirements

### Requirement: Collapse stays visible as long as expand

The podcast full-screen enter and exit MUST keep the page visibly moving for the same duration. The exit MUST NOT fade the page out so early that collapse looks much shorter than expand. The system MUST NOT remove the page content before that shared duration ends.

#### Scenario: Exit is not visibly shorter

- **WHEN** the user opens the podcast full screen and then closes it
- **THEN** the visible close motion MUST last as long as the visible open motion

### Requirement: Non-highlighted transcript lines are blurred

Lines that are not the highlighted spoken line MUST be gaussian-blurred enough that the blur is visible, while the glyphs MUST stay recognizable as text. The highlighted line MUST stay sharp. Switching highlight MUST animate the blur in and out together with the existing highlight change. The spec MUST NOT freeze a pixel radius. The system MUST NOT use Haze and MUST NOT remove Backdrop or press transforms to pay for the blur.

#### Scenario: Current line is sharp

- **WHEN** a transcript line is the highlighted line
- **THEN** that line MUST NOT be blurred
- **AND** the other lines MUST look blurred and still be recognizable as text

#### Scenario: Blur eases with the highlight

- **WHEN** the highlight moves to another line
- **THEN** blur on the old line MUST appear gradually
- **AND** blur on the new line MUST clear gradually
