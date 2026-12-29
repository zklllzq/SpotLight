# glass-sample-unified-page-source

## Purpose

1.4.8.03 page-level glass sampling: one Scaffold LayerBackdrop per tab viewport, portrait overlay foreground hosts, list-only top-bar source (no KeyTopBar portal), menus sample current full page (no MenuSampleOrigin), no nested card/dialog LayerBackdrop, HDR slots still merge under SkipNested.

## Requirements

### Requirement: Unified page backdrop source

The system SHALL expose exactly one primary page-level Kyant LayerBackdrop per AdaptiveScaffold viewport, shared by bottom chrome, back-to-top, and navigation rail. Portrait fullscreen overlays SHALL register a separate foreground page source via PortraitForegroundPageCaptureHost while visible (`active`). Scheme B / Haze page sources SHALL NOT exist.

#### Scenario: Portrait tab screen

- **WHEN** user views Home, Podcast, or Settings tab in portrait
- **THEN** bottom bar, back-to-top, and rail chrome SHALL sample the AdaptiveScaffold page LayerBackdrop

#### Scenario: Portrait overlay

- **WHEN** a portrait article or settings L2 overlay is shown
- **THEN** Dialog/Panel SHALL prefer the overlay host's foreground page source, not the buried tab page source

### Requirement: Top bar list source without portal

UnifiedTopBar SHALL draw in TopBarFrostedBackdropHost overlayContent (not LayerBackdropFloatingChrome KeyTopBar portal). The list-only LayerBackdrop (LocalTopBarBackdrop) SHALL exist so the top bar does not self-sample. Menu SHALL sample the current full page source (Scaffold or foreground host), not a per-screen menuSampleBackdrop and not MenuSampleOrigin.

#### Scenario: Filter row menu trigger

- **WHEN** user opens a menu from UnifiedTopBar filter row
- **THEN** the menu SHALL sample the current full-page LayerBackdrop captured at the overlay, identical in role to page-triggered menus

### Requirement: GlassSampleSession production entry

The system SHALL route production glass resolve through GlassSampleBridge / GlassSampleSession. Parallel Haze resolve entry points SHALL NOT remain in production.

#### Scenario: Scheme C backdrop resolve

- **WHEN** chrome requests a backdrop
- **THEN** components SHALL obtain it via GlassSampleRole appropriate to context, Backdrop only

### Requirement: Overlay open capture without extra page source

UnifiedDialog and UnifiedPanel SHALL NOT create a nested LayerBackdrop export for inner chrome. Inner chrome SHALL use LocalSkipNestedGlassSampling with Solution C material fallback. HDR SurfaceView hole-fill slots SHALL still merge via withHdrGlassSampleBackdrops when skipNested is true.

#### Scenario: Dialog open

- **WHEN** UnifiedDialog becomes visible
- **THEN** chrome SHALL NOT rememberLayerBackdrop for overlay export; skipNested material SHALL still merge HDR glass sample slots

### Requirement: Nested sources forbidden on cards and live covers

UnifiedCard, GradientCard, and LivePhoto still cover SHALL NOT attach LayerBackdrop. Fullscreen article gallery SHALL create a LayerBackdrop only while the fullscreen overlay composable is shown.

#### Scenario: Gallery idle host

- **WHEN** ArticleFullscreenGalleryHost has no display session
- **THEN** the host SHALL NOT call rememberLayerBackdrop

### Requirement: Media capability badges sample in place

HDR/LIVE badges SHALL draw on the media, not in a page-source-external portal. MediaCapabilityBadgeRow SHALL clear LocalSkipNestedGlassSampling (and card flags) so badges can consume HDR slots everywhere, not only LivePhotoStillHost.

#### Scenario: HDR still on verification page

- **WHEN** an HDR still is shown inside UnifiedCard on the HDR verification screen
- **THEN** the HDR badge glass SHALL sample the still via reported HDR slots, without a page-specific workaround

### Requirement: Layout dead intercept below top bar

UnifiedPanel and UnifiedDialog root placement SHALL enforce top edge ≥ measured top bar height. In landscape split, x origin SHALL be ≥ left pane split boundary.

#### Scenario: Landscape split dialog

- **WHEN** dialog opens on split-pane parent
- **THEN** dialog bounds SHALL lie to the right of left pane split line and below top bar

### Requirement: Page-body capsules skip nested live sample

A `UnifiedCapsuleButton` drawn in page body without an explicit in-card/top-bar/panel chrome background MUST set `LocalSkipNestedGlassSampling` so it does not live-sample the page cover or video. Call sites that already use a capsule for speed or “open in …” MUST keep `UnifiedCapsuleButton`. They MUST NOT be rewritten to `UnifiedOptionValue` to fix color.

#### Scenario: Podcast fullscreen speed stays a capsule

- **WHEN** the podcast fullscreen speed control is shown over cover art
- **THEN** it MUST remain a `UnifiedCapsuleButton`
- **AND** MUST skip nested live glass sampling so its chrome matches in-card capsules

#### Scenario: Feed video open-in capsule matches card

- **WHEN** an in-page “在 XXX 打开” capsule is drawn over video or cover
- **THEN** it MUST skip nested live glass sampling
- **AND** MUST NOT swap the component type to fix color
