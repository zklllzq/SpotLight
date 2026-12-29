## ADDED Requirements

### Requirement: Submenu state reset on primary menu dismiss

When a primary `UnifiedMenu` dismisses, callers MUST reset `submenuExpanded` to false and `submenuSlot` MUST clear. Reopening the same menu MUST NOT auto-expand submenu without user action.

#### Scenario: Close and reopen primary menu

- **WHEN** user dismisses a menu that had an expanded submenu and reopens the same menu
- **THEN** only the primary menu MUST show
- **AND** submenu MUST remain collapsed until user selects submenu item again
