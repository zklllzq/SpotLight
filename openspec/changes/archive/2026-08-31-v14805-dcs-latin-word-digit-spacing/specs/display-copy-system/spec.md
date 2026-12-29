## ADDED Requirements

### Requirement: Formatter version 2 east-asian and token rules

`DisplayCopyFormatter` MUST apply east-asian character classes (Han, hiragana, katakana, hangul/jamo), context-sensitive ellipsis, digit-flanking U+2014 to U+002D, unit/currency/chemistry/proper-noun tokens, and word-to-digit spacing in a single uncached scan. `FORMATTER_VERSION` MUST be 2. Callers MUST still go through `DisplayCopyGateway`. Latin-only text MUST still receive ellipsis, dash, spacing, and Kind tail rules; half-width-to-full-width punctuation and trailing `.`→`。` MUST run only when the string is east-asian.

#### Scenario: East-asian ellipsis and latin ellipsis

- **WHEN** Gateway formats `加载中...` as Button and `Wait...` as Body
- **THEN** the button result MUST be `加载中⋯`
- **AND** the body result MUST be `Wait…`

#### Scenario: Word digit spacing and proper noun

- **WHEN** Gateway formats `iPhone15发布` as Title and `任天堂Switch2发布` as Title
- **THEN** results MUST be `iPhone 15 发布` and `任天堂 Switch2 发布`

### Requirement: Feed display copy sidecar

The system MUST persist a Feed display-copy sidecar per link (business paths MUST NOT `getAll`) containing formatted title, description, date display string, and insight snippet when present, plus original/translated title fields and raw fingerprints. Feed cards MUST render those fields from the sidecar or the in-process table. Feed cards MUST NOT draw unformatted raw, MUST NOT use viewport warmup, and MUST NOT use scroll-degraded fallback to raw.

#### Scenario: Hit draws formatted title without raw fallback

- **WHEN** a Feed card is composed and the sidecar or in-process table hits for that link
- **THEN** the visible title MUST be the stored formatted title
- **AND** MUST NOT be the unformatted RSS title

#### Scenario: Viewport warmup removed

- **WHEN** the home feed scrolls
- **THEN** the app MUST NOT update a display-copy viewport budget to precompute titles
- **AND** MUST NOT set title precomputed from scroll-degraded raw

### Requirement: Fresh-save compute once persist once

When a feed item is newly saved or its raw fingerprint changes, the save pipeline MUST compute formatted fields once via Gateway on a non-list thread, persist that same payload once, and only then publish the item into the visible list snapshot. The list composition thread MUST NOT format or persist.

#### Scenario: New item appears already formatted

- **WHEN** refresh saves a new link
- **THEN** the item MUST NOT enter the visible list until formatted fields are in the in-process table
- **AND** the same formatted payload MUST be persisted at most once on the success path

### Requirement: Cold-start load persisted only

Cold start MUST load already-persisted sidecar hits in list order, first screen first, on a non-list thread. This window MUST NOT compute new strings or write sidecars. It MUST NOT block background `refreshFeeds`. It MUST NOT wait to finish the whole corpus before painting the first screen. Missing file or new item MUST use the fresh-save window. Corrupt or version-mismatch MUST use the corrupt window.

#### Scenario: First screen does not wait for whole corpus

- **WHEN** the app cold-starts with a large persisted feed
- **THEN** the first screen MUST become visible after first-screen sidecar hits are loaded
- **AND** remaining hits MAY continue loading top-to-bottom in the background
- **AND** `refreshFeeds` MUST be allowed to start without waiting for sidecar load to finish

### Requirement: Title translation field swap

When the user toggles show-original and the original raw fingerprint is unchanged, the system MUST switch which stored field is read and MUST NOT recompute or rewrite the unchanged original side. A new or changed translation MUST be computed once via Gateway and persisted on that side only.

#### Scenario: Toggle original without rewrite

- **WHEN** the user toggles show-original and original raw is unchanged
- **THEN** the card MUST show the already stored original formatted title
- **AND** the persisted original sidecar fields MUST remain unchanged

### Requirement: Persist failure next-open miss

If compute succeeds and persist fails, the current process MAY keep showing the in-memory formatted payload. The success path MUST NOT persist a second different payload or refresh the text again. The same payload MAY be retried once. The next process start for that link MUST treat the entry as a miss or corrupt and compute once then persist once.

#### Scenario: Failed persist retries same payload once

- **WHEN** the first persist of a freshly computed payload fails
- **THEN** the system MAY retry writing that same payload once
- **AND** MUST NOT recompute or swap in unformatted raw for this session

### Requirement: Static UI literals hardcoded

Kotlin string literals in `ui/unified`, `ui/business`, and `ui/screens` that violate formatter v2 rules MUST be rewritten in source to the conforming form. Those call sites MAY keep `DisplayText` with `precomputed = true`. Runtime concatenations MUST still go through Gateway.

#### Scenario: Hardcoded ellipsis in source

- **WHEN** a static loading label is compiled
- **THEN** the source literal MUST already contain `⋯` or `…` per east-asian vs latin context
- **AND** MUST NOT rely on Feed-style warmup

### Requirement: Sidecar lifetime follows raw

When a feed list link is removed by prune, retention purge, or clear-news-cache, both article and Feed display-copy sidecars for that link MUST be deleted. Reloading a single article MUST delete only the article sidecar. Feed sidecar MUST NOT be unconditionally deleted from `deleteArticleBlockCaches`.

#### Scenario: List removal deletes both sidecars

- **WHEN** prune removes a non-favorite link from the feed list
- **THEN** both article and Feed display-copy sidecars for that link MUST be deleted

#### Scenario: Article reload keeps feed sidecar

- **WHEN** the user reloads one article body
- **THEN** the article display-copy sidecar MUST be deleted
- **AND** the Feed title sidecar MAY remain if the list item still exists

### Requirement: Feed list title index hydrates in-process table

The list hot path MAY hydrate the in-process title table once from `_list_titles.json`. Individual per-link sidecar files remain the fingerprint and persist source of truth. Business paths MUST NOT `getAll` the sidecar directory. Applying new title maps MUST merge into the existing table and MUST NOT replace the whole table. The table MUST NOT be frozen while the user scrolls.

#### Scenario: Cold start uses list index then first-screen files

- **WHEN** the app cold-starts and `_list_titles.json` exists
- **THEN** the in-process table MAY be filled from that index without scanning the sidecar directory
- **AND** missing first-screen links MAY still be read from their per-link files

#### Scenario: New titles merge without wiping painted cards

- **WHEN** additional formatted titles arrive after the first screen is painted
- **THEN** they MUST merge into the existing table
- **AND** already painted titles MUST NOT be cleared by a whole-table replace

### Requirement: New install skips corpus rewrite

A fresh install MUST NOT show the upgrade dialog and MUST NOT scan or compute a display-copy corpus. The first refreshed items MUST use the fresh-save window.

#### Scenario: Fresh install first launch

- **WHEN** the app is a new install with no prior version
- **THEN** the upgrade migration dialog MUST NOT appear
- **AND** the app MUST NOT compute display copy for an empty or not-yet-saved corpus

## MODIFIED Requirements

### Requirement: Sidecar upgrade recompute strategy

On an upgrade that changes `FORMATTER_VERSION` or sidecar schema, a covering install MUST rewrite article and Feed display-copy sidecars for every link that still has raw, inside the upgrade dialog, before the home feed becomes reachable. The dialog MUST stay visible at least 1000ms. A new install MUST NOT run this rewrite. The system MUST NOT recompute the full corpus on cold start outside this upgrade window.

#### Scenario: Covering upgrade finishes rewrite before home

- **WHEN** the user upgrades from a build with formatter version 1
- **THEN** the upgrade dialog MUST rewrite article and Feed sidecars for all remaining raw links
- **AND** the home feed MUST NOT become reachable until that rewrite finishes
- **AND** the dialog MUST remain visible at least 1000ms

#### Scenario: New install does not scan

- **WHEN** the user opens a fresh install
- **THEN** the system MUST NOT run the covering-install sidecar rewrite
