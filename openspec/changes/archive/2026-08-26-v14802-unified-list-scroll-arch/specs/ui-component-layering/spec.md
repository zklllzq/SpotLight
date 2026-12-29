## ADDED Requirements

### Requirement: Scrollable lists use unified list scroll entry

Screen and scaffold layers that host primary Lazy lists for home feed, podcast, settings main, or settings Lazy subpages MUST obtain FastScrolling / list scroll session via the unified list scroll capability entry under `ui/unified/`. Long-term duplicate `ProvideFastScrolling` forks at Screen layer as the only session owner are forbidden for those surfaces.

#### Scenario: Settings Lazy scaffold delegates upward

- **WHEN** `SettingsSubpageLazyScaffold` composes its LazyColumn
- **THEN** FastScrolling MUST come from the unified list scroll entry
- **AND** MUST NOT remain a permanent private fork that diverges session rules from home/podcast
