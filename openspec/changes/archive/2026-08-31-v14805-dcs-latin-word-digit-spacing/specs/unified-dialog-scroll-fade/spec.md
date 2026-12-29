## ADDED Requirements

### Requirement: Progress dialog uses UnifiedDialog shell

`UnifiedProgressDialog` and `UnifiedImportExportProgressDialog` MUST compose `UnifiedDialog(` (not a private `UnifiedDialogHost` plus a custom card). They MUST use the shared dialog card width (padding 24 then widthIn 280–560 then fillMaxWidth). Visible copy MUST go through `DisplayText` or Gateway. Entering alpha MUST use the overlay compositing that keeps the backdrop sample valid. They MUST NOT use platform `Dialog` with `usePlatformDefaultWidth = false` except documented fullscreen media. They MUST NOT go full-bleed. They MUST NOT disable live blur or press transform to hide jank.

#### Scenario: Upgrade progress is a unified dialog

- **WHEN** the covering-install upgrade dialog is shown
- **THEN** the progress UI MUST be built through `UnifiedDialog(`
- **AND** the card width MUST follow the shared 24 / 280–560 / fillMaxWidth order
- **AND** visible strings MUST NOT be bare Material3 `Text` outside display wrappers

#### Scenario: Progress dialog is not full-bleed

- **WHEN** the upgrade progress dialog is measured on a tablet-width window
- **THEN** the card MUST NOT stretch to the full window width
