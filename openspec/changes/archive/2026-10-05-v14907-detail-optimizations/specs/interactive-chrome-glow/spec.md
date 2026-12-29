## ADDED Requirements

### Requirement: Light-mode press glow uses the lighter theme blue

In light mode, the HDR/SDR press glow color MUST be the theme tertiary `#4080FF`. Dark mode MUST keep the existing white glow. Edge light, bottom-bar rim, and frosted bar white MUST stay unchanged. Press-in duration MUST stay 320ms and ordinary release MUST stay 640ms. The system MUST NOT strip the glow, blur, or press transform to make the color visible.

#### Scenario: Light press is theme tertiary

- **WHEN** the user presses interactive chrome in light mode
- **THEN** the press glow MUST use `#4080FF`
- **AND** dark mode MUST still use white

#### Scenario: Timing unchanged

- **WHEN** the glow color changes in light mode
- **THEN** press-in MUST still be 320ms
- **AND** ordinary release MUST still be 640ms
