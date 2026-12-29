# display-copy-system

## Purpose

Display Copy System (DCS) is the single formatting and rendering entry for all user-visible copy in Feed, articles, dialogs, and unified components. 用户可见文案须经 Gateway 格式化后再展示。

## Requirements

### Requirement: DisplayCopyGateway single formatting entry

All user-visible copy formatting for Feed, article blocks, dialogs, and unified components MUST go through `DisplayCopyGateway` in `util/display/`. Callers MUST NOT invoke `DisplayCopyFormatter` directly except inside Gateway implementation.

#### Scenario: Screen formats article title

- **WHEN** `ArticleScreen` displays an article title
- **THEN** it MUST use `DisplayText` / Gateway with an appropriate `DisplayTextKind`
- **AND** MUST NOT call `DisplayCopyFormatter.formatForDisplay` directly

### Requirement: Display star components sole render path

Screens, business, and article layers MUST render user-visible text through `DisplayText`, `DisplayAnnotatedText`, `DisplayRichText`, or `StreamingDisplayText` under `ui/unified/display/` and `ui/business/display/`. Material3 `Text` is forbidden outside the display package wrappers.

#### Scenario: Article paragraph rendering

- **WHEN** `NativeArticleRenderer` renders a paragraph block
- **THEN** it MUST use `DisplayRichText` or `DisplayText` with Gateway-formatted content
- **AND** MUST NOT use raw Material3 `Text` for body copy

### Requirement: Span coalescing before CJK and emoji rules

Rich text spans that split words across HTML boundaries MUST be merged via `DisplayCopySpanCoalescer` (scheme A) before CJK spacing and emoji gap rules run. Rules MUST execute in a single Gateway layer.

#### Scenario: Split brand name across spans

- **WHEN** HTML produces adjacent spans `Light` and `Spot阅读`
- **THEN** Gateway MUST coalesce for formatting and split back by character offset for rendering
- **AND** output MUST show correct CJK spacing for the full phrase

### Requirement: Article sidecar raw fingerprint validation

`ArticleDisplayCopySidecarStore` entries MUST include a fingerprint of raw article blocks. When raw blocks change, sidecar MUST be invalidated and recomputed through Gateway.

#### Scenario: Sidecar stale after content update

- **WHEN** article raw blocks fingerprint differs from sidecar stored fingerprint
- **THEN** system MUST recompute display blocks via Gateway on next display
- **AND** MUST NOT serve stale formatted sidecar

#### Scenario: Translated blocks follow source block structure
- **WHEN** translated display blocks are computed from a translated body whose paragraphs merge several source blocks with `<br>` or split one source block into several paragraphs
- **THEN** the translated paragraphs MUST be regrouped at existing paragraph or `<br>` boundaries so that each source block maps to one contiguous group, without cutting inside text
- **AND** source blocks without a matching group MUST show the source text
- **AND** the translated-body fingerprint MUST include the alignment algorithm version so changing the alignment recomputes stored translated blocks per link

### Requirement: Sidecar upgrade recompute strategy

On an upgrade that changes `FORMATTER_VERSION` or sidecar schema, a covering install MUST register a display-copy migration in the version-aware upgrade plan. The data probe MUST select only sidecars whose formatter/schema version or raw fingerprint requires rewrite. All selected article and Feed sidecars MUST be rewritten before the home feed becomes reachable. Progress MUST be shown in the cold-start brand shell, not a centered upgrade dialog. A new install MUST NOT run this rewrite. An app-version change without formatter/schema change MUST NOT trigger a corpus rewrite. Per-link fingerprint mismatch on article open MAY still recompute that article only.

#### Scenario: Covering upgrade finishes rewrite before home
- **WHEN** the user upgrades from a build with an older formatter version to a build with the current formatter version (for example 2 to 3 in 1.5.0.15)
- **THEN** the version-aware upgrade plan MUST include stale article and Feed sidecars that still have raw
- **AND** the home feed MUST NOT become reachable until selected rewrites finish
- **AND** the cold-start brand shell MUST show this work in overall progress

#### Scenario: Covering upgrade does not change display-copy format
- **WHEN** app version changes but formatter and sidecar schema remain current
- **THEN** the upgrade plan MUST NOT run a full display-copy rewrite
- **AND** unchanged sidecar files MUST NOT be rewritten

#### Scenario: New install does not scan
- **WHEN** the user opens a fresh install
- **THEN** the system MUST NOT run a covering-install sidecar rewrite

#### Scenario: First open after fingerprint mismatch
- **WHEN** user opens an article whose sidecar lacks or mismatches fingerprint
- **THEN** Gateway MUST recompute blocks for that link only
- **AND** MUST persist updated sidecar before rendering completes

### Requirement: HDR and Live badges use display copy

Visible badge strings HDR and Live MUST be formatted only through DisplayCopyGateway and rendered with DisplayText or equivalent display wrappers. Screen/business MUST NOT use raw Material Text for those badges.

#### Scenario: Dual badges spaced

- **WHEN** an in-scope image is both Live and HDR-rendering
- **THEN** both badges MUST appear top-start in a row with 8.dp gap and display-copy rendering

### Requirement: Formatter version 3 east-asian and token rules

`DisplayCopyFormatter` MUST apply east-asian character classes (Han, hiragana, katakana, hangul/jamo), context-sensitive ellipsis, digit-flanking U+2014 to U+002D, unit/currency/chemistry/proper-noun tokens, and word-to-digit spacing in a single uncached scan. `FORMATTER_VERSION` MUST be 3. Callers MUST still go through `DisplayCopyGateway`. Latin-only text MUST still receive ellipsis, dash, spacing, and Kind tail rules; half-width-to-full-width punctuation and trailing `.`→`。` MUST run only when the string is east-asian.

A space next to punctuation MUST be removed only when the other side of that space is east-asian text or full-width punctuation, or when the space sits before closing/sentence punctuation (`.` `,` `;` `:` `!` `?` `…` `%` `)` `]` `}` and degree/prime marks) or after an opening bracket. Spaces on either side of quotes, hyphens, `&`, slashes and other symmetric ASCII marks between Latin words MUST be kept.

#### Scenario: Latin word spacing around quotes is kept

- **WHEN** Gateway formats `Nvidia made 'non-public' agreement with China` as Title
- **THEN** the result MUST be unchanged
- **AND** `苹果 - 发布会` MUST still become `苹果-发布会`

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

A fresh install MUST NOT show database-upgrade progress and MUST NOT scan or compute a display-copy corpus. The first refreshed items MUST use the fresh-save window. The normal LightSpot cold-start brand shell MAY still appear as part of every cold start.

#### Scenario: Fresh install first launch
- **WHEN** the app is a new install with no prior version
- **THEN** database-upgrade progress MUST NOT appear
- **AND** the app MUST NOT compute display copy for an empty or not-yet-saved corpus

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
