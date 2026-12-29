## ADDED Requirements

### Requirement: Window glow uses the coordinate chain

A glow drawn outside the component tree, and an HDR glass sample slot, MUST map the component into window or root coordinates by walking the layout chain, including each layer transform. They MUST NOT use the cached offset-to-root. A list or pager that places its content at a negative offset to extend under the side rail MUST NOT shift the glow by that rail width.

#### Scenario: Landscape parent cards

- **WHEN** the user presses a control on a podcast card or an AI summary card in the landscape parent pane
- **THEN** the glow sits on that control
- **AND** the same control in portrait, and in the child pane, stays aligned as before

### Requirement: Press motion does not recompose the component

Scale, deform, shadow height, and a host's fade alpha MUST be read in the layer or draw phase. A press, a drag, a menu open, or a dialog open MUST NOT recompose the component's content on every animation frame. Springs, scale floors, deform curves, and glass parameters MUST stay as they are.

#### Scenario: Drag a large control

- **WHEN** the user presses and drags a large unified control
- **THEN** the control deforms and moves with the finger
- **AND** its content is not recomposed on every frame of that motion
