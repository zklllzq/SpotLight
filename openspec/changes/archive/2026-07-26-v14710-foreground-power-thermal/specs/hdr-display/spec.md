## MODIFIED Requirements

### Requirement: HDR glow idle telemetry

`HdrGlowGLSurfaceView` SHALL emit a `LightSpot/Power` event when `setActive` transitions between active and idle. Idle state (`keepRendering=false`, `setDesiredHdrHeadroom(1)`) SHALL be confirmed and logged; GL context SHALL NOT be torn down on idle (teardown is forbidden due to known system crash).

#### Scenario: Glow active event

- **WHEN** `HdrGlowGLSurfaceView.setActive(true)` is called (press / release anim)
- **THEN** a `Log.i` line `hdrGlowMounted=true active=true` is emitted

#### Scenario: Glow idle event

- **WHEN** `HdrGlowGLSurfaceView.setActive(false)` is called
- **THEN** a `Log.i` line `hdrGlowMounted=true active=false` is emitted; GL context is retained, not destroyed

### Requirement: Ultra HDR viewport recycling

`HdrImageSurfaceView` / `UltraHdrGLSurfaceView` instances SHALL NOT remain composed when off-viewport in a lazy list. Visible items SHALL retain full HDR quality (headroom, gainmap). Idle teardown of GL is forbidden.

#### Scenario: Off-viewport UltraHdr not composed

- **WHEN** an UltraHdr image scrolls off-viewport in a lazy list
- **THEN** its `HdrImageSurfaceView` is recycled by the lazy list and not kept composed off-viewport

#### Scenario: Visible UltraHdr keeps full HDR

- **WHEN** an UltraHdr image is visible
- **THEN** its GL + HDR headroom is retained; quality is not reduced

#### Scenario: No idle GL teardown

- **WHEN** any HDR surface goes idle
- **THEN** GL context is not torn down (mem-117 local HDR architecture; teardown causes system crash)

### Requirement: No unauthorized color mode flash

HDR audit SHALL NOT introduce unauthorized black-overlay fade or `window.colorMode` flash transitions (mem-116). Only user-authorized visual transitions are allowed.

#### Scenario: No black overlay added for audit

- **WHEN** HDR idle/viewport audit is implemented
- **THEN** no unauthorized black-overlay fade or colorMode flash is added; existing local HDR behavior is preserved
