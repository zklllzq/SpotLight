# landscape-summary-pager-under-rail Specification

## Purpose
Requires the landscape home summary pager and AI-mode ordinary feed-card swipe to travel under the existing full-page-source navigation rail as one list card, matching feed swipe, without a second copy or glass across the pane split.

## Requirements

### Requirement: Summary pages stay the same card under the rail

In landscape, dragging the home summary pager horizontally MUST keep that summary card in the list tree and MUST move it under the vertical island and the mini-player bead. Those occluded pixels MUST remain in the existing page sample so the island and bead liquid glass can blur them. Regions of the former rail band that are not covered by the island or the bead MUST show the card. The full-height rail plate MUST NOT be required for this motion.

#### Scenario: Adjacent page enters the rail band

- **WHEN** the user drags the summary pager toward the left chrome in landscape
- **THEN** the moving page MUST remain the same composed card in the list
- **AND** the portion under the vertical island or the mini-player bead MUST stay in the page sample used by that glass
- **AND** the uncovered part of the former rail band MUST show the card

### Requirement: No second copy and no off-window-only sample

The implementation MUST NOT hide the in-tree card and redraw a second summary under the rail. MUST NOT rely only on an off-window sample pad to fake motion under the rail.

#### Scenario: Forbidden second card

- **WHEN** a landscape summary drag is in progress
- **THEN** the left pane MUST NOT stack a second visual copy of the summary
- **AND** motion under the rail MUST come from the same in-tree card

### Requirement: Glass must not cross the left-right pane split

Rail glass and top-bar glass MUST NOT be drawn across the landscape parent-child pane split in order to "fix" edge blur.

#### Scenario: Drag does not paint over the article pane

- **WHEN** the summary card travels under the rail
- **THEN** glass MUST NOT extend across the split into the right article pane
- **AND** the rail MAY still frost content that is inside the list's extended viewport

### Requirement: Summary height follows the current page

The summary pager **host** height MUST follow the current page, including an empty/shorter card. Each summary **card** MUST keep its own wrap-content height. MUST NOT force all pages to the same measured height (no `height()` constraint fed back into the pager). MUST NOT keep the tallest composed neighbor height after the user settles on a short page. The AI-mode list below MUST move up or down with that host height change. Horizontal overflow under the rail MUST remain allowed.

#### Scenario: Swipe to an empty summary card

- **WHEN** the user swipes the landscape summary pager onto an empty or shorter card
- **THEN** the pager host height MUST shrink to that card
- **AND** the topic-heap list below MUST move up with the height change

### Requirement: AI-mode feed cards swipe under the rail like ordinary cards

In landscape AI mode, swiping an ordinary feed card to favorite MUST keep that card in the list tree and MUST move it under the vertical island and the mini-player bead, using the same page sample as the ordinary list. MUST NOT draw a second card. Resting summary position MUST stay in the content inset (16.dp). MUST NOT add rail width as per-page start padding or `startViewportExtra`. Neighbor summaries MUST keep 32.dp gap (16+16, `pageSpacing` 0). Changing page height MUST NOT rebuild the pager wrapper. Uncovered parts of the former rail band MUST show the card.

#### Scenario: AI-mode card travels under the rail

- **WHEN** the user swipes an ordinary feed card toward the left chrome in landscape AI mode
- **THEN** that card MUST remain the in-tree card
- **AND** pixels under the vertical island or the mini-player bead MUST be sampled by that existing glass
- **AND** uncovered pixels in the former rail band MUST show the card

#### Scenario: Resting summary is not under the rail

- **WHEN** the landscape summary pager is idle on the current page
- **THEN** that card MUST sit in the content column at 16.dp, not under the vertical island

### Requirement: Guard covers summary pager as well as feed swipe

Automated guards that already lock feed and podcast cards to the list-under-rail extend MUST also lock the summary pager path and the AI-mode ordinary feed-card swipe path. A passing suite MUST NOT drop either path from that lock. The lock MUST require the card to travel under the vertical island and mini-player, not under a full-height rail plate.

#### Scenario: Summary pager listed in under-rail guard

- **WHEN** the under-rail regression tests run
- **THEN** they MUST fail if the summary pager no longer participates in the same-card extend under the vertical island
- **AND** they MUST still forbid hide-visual dual-card approaches

#### Scenario: AI-mode feed card listed in under-rail guard

- **WHEN** the under-rail regression tests run
- **THEN** they MUST fail if AI-mode ordinary feed cards no longer participate in the same-card extend under the vertical island

### Requirement: Feed and podcast cards use the same under-island path

横屏资讯卡和播客卡的左滑 MUST 仍是列表里的同一张卡，并伸到竖向底岛和迷你播放器下面。被盖住的像素 MUST 留在现有页面采样里，供岛和播放器的液态玻璃模糊。没有被岛或播放器盖住的原左栏带 MUST 露出卡片。MUST NOT 另画一张卡。

#### Scenario: Feed card under the island

- **WHEN** 用户把横屏资讯卡或播客卡滑向左栏
- **THEN** 移动的 MUST 仍是列表里的那一张
- **AND** 岛和播放器盖住的部分 MUST 能被它们的液态玻璃采样到
- **AND** 空白处 MUST 露出卡片
