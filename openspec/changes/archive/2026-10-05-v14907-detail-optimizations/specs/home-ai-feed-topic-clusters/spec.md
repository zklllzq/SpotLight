## MODIFIED Requirements

### Requirement: Auto refresh plus a manual rerun control

New home articles MUST trigger an automatic triage rerun of only pending (new or unassigned) articles; that run MUST merge into existing heaps. Manual rerun MUST send the full current home feed and replace the snapshot. The list tip MUST NOT say 「正在刷新分流」 while the inbox triage task is only waiting. When another task is actually ahead of inbox triage, and heaps already exist, the list MUST show the top tip 「将在其他任务完成后刷新分流」; when no heaps exist, the empty page MUST show that same sentence. When no other task is ahead, that waiting sentence MUST NOT be shown. When inbox triage itself is running, if heaps already exist the list MUST show the top tip 「正在刷新分流」; if no heaps exist the empty page MUST show 「正在刷新分流」. The tip MUST remain until triage has fully finished, including the snapshot write after the handoff flag clears. When the tip leaves, it MUST fade out with the list item motion. It MUST NOT shrink and then hold before that fade.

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
- **THEN** the list MUST NOT show 「将在其他任务完成后刷新分流」
- **AND** MUST NOT show 「正在刷新分流」

#### Scenario: Tip leaves only when triage has finished

- **WHEN** the handoff flag clears while triage is still writing its snapshot
- **THEN** the refresh tip MUST still be visible
- **AND** when triage has fully finished the tip MUST fade out
- **AND** it MUST NOT shrink and hold before the fade

#### Scenario: Manual rerun in AI mode

- **WHEN** the user taps the manual rerun control and the triage run is actually running
- **THEN** a triage run MUST start over the full current home feed
- **AND** the user MUST see 「正在刷新分流」 as the top tip or the empty-page sentence

### Requirement: Named heaps order by recency bands then follow

Named heaps MUST be ordered by the newest article in the heap, first by recency band (24h, then 7 days, then older). Inside a band, followed heaps MAY sort above unfollowed heaps only while the user follows fewer than 8 topics; at 8 or more followed topics, follow MUST NOT boost. Inside a heap, articles MUST be ordered by bucket first: 现在读, then 稍后读, then 可跳过. A newer 可跳过 article MUST NOT appear above an older 现在读 or 稍后读 article in the same heap. Inside the same bucket, newer publication time MUST come first. 未分类 MUST stay last. Anomaly heaps MUST stay ahead of named heaps.

#### Scenario: Old NOW heap is not forced to the top

- **WHEN** a heap's articles are marked read but its newest article is several days old
- **AND** another heap has a newer article
- **THEN** the newer heap MUST appear above the old read-heavy heap

#### Scenario: Newer skip does not leap over older read

- **WHEN** the same heap contains an older 现在读 article and a newer 可跳过 article
- **THEN** the 现在读 article MUST appear above the 可跳过 article
- **AND** two 可跳过 articles MUST still be newest-first among themselves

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

## ADDED Requirements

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
