# home-ai-feed-topic-clusters Specification

## Purpose
Defines the home AI-mode topic cluster list: heap identity, ordering, ordinary feed cards (not a heap card), filters, anomalies, mode switching, manual rerun on the inference-history card, title-index panel, follow toggle, article count, preview-plus-more L2, bucket tags, and anomaly mark-read after the inbox triage card is removed.

## Requirements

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

Named heaps MUST be ordered by the newest article in the heap, first by recency band (24h, then 7 days, then older). Inside a band, followed heaps MAY sort above unfollowed heaps only while the user follows fewer than 8 topics; at 8 or more followed topics, follow MUST NOT boost. 未分类 MUST stay last. Anomaly heaps MUST stay ahead of named heaps.

Inside every heap (named, 未分类, and anomaly), articles MUST be ordered by one weighted day: the article's local calendar publication day, minus 0 days for 现在读, 1 day for 稍后读, and 2 days for 可跳过. A later weighted day MUST come first. On the same weighted day, newer publication time MUST come first; if that is also equal, the higher bucket MUST come first. Articles whose publication time cannot be parsed MUST sink to the end of the heap. So today's 稍后读 ties yesterday's 现在读, and today's 可跳过 ties yesterday's 稍后读 and the day-before-yesterday's 现在读. The single owner of this order is `InboxTriageHeapMemberOrderPolicy`; display, the inbox triage store, and the cold-start first-screen snapshot MUST all use it, and persisted heap members MUST be written in that order.

#### Scenario: Old NOW heap is not forced to the top

- **WHEN** a heap's articles are marked read but its newest article is several days old
- **AND** another heap has a newer article
- **THEN** the newer heap MUST appear above the old read-heavy heap

#### Scenario: Bucket counts as days inside a heap

- **WHEN** the same heap contains a 现在读 article published three days ago and a 可跳过 article published today
- **THEN** the 可跳过 article MUST appear above the 现在读 article
- **AND** a 稍后读 article published today MUST appear above a 现在读 article published late yesterday

#### Scenario: Persisted order is cleaned on overwrite install and after import

- **WHEN** the app is overwrite-installed to 1.4.9.07 (14906→14907 or same-version), or a personal config is imported
- **THEN** migration step `inbox_heap_member_order_v14907` MUST rewrite stored heap members in the inbox triage store and the cold-start first-screen snapshot into the weighted-day order
- **AND** MUST NOT change which heap an article belongs to, its bucket, or the heap order

### Requirement: AI mode uses ordinary feed cards not a heap card

AI-mode rows MUST be the same ordinary feed cards and Display Copy path as the non-AI list (section label + `HomeFeedListItem` + `LocalFeedDisplayCopy`). MUST NOT draw a dedicated heap card with a hero image plus skinny title-only rows.

#### Scenario: Every article is a normal card

- **WHEN** the user looks at a named heap in AI mode
- **THEN** each article MUST show cover (when present), title, and description like the ordinary list
- **AND** MUST NOT collapse later rows to title-only lines inside one heap card

### Requirement: Title opens the heap index panel; cards open articles

Tapping an AI-mode ordinary feed card MUST open that article. Tapping the heap title MUST open a unified panel that lists every currently visible heap. Anomaly heaps, when present, MUST stay above the followed section and the other section, and MUST NOT be sorted into those sections by initial. The followed section and the other section MUST each be sorted by the display title's initial (Chinese readings and Latin letters). The panel MUST show a horizontal tag row, using the same tag component and selected state as the podcast tab filter row. The first tag MUST be 「全部」 and MUST show every section, including anomaly heaps. The other tags MUST be the panel's existing card-group labels — 「已关注」, 「其他议题」, 「合并规则」, and 「已忽略的骤增话题」 — and only when that card group is present. Those tags MUST NOT be individual heap titles. Choosing one of those labels MUST show only that card group. Frozen chip and top-bar paddings MUST stay 16/8/6/40/10. Tapping a panel row MUST close the panel and jump the home list to that heap. The title MUST NOT open an article or a topic page.

#### Scenario: Title opens index panel

- **WHEN** the user taps a heap title
- **THEN** a unified panel MUST list all currently visible heap titles and the heap count
- **AND** no article MUST open

#### Scenario: Followed and other sections sort by initial

- **WHEN** the panel shows more than one followed heap
- **THEN** those followed titles MUST be ordered by initial
- **AND** the other-topics section MUST be ordered by initial separately
- **AND** anomaly heaps MUST remain above both sections

#### Scenario: All tag shows every group

- **WHEN** the user taps 「全部」
- **THEN** the panel MUST show the anomaly heaps, the followed section, and the other section
- **AND** 「全部」 MUST be the first tag

#### Scenario: Tag filter uses the podcast selection pattern

- **WHEN** the user selects 「已关注」, 「其他议题」, 「合并规则」, or 「已忽略的骤增话题」
- **THEN** the panel list MUST show only that card group
- **AND** the selected tag MUST use the same selected state as the podcast tab filter tags
- **AND** the tags MUST NOT list individual heap titles
- **AND** chip padding constants MUST be unchanged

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

New home articles MUST trigger an automatic triage rerun of only pending (new or unassigned) articles; that run MUST merge into existing heaps. Manual rerun MUST send the full current home feed and replace the snapshot. The list tip MUST NOT say 「正在刷新分流」 while the inbox triage task is only waiting. When another task is actually ahead of inbox triage, and heaps already exist, the list MUST show the top tip 「将在其他任务完成后刷新分流」; when no heaps exist, the empty page MUST show that same sentence. When no other task is ahead and that waiting sentence is not already showing for this run, that waiting sentence MUST NOT be shown. Once the waiting sentence is showing, a queue snapshot that briefly has nothing ahead — including each predecessor task finishing while the triage card is still queued — MUST keep the same sentence. The sentence MUST change only when inbox triage itself starts (switch to 「正在刷新分流」 without removing the tip row first), when the triage card leaves the queue, or when the triage run ends. When inbox triage itself is running, if heaps already exist the list MUST show the top tip 「正在刷新分流」; if no heaps exist the empty page MUST show 「正在刷新分流」. The tip MUST remain until triage has fully finished, including the snapshot write after the handoff flag clears. When the tip leaves, it MUST fade out with the list item motion. It MUST NOT shrink and then hold before that fade.

#### Scenario: Incremental auto run does not resend the whole feed

- **WHEN** a refresh adds articles and heaps already exist
- **THEN** the automatic run MUST send only pending articles
- **AND** existing named heaps MUST remain unless the user starts a manual full rerun

#### Scenario: Waiting behind another task

- **WHEN** inbox triage is queued and another task is actually ahead of it
- **AND** heaps already exist
- **THEN** the list MUST show 「将在其他任务完成后刷新分流」
- **AND** MUST NOT show 「正在刷新分流」

#### Scenario: Waiting with nothing ahead

- **WHEN** inbox triage has not started and no other task is ahead of it
- **AND** the waiting sentence is not already showing for this run
- **THEN** the list MUST NOT show 「将在其他任务完成后刷新分流」
- **AND** MUST NOT show 「正在刷新分流」

#### Scenario: Predecessor handoff does not drop the waiting tip

- **WHEN** 「将在其他任务完成后刷新分流」 is already showing
- **AND** one predecessor task finishes while the triage card is still queued and triage itself has not started
- **THEN** that same sentence MUST stay
- **AND** MUST NOT hide and appear again before the waiting state ends
- **AND** MUST switch to 「正在刷新分流」 only when triage itself starts
- **AND** MUST clear when the triage card leaves the queue or the run ends

#### Scenario: Tip leaves only when triage has finished

- **WHEN** the handoff flag clears while triage is still writing its snapshot
- **THEN** the refresh tip MUST still be visible
- **AND** when triage has fully finished the tip MUST fade out
- **AND** it MUST NOT shrink and hold before the fade

#### Scenario: Manual rerun in AI mode

- **WHEN** the user taps the manual rerun control and the triage run is actually running
- **THEN** a triage run MUST start over the full current home feed
- **AND** the user MUST see 「正在刷新分流」 as the top tip or the empty-page sentence

#### Scenario: Cancel triage from the refresh capsule

- **WHEN** the refresh capsule shows 「将在其他任务完成后刷新分流」 or 「正在刷新分流」
- **AND** the user taps the capsule's cancel control
- **THEN** this inbox triage task MUST be cancelled and its pending rerun flag cleared
- **AND** the capsule MUST show 「分流已取消」
- **AND** hold, fade-out and swipe-up MUST behave the same as 「刷新已取消」

#### Scenario: Triage finishes while the app is in the background

- **WHEN** the refresh capsule is showing 「正在刷新分流」 or 「将在其他任务完成后刷新分流」
- **AND** the app leaves the foreground and this triage run finishes before the app returns
- **THEN** returning to the foreground MUST NOT leave the capsule on 「正在刷新分流」
- **AND** the capsule MUST show 「分流刷新成功」 or 「分流失败」 for that run
- **AND** hold, fade-out and swipe-up MUST behave the same as a triage run that finishes in the foreground

### Requirement: Rerun keeps scroll and an already-open article

After a rerun, the list MUST keep the current scroll position when the same heaps and articles still exist. An article already open on the right MUST stay open. If the previous position no longer maps, the list MUST stay where it is rather than jumping to an invented heap.

#### Scenario: Heaps renamed under an open article

- **WHEN** a rerun changes heap titles while an article remains open
- **THEN** that article MUST remain open
- **AND** the list MUST NOT jump to the top unless the previous position cannot be mapped

### Requirement: Anomaly heaps stay first with evidence-gated opens

Each anomaly MUST be its own heap at the top of the AI-mode list. A run MUST NOT cap how many anomaly heaps it adds; heaps leave only by the 24-hour rule, mark-read, or ignore. The heap title MUST be the anomaly text. A timeline evidence row MUST open the local article when that row already stores the article link, or when its URL matches a current home-list article after ignoring a leading `www.` and a trailing slash. That local link, source, and publication date MUST be written when the evidence chain is stored on the group. Assembling the heap MUST fill a blank stored link from the current home list and MUST NOT replace a link that is already stored. Opening the home list MUST NOT run another pass that rematches every evidence row. When no local article matches, tapping that evidence MUST NOT open an article.

#### Scenario: Evidence not on the home list

- **WHEN** the first evidence link is not a current home-list article and no stored local article link is set
- **THEN** tapping that evidence MUST NOT open an article
- **AND** the anomaly heap MUST still appear at the top

#### Scenario: Timeline opens the stored local article

- **WHEN** a timeline evidence row already stores a local article link
- **THEN** tapping that row MUST open that local article

#### Scenario: Writing the chain stores the local article

- **WHEN** the evidence chain is written onto the group and a source URL matches a current feed article, ignoring a leading `www.` and a trailing slash
- **THEN** the stored local article link MUST be that feed article's link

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

Each anomaly heap's 24-hour lifetime MUST be computed from the newest evidence article still on the home list. Expiring one heap MUST NOT drop another heap whose newest article is still within 24 hours. Incremental inbox triage MUST merge new alerts with previous live alerts and MUST NOT replace the list with an empty same-run result. A successful manual full rerun MUST keep only the anomaly heaps computed by that run and MUST drop the previous run's heaps before the home list is assembled. Read or ignored signatures MUST still hide a heap the rerun computes again. Marking a heap as read MUST remove that heap from the AI-mode list and MUST NOT remove other anomaly heaps.

#### Scenario: Manual full rerun replaces prior heaps

- **WHEN** a manual full rerun on the inference-history card succeeds
- **THEN** only anomaly heaps from that run MUST remain on the AI-mode list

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

When a visible heap has four or more articles, the home AI list MUST show the newest three plus a 查看更多 control. The space above that control MUST be the same 12.dp used between news cards. The space from the bottom of that control to the next group title MUST equal the space from the bottom of a heap's last news card to the next group title: the existing lazy section spacer plus the section label's own top padding, with no extra bottom padding on the control. Tapping it MUST open a topic-list L2 that uses the same feed cards, Display Copy, and cache path as the home list. Portrait L2 MUST use the same overlay and bottom-bar exit timing as settings L2. Landscape L2 MUST open as the News tab child pane. Horizontal content padding on that L2 MUST stay 16.dp.

#### Scenario: Fourth article is behind more

- **WHEN** a named heap has four visible articles
- **THEN** the home list MUST show three articles and 查看更多
- **AND** the L2 MUST list all articles in that heap newest-first

### Requirement: AI cards show read later skip tags

Each AI-mode ordinary feed card MUST show a unified tag to the left of favorite on the same row: 现在读 for NOW, 稍后读 for LATER, 可跳过 for SKIP.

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

### Requirement: Merge rules survive a manual full rerun

A merge rule MUST store both heap ids and both heap titles. When applied, each side MUST bind first to a present heap with the same id, otherwise to a present heap whose compact title equals the stored title; a rule matching neither MUST stay stored and inert, and MUST NOT be deleted automatically. Every triage run, including manual full rerun, MUST seed the topic catalog with both sides of every titled merge rule (stored id + title), so a re-catalogued heap with the same name keeps the rule's id. The incremental-run seed list of existing heaps MUST stay unchanged except for appending rule heaps not already present by id or title. Rules saved before titles existed MUST be titled from the stored heaps when written, and once by migration step `inbox_merge_rule_titles_v14907` (inbox triage store and the cold-start snapshot mirror). The merge-rule panel MUST fall back to the stored titles when the rule's heap id is no longer visible.

#### Scenario: Full rerun renames heap ids

- **WHEN** the user merged 「华为智驾」 into 「华为汽车」 and then runs a manual full rerun that produces those two heaps with new ids
- **THEN** the merge MUST still fold 「华为智驾」 into 「华为汽车」
- **AND** the rule MUST still be listed under 「合并规则」 with both titles and still be cancellable

#### Scenario: Heap gone after rerun

- **WHEN** a full rerun produces no heap matching a rule's source by id or title
- **THEN** the rule MUST remain stored and listed
- **AND** MUST NOT merge any other heap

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

Anomaly heap titles MUST be Chinese short copy. SURGE MUST use `本批出现「话题名」话题骤增`. MUST NOT show English number words such as `one` mixed into the title. The unread action on an anomaly header MUST be `已读`, not `标已读`.

#### Scenario: Mixed English surge copy is rewritten

- **WHEN** a SURGE alert text is `one 话题骤增，美联储降息`
- **THEN** the visible heap title MUST be `本批出现「美联储降息」话题骤增`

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

### Requirement: Topic more list uses the news-card soft motion band

The topic-heap “查看更多” L2 MUST apply the same news-card enter and leave band as the home feed: 450ms fade-plus-slide enter, 300ms fade-plus-scale-to-0.94 leave, and at most eight new identities staggered by 45ms. The L2 MUST continue to use the same ordinary feed cards, Display Copy, and cache path. Fixing near-top back-to-top stutter on that L2 is out of scope for this change.

#### Scenario: Opening 查看更多 plays the same enter band

- **WHEN** the user opens 查看更多 for a heap with more than three articles
- **THEN** newly appearing cards on that L2 MUST use the news-card soft enter band
- **AND** MUST NOT appear with no item enter or leave at all

#### Scenario: Back-to-top stutter is not this change

- **WHEN** the user taps back-to-top on the 查看更多 L2
- **THEN** this change MUST NOT treat remaining near-top pause as a motion-band defect
- **AND** MUST NOT disable far pre-jump or add near-top lite warmup to “fix” that pause

### Requirement: Heap member titles never use RSS raw as precomputed display copy

Anomaly-heap evidence and other heap members on the first AI-mode screen MUST take visible titles from snapshot or sidecar display copy. The assembler MUST NOT write `item.title` into the formatted-title map. A title that equals the RSS raw string MUST be treated as not yet formatted and MUST NOT be shown as a precomputed title.

#### Scenario: Anomaly heap first frame uses display copy

- **WHEN** the home AI list first paints an anomaly heap whose snapshot has display-copy titles
- **THEN** evidence row titles MUST be those display-copy strings
- **AND** MUST NOT be the RSS raw titles

### Requirement: First AI-mode frame includes ordinary heaps

When the user was in AI list mode, cold start MUST paint ordinary named heaps on the first frame together with any anomaly heaps. The first-screen snapshot MUST store complete current heap membership and anomaly evidence, not a peek slice that drops ordinary heaps. Seeing only anomaly heaps on the first frame, then replacing the whole list about one second later, MUST count as this change failing.

#### Scenario: Kill process in AI mode still shows ordinary heaps first

- **WHEN** the home list is in AI mode with at least one ordinary named heap and the process is killed
- **THEN** the next cold start MUST restore AI mode
- **AND** the first painted AI list MUST include ordinary named heaps, not only anomaly heaps

### Requirement: Heap section labels may host two trailing actions

Ordinary heap labels MUST place 合并 left of 关注. SURGE labels MUST place 忽略 left of 已读. If both actions and the title do not fit one line, the title MAY wrap. Left and right content padding MUST stay on the frozen 16/8/6/40/10 values.

#### Scenario: Two actions without changing frozen padding

- **WHEN** an ordinary heap label shows 合并 and 关注
- **THEN** both actions MUST be visible
- **AND** chip/top-bar frozen padding constants MUST be unchanged

### Requirement: Right swipe moves an article out of its heap

On the AI-mode list, an article in a named heap or in 未分类 MUST reveal 「更换分组」 on a right swipe, opposite the existing left-swipe favorite action. Revealing it on one card MUST close any other revealed card, the same way the favorite action does. Anomaly-heap articles MUST NOT offer this action. Tapping 「更换分组」 MUST animate the card back to rest with the same close motion as the favorite button, and only then MUST open the existing heap index panel (议题目录) with every visible heap, not a separate dialog and not a shortened list. In that panel, every ordinary heap other than the source, and 未分类, MUST show a unified capsule button with an icon labelled 「更换到这里」. Anomaly heaps and the source heap MUST NOT show it, and choosing them MUST do nothing. Whether a heap is a valid target MUST be decided by `InboxTriageHeapUserPolicy`, not by the screen. Cancel or dismiss MUST leave the article in its current heap. The move MUST update the existing inbox triage heap records and the cold-start first-screen snapshot, so the result survives an app restart. The move MUST NOT reorder the news-tab heaps; a heap emptied by the move is removed and a newly created 未分类 heap is appended last. The system MUST NOT add a second store or Room.

#### Scenario: Move to another heap

- **WHEN** the user right-swipes an ordinary heap card, taps 「更换分组」, and taps 「更换到这里」 on another existing heap
- **THEN** the card MUST already be back at rest before the panel opens
- **AND** the article MUST belong to the chosen heap
- **AND** it MUST NOT remain in the previous heap
- **AND** the order of the other heaps on the news tab MUST NOT change

#### Scenario: Move survives restart

- **WHEN** the user moves an article and then kills and restarts the app
- **THEN** the article MUST still be in the chosen heap

#### Scenario: Cancel keeps the article

- **WHEN** the user opens the move panel and dismisses it
- **THEN** the article MUST remain in the original heap

#### Scenario: Anomaly cards and targets do not move

- **WHEN** the user swipes an article that belongs to an anomaly heap
- **THEN** 「更换分组」 MUST NOT be offered
- **AND** in the move panel, anomaly heaps and the source heap MUST NOT offer 「更换到这里」

### Requirement: Switching list mode keeps the heap order

Switching the home list between the AI-triage mode and the ordinary mode MUST NOT reorder the AI heaps. Followed heaps MUST NOT be lifted by a mode switch. Heap order MAY change only on new articles, a new triage run, merge, ignore, or follow.

#### Scenario: Mode round trip keeps order

- **WHEN** the user switches from AI mode to ordinary mode and back
- **THEN** the AI heaps MUST appear in the same order as before the switch

### Requirement: 查看更多可以右滑更换分组

AI 分流里，从某一分组点「查看更多」进入的页面 MUST 提供与主列表相同的右滑更换分组。换组确认之后，该资讯 MUST 离开当前这个查看更多页。若这次换组把当前分组的资讯全部移走，查看更多页 MUST 退出并回到上一级；横屏父子级时 MUST 只退出子级的查看更多页，父级保持打开。

#### Scenario: 换组后离开当前查看更多

- **WHEN** 用户在某一分组的查看更多页把一篇资讯换到别的分组
- **THEN** 该资讯 MUST 不再出现在这个查看更多页
- **AND** 它 MUST 出现在目标分组里

#### Scenario: 分组被搬空后退出子页

- **WHEN** 用户在查看更多页把该分组剩下的资讯全部换走
- **THEN** 查看更多页 MUST 关闭
- **AND** 横屏时父级页面 MUST 仍然开着

### Requirement: 挪入的分组按组内规则重排

资讯因更换分组进入某个分组后，该分组内的资讯 MUST 按 AI 分流已有的组内排序重排。组与组之间的先后 MUST NOT 因这次换组而重排。

#### Scenario: 新移入的资讯不钉在末尾

- **WHEN** 一篇资讯被换进某个已有分组
- **THEN** 该分组内的顺序 MUST 符合组内排序规则
- **AND** 其它分组的先后 MUST 保持换组前的顺序

### Requirement: 骤增话题必须是事件短语

话题骤增上报的片段 MUST 是事件短语：主体加上发生的事，例如美联储降息、泽连斯基访美。单独的人名或一个词（马斯克、芯片、华为、OpenAI）MUST NOT 作为骤增话题出现。纯符号、单字、半截外文，以及从标题上硬切出来的三个字，MUST NOT 作为骤增话题出现。一轮里骤增组的条数 MUST NOT 设上限；互相包含的话题合成一组。

#### Scenario: 碎片不上报

- **WHEN** 一批标题里反复出现纯符号、单字、半截外文或硬切的三个字
- **THEN** 这些片段 MUST NOT 显示为话题骤增

#### Scenario: 人名或一个词不上报

- **WHEN** 一批标题里反复出现「马斯克」「芯片」这类人名或单个词
- **THEN** 它 MUST NOT 显示为话题骤增

#### Scenario: 事件短语仍然可以上报

- **WHEN** 一个事件短语在本批里达到骤增条件
- **THEN** 它 MAY 显示为 `本批出现「事件短语」话题骤增`

### Requirement: 辟谣与结论反转按说法分组

辟谣组 MUST 只收标题指出某一条具体说法不实的资讯。「辟谣」只是机构、栏目、活动名字，或写成「尚未辟谣」这类否定时，MUST NOT 进辟谣组，也 MUST NOT 拿它联网。同一条说法 MUST 在同一组，不同说法 MUST 分组；组名 MUST 是 `本批出现「主题」辟谣`。联网检索词 MUST 是「说法 辟谣」，收回的网页 MUST 自己也在辟谣同一条说法。结论反转 MUST 按不同的事分组，组名 MUST 是 `本批出现「主题」反转`，检索词是那件事本身；已经进辟谣组的资讯 MUST NOT 再进反转组。说法或那件事里带「可能 / 或许 / 疑似 / 也许 / 大概率」时，辟谣组和反转组 MUST 照常成组；不确定措辞过滤只用于话题骤增。联网检索词 MUST 仍是完整说法，不受组名影响。

#### Scenario: 机构名里的辟谣不成组

- **WHEN** 一篇标题是「西北网络辟谣联盟在西安启动」
- **THEN** 它 MUST NOT 进辟谣组

#### Scenario: 两条说法分两组

- **WHEN** 本批同时有「教师工资减半」和「碘盐可防辐射」两条辟谣
- **THEN** MUST 出现 `本批出现「教师工资减半」辟谣` 和 `本批出现「碘盐可防辐射」辟谣` 两组

### Requirement: 异常组主题由模型起名并统一验收

骤增、辟谣、反转三类组 MUST 先由规则圈出资讯，再由模型按组内完整标题起主题。主题 MUST 写清谁或什么、发生了什么，MUST 不超过 16 个字，主题本身 MUST NOT 截断或带省略号。界面上主题超过 10 个字时 MUST 只显示前 10 个字并接 ⋯（U+22EF），刚好 10 个字 MUST 不打点；打点落在日期或数字中间时，MUST 退到这段日期或数字之前。忽略、合并和联网检索 MUST 用完整主题。日期 MUST 与标题里的完整日期一致，或者整个不写。人名、单个词、半句标题、标题里没有的数字和日期 MUST NOT 当主题。没有异常候选时 MUST NOT 为起名调用模型；没答到或不合格的组 MUST 最多再问一次。模型失败、答「无」或仍不合格时，这一组 MUST NOT 显示，资讯仍留在普通分组。已落盘的旧组 MUST 过同一道验收：被截断的先从检索词取回完整说法，仍不合格的 MUST NOT 显示。同一组的身份和已忽略的骤增 MUST 按规则认出的原话认，MUST NOT 随模型措辞变化。

#### Scenario: 日期不被切断

- **WHEN** 标题是「网传“铁路畅行积分12月31日统一清零”不实」
- **THEN** 组名 MAY 是 `本批出现「铁路畅行积分统一清零」辟谣` 或写全 12月31日；写全时界面显示 `本批出现「铁路畅行积分⋯」辟谣`
- **AND** MUST NOT 出现「铁路畅行积分12月3」

#### Scenario: 起不出主题就不成组

- **WHEN** 模型两次都没有给出合格主题
- **THEN** 这一组 MUST NOT 显示，也 MUST NOT 用标题片段或通用名顶替

### Requirement: 议题目录的骤增组有标签且间距走组标签

议题目录面板里，话题骤增的卡片组 MUST 有卡片组标签。该标签与下方卡片组标签的间距、以及与上方面板标题和横滑筛选的间隔，MUST 使用统一组标签的间距。MUST NOT 用改变横滑筛选或标签的内边距、外边距或行高来腾出这些间隔。

#### Scenario: 骤增组能看见组标签

- **WHEN** 议题目录里存在话题骤增卡片组
- **THEN** 该组 MUST 显示组标签
- **AND** 组标签与相邻标题、筛选和下一组标签的间隔 MUST 符合组标签间距

### Requirement: 收藏或文章播客把可跳过改为现在读

AI 分流标成可跳过的文章，在被 AI 收藏或生成了文章播客之后，其分流档位 MUST 更新为现在读。

#### Scenario: 收藏后档位变为现在读

- **WHEN** 一篇可跳过的文章被 AI 收藏
- **THEN** 它的分流档位 MUST 变为现在读

#### Scenario: 生成文章播客后档位变为现在读

- **WHEN** 一篇可跳过的文章生成了文章播客
- **THEN** 它的分流档位 MUST 变为现在读

### Requirement: 清理分流之后第一次切回 AI 才全量分流

清理资讯分流缓存完成、首页已回到普通列表之后，用户第一次从普通列表切换为 AI 分流列表时，MUST 触发一次完整 AI 分流。此后在仍有分流结果时，普通列表与 AI 列表之间的切换 MUST NOT 因切换本身重排主题组，也 MUST NOT 再自动跑一整表替换。

#### Scenario: 清理后的第一次切换跑完整分流

- **WHEN** 用户刚清理完资讯分流缓存并回到普通列表
- **AND** 用户第一次切换到 AI 分流列表
- **THEN** 系统 MUST 对当前首页资讯跑一次完整分流

#### Scenario: 平时切换不重排组

- **WHEN** 分流结果已经存在
- **AND** 用户在普通列表和 AI 列表之间切换
- **THEN** 主题组的先后 MUST NOT 因这次切换而改变

### Requirement: 异常组资讯画在证据链里且冷启动不截断

异常组资讯 MUST 画在证据链里，不得再用旧的异常组卡片主体冒充。旧异常组在冷启动时 MUST 完整保留，MUST NOT 截断成员。证据链时间轴 MUST 随卡片数伸缩。

#### Scenario: 证据链展示异常成员

- **WHEN** 首页 AI 分流存在异常组
- **THEN** 异常组资讯 MUST 出现在证据链中
- **AND** 冷启动后该异常组成员 MUST 仍完整

### Requirement: 云端分流整批空响应视为整次失败

每一批云端分流都没有回内容时，整次分流 MUST 失败，MUST NOT 用本地启发式冒充分流结果。单批失败时仍可用启发式补齐其余批次。

#### Scenario: 全部云端批次空

- **WHEN** 本轮所有云端分流批次都没有可用内容
- **THEN** 整次分流 MUST 记为失败
- **AND** MUST NOT 用纯本地启发式写成一次成功分流

#### Scenario: 单批失败可启发式补齐

- **WHEN** 某一批云端失败，其它批次有内容
- **THEN** 系统 MAY 用启发式补齐失败批次
- **AND** MUST NOT 因此把整次标成「全部云端空响应失败」

### Requirement: Enqueue claim is memory-only; durable key only after successful persist

Claiming a candidate key at enqueue MUST update only the in-memory auto-bump claim used to prevent duplicate enqueue. It MUST NOT write the durable last-triaged candidate key. The durable key MUST be written only after that run successfully persists inbox heaps or the home display snapshot for the candidate set.

#### Scenario: Enqueue does not durable-claim

- **WHEN** inbox triage enqueue succeeds and claims the candidate key
- **THEN** the in-memory last auto-bump key MAY equal that candidate key
- **AND** the durable last-triaged candidate key MUST NOT be written solely because of that enqueue claim

#### Scenario: Durable key after persist

- **WHEN** the run successfully persists heaps or the home display snapshot for the candidate set
- **THEN** the durable last-triaged candidate key MUST be set to that candidate key

### Requirement: Cancel incomplete triage releases memory claim

When the user cancels an inbox triage run that has a memory claim but has not successfully persisted for that key, the system MUST unclaim the memory claim (and roll back a durable key that was written only by the old enqueue-claim bug) so the same key MAY auto-bump again. When durable completion for that key already reflects successful persist, cancel MUST NOT clear that durable key.

#### Scenario: Cancel before success unclaims

- **WHEN** triage has a memory claim and has not successfully persisted for that key
- **AND** the user cancels triage
- **THEN** the system MUST clear the memory claim
- **AND** a later refresh with the same candidate key MUST be allowed to auto-bump again

#### Scenario: Cancel after successful persist keeps durable key

- **WHEN** durable last-triaged key was written after successful persist for that candidate key
- **AND** the user cancels related UI or leftover work
- **THEN** the system MUST NOT clear that durable key solely because of that cancel

### Requirement: 异常组外部证据卡标题去掉记者署名和粘上的正文

异常组外部证据卡的可见标题 MUST 只保留报纸或网页标题本身。MUST NOT 把记者署名、来源尾巴和后面的正文粘成一条标题。标题里本来就有「记者」且不是署名尾巴时 MUST 保留原文。

#### Scenario: 报纸标题去掉署名尾巴

- **WHEN** 外部证据原文是「涉及商业秘密还要过“脱密关” □ 本报记者 刘中全 办案法官商淼告诉记者」
- **THEN** 证据卡可见标题 MUST 是「涉及商业秘密还要过“脱密关”」
- **AND** MUST NOT 把记者署名和后面的正文一起显示
