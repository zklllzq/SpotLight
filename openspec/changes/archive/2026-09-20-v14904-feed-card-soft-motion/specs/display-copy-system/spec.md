## ADDED Requirements

### Requirement: Heap member titles use snapshot display copy without blocking splash

AI heap member and anomaly-evidence titles on the first home paint MUST come from in-memory snapshot display copy that differs from the RSS raw title. The cold-start Factory and first-screen peek MUST NOT fill per-link sidecar files from disk on the splash-critical path. After persist, heap extras MAY overlay titles from the in-process list title index with `fillFromDisk=false`. Copying `item.title` into `formattedTitles` as a stand-in formatted title is a failed delivery.

#### Scenario: First paint does not flash RSS then display copy

- **WHEN** the app cold-starts into AI mode with heap members whose snapshot already has display-copy titles
- **THEN** those member titles MUST show the snapshot display copy on the first frame
- **AND** MUST NOT first draw the RSS raw title and then swap

#### Scenario: Splash path does not read sidecar files

- **WHEN** HomeViewModel Factory or first-screen peek builds the cold-start feed
- **THEN** those paths MUST NOT call sidecar `fillFromDisk=true`
- **AND** missing display-copy titles MUST stay unset rather than falling back to RSS raw in `formattedTitles`
