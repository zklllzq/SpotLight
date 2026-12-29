# navigation-single-owner Specification

## Purpose
Activity-scoped shell navigation, article session, and panel stack each have one owner. Process-kill restore covers the hard-acceptance list for this change.

## Requirements

### Requirement: Three activity-scoped owners

The app shell MUST expose exactly three Activity-scoped owners for navigation, article session, and panel stack. Navigation MAY read article and panel StateFlows. Article session and panel MUST NOT write navigation tab or subpage.

#### Scenario: Open article does not let article owner set the tab

- **WHEN** the user opens an article from a feed
- **THEN** the navigation owner MUST pass any presentation tab as an argument
- **AND** the article owner MUST NOT assign the selected tab or subpage

#### Scenario: Screen does not hold tab in rememberSaveable

- **WHEN** a Screen or Activity composable is composed
- **THEN** it MUST NOT keep selected tab or open subpage in `rememberSaveable` as the source of truth

### Requirement: Process-kill restore hard list

After process death, the app MUST restore tab, settings subpage, child-pane stack, open article, and scroll positions. Open panels, search-box text, in-progress podcast playback, and AI-feed list mode MUST NOT be required for this change's acceptance.

#### Scenario: Kill while an article is open

- **WHEN** the process is killed with an article open and a settings subpage underneath
- **THEN** relaunch MUST restore that tab, subpage, article, and list scroll
- **AND** an open panel MUST NOT be required to reappear

### Requirement: User-visible rotation unchanged

Portrait and landscape remount MUST keep the same user-visible tab, subpage, article, and scroll. Sharing one settings L2 content tree is allowed. Using a pre-rotation screenshot or stretching freeze to hide flashes is forbidden.

#### Scenario: Rotate on settings L2

- **WHEN** the user rotates on a settings L2 page
- **THEN** the same page, scroll, and chrome MUST remain
- **AND** the lsctl rotation pack recorded against the pre-branch mainline install MUST still pass
