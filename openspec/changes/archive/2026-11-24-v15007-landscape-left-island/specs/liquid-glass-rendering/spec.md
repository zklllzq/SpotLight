## REMOVED Requirements

### Requirement: 横屏侧栏底板主题色蓝

**Reason**: 满高 `NavigationRailFrostedStrip` 去掉。横屏左栏改用竖向底岛，玻璃与竖屏底岛同一套，不再单画一条蓝调满高底板。

**Migration**: 不再用 `primaryContainer` 铺满左栏高度。竖向底岛的玻璃走现有底岛胶囊。

## MODIFIED Requirements

### Requirement: Edge blur stays strong without crossing a pane boundary

Unified glass that sits near a screen edge, or near the landscape parent-child split, MUST keep a blur strength comparable to the middle of that same glass, except the landscape parent top bar's extension into the former left-rail band. That extension MUST keep the plate's full strength up to the screen's left edge and MUST be hollow exactly inside the shapes of the vertical island and the mini-player bead, with a 1px anti-aliased edge and no fade band. The hollow MUST follow their press stretch, scale and translation. The hollow MUST be a mask on the existing top-plate layer (a mask shader in `ui/unified/` obtained through `UnifiedRuntimeShaderCache`); it is not a light effect, MUST NOT add a sample-recording layer or HDR layer, and MUST NOT paint across the parent-child split. Everywhere else, the fix MUST cover the blur kernel with an opaque edge of that pane's own background inside the existing single recording. It MUST NOT redraw the recorded sample extra times. The system MUST NOT remove Backdrop, switch to tint-only, or lower the blur floor to hide a weak edge.

#### Scenario: Screen edge

- **WHEN** a unified glass surface is drawn against a screen edge, and it is not the parent top bar's left-rail extension
- **THEN** the blur at that edge is not visibly weaker than the blur in the middle of the same surface

#### Scenario: Landscape split

- **WHEN** unified glass is drawn beside the landscape parent-child split
- **THEN** the blur beside the split is not visibly weaker than the middle
- **AND** the glass does not paint across the split into the other pane

#### Scenario: Parent top bar is hollow at the island

- **WHEN** the landscape parent top plate extends into the former left-rail band
- **THEN** blur, liquid glass and tint MUST be 0 inside the vertical island and the mini-player bead and full outside them, with only a 1px anti-aliased edge
- **AND** the hollow MUST follow the island's and the bead's press deformation
- **AND** the system MUST NOT add a new sample-recording layer or HDR layer for this hollow
