## MODIFIED Requirements

### Requirement: Unified menu sampling origin

UnifiedMenu SHALL accept MenuSampleOrigin. Menus triggered from UnifiedTopBar subtree (including filter rows) SHALL use FromTopBar. All other menus SHALL use FromPage full-page source. Secondary menus SHALL inherit primary origin.

#### Scenario: Split pane placement

- **WHEN** menu opens on landscape split parent
- **THEN** pane placement rules SHALL keep menu in right pane below top bar while respecting origin-specific backdrop chain
