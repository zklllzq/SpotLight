## Purpose

Defines the home AI-mode topic cluster list: heap identity, ordering, ordinary feed cards (not a heap card), filters, anomalies, mode switching, manual rerun on the inference-history card, title-index panel, follow toggle, article count, preview-plus-more L2, bucket tags, and anomaly mark-read after the inbox triage card is removed.

## ADDED Requirements

### Requirement: AI mode lists all home articles as topic heaps

When the home list is in AI mode, the visible list MUST show every current home-feed article grouped into topic heaps. MUST NOT hide articles solely because they fall outside a 24-hour unread candidate window.

#### Scenario: Older read article still appears

- **WHEN** the user switches to AI mode and the home feed contains a read article older than 24 hours
- **THEN** that article MUST appear in some heap (a named heap or 未分类)
- **AND** MUST NOT disappear only because it is not an unread 24-hour candidate

### Requirement: Same run clusters heaps from titles and RSS summaries

Heap membership and heap titles MUST be produced in the same inbox-triage run that assigns read / later / skip. Clustering MUST use only each article's title and RSS summary, MUST run over the whole candidate set in that run, and MUST NOT invent a separate topic catalog per NOW/LATER/SKIP batch. Titles MUST be actual issue or event names, MUST NOT be the existing coarse topic-tag table. A named heap with a usable short title MUST be kept even if it has only 1 article. 未分类 is only for articles that have no usable heap title.

#### Scenario: Same-run assignment

- **WHEN** a triage run completes successfully
- **THEN** each included article MUST have a heap id or an explicit 未分类 placement
- **AND** each named heap MUST have a title produced in that same run from titles and RSS summaries

#### Scenario: Batches do not invent separate topics

- **WHEN** the run processes more items than one model batch
- **THEN** two articles about the same issue MUST be able to share one heap even if they were in different NOW/LATER/SKIP batches
- **AND** a named heap with a usable short title MUST still be kept when it has only 1 or 2 articles

### Requirement: Uncategorized articles form one heap

Articles the same-run title+summary clustering does not place in a named heap MUST appear in a single 未分类 heap. They MUST NOT vanish from the AI-mode list.

#### Scenario: No title assigned

- **WHEN** triage finishes and an article has no named heap
- **THEN** that article MUST appear under 未分类
- **AND** the AI-mode list MUST still contain that article

### Requirement: Named heaps order by recency bands then follow

Named heaps MUST be ordered by the newest article in the heap, first by recency band (24h, then 7 days, then older). Inside a band, followed heaps MAY sort above unfollowed heaps only while the user follows fewer than 8 topics; at 8 or more followed topics, follow MUST NOT boost. Inside a heap, articles MUST still use read above later above skip, and the same bucket MUST be newest-first. 未分类 MUST stay last.

#### Scenario: Old NOW heap is not forced to the top

- **WHEN** a heap's articles are marked read but its newest article is several days old
- **AND** another heap has a newer article
- **THEN** the newer heap MUST appear above the old read-heavy heap
- **AND** inside each heap, read articles MUST still appear above later and skip

### Requirement: AI mode uses ordinary feed cards not a heap card

AI-mode rows MUST be the same ordinary feed cards and Display Copy path as the non-AI list (section label + `HomeFeedListItem` + `LocalFeedDisplayCopy`). MUST NOT draw a dedicated heap card with a hero image plus skinny title-only rows.

#### Scenario: Every article is a normal card

- **WHEN** the user looks at a named heap in AI mode
- **THEN** each article MUST show cover (when present), title, and description like the ordinary list
- **AND** MUST NOT collapse later rows to title-only lines inside one heap card

### Requirement: Title opens the heap index panel; cards open articles

Tapping an AI-mode ordinary feed card MUST open that article. Tapping the heap title MUST open a unified panel that lists every currently visible heap title and the number of those heaps. Tapping a panel row MUST close the panel and jump the home list to that heap. The title MUST NOT open an article or a topic page.

#### Scenario: Title opens index panel

- **WHEN** the user taps a heap title
- **THEN** a unified panel MUST list all currently visible heap titles and the heap count
- **AND** no article MUST open
- **AND** no topic page MUST open

#### Scenario: Panel row jumps to that heap

- **WHEN** the user taps a heap title inside the index panel
- **THEN** the panel MUST close
- **AND** the home list MUST move to that heap using the existing list scroll session
- **AND** the adapter MUST NOT call `scrollToItem`

#### Scenario: Row opens matching article

- **WHEN** the user taps a heap row
- **THEN** the article for that row MUST open

### Requirement: Filters hide empty heaps

Date, source, and status filters MUST still apply inside AI mode to articles inside heaps. A heap with zero remaining articles MUST be hidden.

#### Scenario: Filter empties a heap

- **WHEN** the active filter removes every article from a heap
- **THEN** that heap MUST NOT remain visible as an empty shell

### Requirement: Card meta reuses source label and time

AI-mode ordinary feed cards MUST show the same RSS source label and time already used on the ordinary list. This version MUST NOT add a separate source-count badge.

#### Scenario: No extra source-count

- **WHEN** a heap is visible
- **THEN** each article card MUST be allowed to show its existing source label and time
- **AND** the heap MUST NOT show a distinct "N sources" count that is not the existing card meta

### Requirement: First launch defaults to ordinary list and then persists

If the user has never chosen a list mode, the home list MUST open in ordinary (non-AI) mode. After the user chooses, subsequent launches MUST restore that mode.

#### Scenario: Fresh install

- **WHEN** the user opens home for the first time with no stored mode
- **THEN** the list MUST be the ordinary date-grouped feed
- **AND** MUST NOT start in AI mode by default

### Requirement: Auto refresh plus a manual rerun control

New home articles MUST trigger an automatic triage rerun of only pending (new or unassigned) articles; that run MUST merge into existing heaps. Manual rerun MUST send the full current home feed and replace the snapshot. While running, if heaps already exist the list MUST show a top tip "正在刷新分流"; if no heaps exist the empty page MUST show the same sentence.

#### Scenario: Incremental auto run does not resend the whole feed

- **WHEN** a refresh adds articles and heaps already exist
- **THEN** the automatic run MUST send only pending articles
- **AND** existing named heaps MUST remain unless the user starts a manual full rerun

#### Scenario: Manual rerun in AI mode

- **WHEN** the user taps the manual rerun control
- **THEN** a triage run MUST start over the full current home feed
- **AND** the user MUST see either the top tip or the empty-page sentence

### Requirement: Rerun keeps scroll and an already-open article

After a rerun, the list MUST keep the current scroll position when the same heaps and articles still exist. An article already open on the right MUST stay open. If the previous position no longer maps, the list MUST stay where it is rather than jumping to an invented heap.

#### Scenario: Heaps renamed under an open article

- **WHEN** a rerun changes heap titles while an article remains open
- **THEN** that article MUST remain open
- **AND** the list MUST NOT jump to the top unless the previous position cannot be mapped

### Requirement: Anomaly heaps stay first with evidence-gated opens

Each anomaly MUST be its own heap at the top of the AI-mode list (existing same-run cap of two). Tapping evidence MUST open the article only when that article is still on the home list. The heap title MUST be the anomaly text.

#### Scenario: Evidence not on the home list

- **WHEN** the first evidence link is not a current home-list article
- **THEN** tapping that evidence MUST NOT open an article
- **AND** the anomaly heap MUST still appear at the top

### Requirement: Inbox triage card is removed

The existing AI inbox triage card on the summary pager MUST NOT appear. Summary pager page count MUST drop from four to three (daily / 7-day / favorites remain).

#### Scenario: Summary pager has no triage page

- **WHEN** the user opens the home summary pager after this change
- **THEN** the first page MUST NOT be the old inbox triage card
- **AND** the remaining summary pages MUST still be reachable

### Requirement: Heap header shows visible article count and a follow control

Each visible heap title MUST show the number of still-visible articles in that heap after filters. A follow control MUST sit beside the title. Following MUST write that heap's actual issue name into the existing follow-topic store. MUST NOT write a coarse `tagToTopic` name.

#### Scenario: Count is filtered article count

- **WHEN** a filter hides some articles in a heap
- **THEN** the number beside the title MUST match the remaining visible articles
- **AND** MUST NOT be presented as a source count

#### Scenario: Jump affordance sits after the count

- **WHEN** the heap title is tappable
- **THEN** the visible order MUST be title, middle-dot, article count, then the jump arrow
- **AND** MUST NOT place the jump arrow between the title and the count

#### Scenario: Follow uses the heap issue name

- **WHEN** the user follows a heap
- **THEN** the existing follow topics MUST include that heap's issue name
- **AND** MUST NOT include a coarse classification mapped from tags

### Requirement: Anomaly heaps can be marked read

An anomaly heap MUST offer a mark-read action on the list. Evidence open rules MUST stay unchanged. Anomaly heaps MUST NOT offer an ignore action.

#### Scenario: Mark read does not change evidence gating

- **WHEN** the user marks an anomaly heap as read
- **THEN** that anomaly MUST leave the actionable unread treatment
- **AND** evidence that is not on the home list MUST still refuse to open

#### Scenario: Ignore is not offered

- **WHEN** the user looks at an anomaly heap header
- **THEN** there MUST NOT be an ignore control

### Requirement: Anomaly heaps persist until read or newest article is 24h old

Each anomaly heap's 24-hour lifetime MUST be computed from the newest evidence article still on the home list. Expiring one heap MUST NOT drop another heap whose newest article is still within 24 hours. Incremental inbox triage MUST merge new alerts with previous live alerts and MUST NOT replace the list with an empty same-run result. Marking a heap as read MUST remove that heap from the AI-mode list and MUST NOT remove other anomaly heaps.

#### Scenario: Incremental empty run keeps prior heaps

- **WHEN** an incremental inbox-triage run returns no new anomaly alerts
- **THEN** unexpired, unread anomaly heaps from the previous run MUST remain

#### Scenario: Newest article over 24 hours drops only that heap

- **WHEN** one anomaly heap's newest evidence article is more than 24 hours old
- **AND** another heap's newest evidence article is still within 24 hours
- **THEN** only the expired heap MUST leave the list

#### Scenario: Mark read removes that heap

- **WHEN** the user marks one unread anomaly heap as read
- **THEN** that heap MUST leave the AI-mode list
- **AND** other anomaly heaps MUST remain

### Requirement: Manual rerun lives on the inference-history card

The manual full rerun control MUST appear on the inference-task history card for AI inbox triage. It MUST NOT appear on the home top-bar filter row. The home filter row MUST show a circular icon-only mode toggle (AI vs ordinary) when the capability is enabled.

#### Scenario: Home has no rerun pill

- **WHEN** the home list is in AI mode
- **THEN** the filter row MUST NOT show a rerun control
- **AND** the inference-history AI-triage card MUST offer rerun

#### Scenario: Capability off removes mode and enqueue

- **WHEN** the user turns the AI inbox-triage capability to not running
- **THEN** home MUST leave AI mode immediately
- **AND** the mode toggle MUST disappear
- **AND** the app MUST NOT enqueue another triage run

### Requirement: Follow on a heap header is a toggle

The follow control beside a heap title MUST add the issue when unfollowed and remove it when already followed. The heap-index panel MUST list currently followed visible heaps in their own group and MUST allow unfollow from that group.

#### Scenario: Followed header can unfollow

- **WHEN** the user taps follow on a heap that is already followed
- **THEN** that issue name MUST be removed from the existing follow-topic store
- **AND** the control MUST return to the unfollowed label

### Requirement: Heaps with four or more articles preview three then more

When a visible heap has four or more articles, the home AI list MUST show the newest three plus a 查看更多 control. Tapping it MUST open a topic-list L2 that uses the same feed cards, Display Copy, and cache path as the home list. Portrait L2 MUST use the same overlay and bottom-bar exit timing as settings L2. Landscape L2 MUST open as the News tab child pane. Horizontal content padding on that L2 MUST stay 16.dp.

#### Scenario: Fourth article is behind more

- **WHEN** a named heap has four visible articles
- **THEN** the home list MUST show three articles and 查看更多
- **AND** the L2 MUST list all articles in that heap newest-first

### Requirement: AI cards show read later skip tags

Each AI-mode ordinary feed card MUST show a unified tag to the left of favorite on the same row: 推荐读 for NOW, 稍后读 for LATER, 可跳过 for SKIP.

#### Scenario: Tag sits left of favorite

- **WHEN** an AI-mode feed card is visible
- **THEN** the bucket tag MUST appear on the same meta row as favorite
- **AND** MUST be the left-most tag on that row

### Requirement: Incremental merge prefers followed then existing heaps

After an incremental run, new articles MUST join a followed heap whose title matches before an unfollowed existing heap, and MUST create a new heap only when neither matches. Matching leftover 未分类 articles MAY be absorbed into newly named heaps from that run without sending leftover bodies to the model again. Manual full rerun MUST NOT use that absorb path.

#### Scenario: Leftover joins a new named heap

- **WHEN** an incremental run names a heap that matches leftover 未分类 titles
- **THEN** those leftover articles MUST move into that heap
- **AND** leftover bodies MUST NOT be sent to the model for that absorb

### Requirement: Anomaly heap headers show an anomaly icon

Anomaly heap section titles MUST show a dedicated anomaly icon before the title text. Ordinary topic heap titles MUST NOT use that icon. The section-label start inset MUST stay 8.dp. The icon MUST use the shared warning tint, not the section-title color. The heap-index panel MUST show the same icon and tint on anomaly rows.

#### Scenario: Anomaly title is visually distinct

- **WHEN** the home list is in AI mode and an anomaly heap is visible
- **THEN** the anomaly group title MUST show `AiFeatureIcons.InboxAnomaly` before the title
- **AND** that icon MUST use `inboxAnomalyIconTint`
- **AND** ordinary topic group titles MUST NOT show that icon

#### Scenario: Heap index marks anomaly rows

- **WHEN** the heap-index panel lists a visible anomaly heap
- **THEN** that row MUST show the same anomaly icon and warning tint before the title
- **AND** ordinary topic rows MUST NOT show that icon

### Requirement: Anomaly titles are Chinese and mark-read is 已读

Anomaly heap titles MUST be Chinese short copy. SURGE MUST use `「话题名」话题骤增`. MUST NOT show English number words such as `one` mixed into the title. The unread action on an anomaly header MUST be `已读`, not `标已读`.

#### Scenario: Mixed English surge copy is rewritten

- **WHEN** a SURGE alert text is `one 话题骤增，美联储降息`
- **THEN** the visible heap title MUST be `「美联储降息」话题骤增`

#### Scenario: Unread action says 已读

- **WHEN** an unread anomaly heap is on the AI-mode list
- **THEN** the header action MUST read `已读`
- **AND** MUST NOT read `标已读`

### Requirement: Home heap UI follows MVVM

Home AI-mode heap UI MUST follow the existing MVVM split. `HomeScreen` MUST subscribe only to `HomeViewModel`. Opening articles, switching list mode, forcing triage, following a heap, opening the heap-index panel, and marking anomalies MUST go through ViewModel callbacks. `ui/unified` heap chrome MUST NOT import `com.xmankevin.lightspot.data.*`. Business binding MUST live in `ui/business`. `HomeScreen` MUST NOT read `AppContainer` for page data.

#### Scenario: Screen does not own heap writes

- **WHEN** the user follows a heap or switches list mode
- **THEN** the write MUST go through `HomeViewModel`
- **AND** `HomeScreen` MUST NOT call DataStore or `AppContainer` repositories directly

#### Scenario: Unified heap card stays visual-only

- **WHEN** the unified topic-heap card is compiled
- **THEN** it MUST NOT import `com.xmankevin.lightspot.data.*`
- **AND** article, follow, and panel callbacks MUST be supplied by the business layer

### Requirement: Mode switch uses list motion without changing chrome margins

Switching into AI mode MUST fade and displace ordinary feed cards out and topic heaps in using the existing home list motion. MUST NOT change frozen chip or top-bar padding, row height, or content padding to make room.

#### Scenario: Switch does not change 16dp chip padding

- **WHEN** the user switches from ordinary list to AI mode
- **THEN** top-bar and chip paddings MUST remain the existing frozen values
- **AND** heap items MUST use the existing list placement motion
