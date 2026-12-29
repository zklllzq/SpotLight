## ADDED Requirements

### Requirement: One settings L2 content tree

Portrait and landscape settings L2 MUST render the same settings content composable. Portrait MUST NOT keep a second copy of twenty-odd visibility blocks for the same pages.

#### Scenario: Open data cleanup in both orientations

- **WHEN** the user opens the same settings L2 page in portrait and in landscape
- **THEN** both MUST show that page from the shared content tree
- **AND** page data MUST still come from that page's ViewModel
