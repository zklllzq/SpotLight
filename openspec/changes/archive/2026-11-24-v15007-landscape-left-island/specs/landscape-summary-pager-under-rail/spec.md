## MODIFIED Requirements

### Requirement: Summary pages stay the same card under the rail

In landscape, dragging the home summary pager horizontally MUST keep that summary card in the list tree and MUST move it under the vertical island and the mini-player bead. Those occluded pixels MUST remain in the existing page sample so the island and bead liquid glass can blur them. Regions of the former rail band that are not covered by the island or the bead MUST show the card. The full-height rail plate MUST NOT be required for this motion.

#### Scenario: Adjacent page enters the rail band

- **WHEN** the user drags the summary pager toward the left chrome in landscape
- **THEN** the moving page MUST remain the same composed card in the list
- **AND** the portion under the vertical island or the mini-player bead MUST stay in the page sample used by that glass
- **AND** the uncovered part of the former rail band MUST show the card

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

## ADDED Requirements

### Requirement: Feed and podcast cards use the same under-island path

横屏资讯卡和播客卡的左滑 MUST 仍是列表里的同一张卡，并伸到竖向底岛和迷你播放器下面。被盖住的像素 MUST 留在现有页面采样里，供岛和播放器的液态玻璃模糊。没有被岛或播放器盖住的原左栏带 MUST 露出卡片。MUST NOT 另画一张卡。

#### Scenario: Feed card under the island

- **WHEN** 用户把横屏资讯卡或播客卡滑向左栏
- **THEN** 移动的 MUST 仍是列表里的那一张
- **AND** 岛和播放器盖住的部分 MUST 能被它们的液态玻璃采样到
- **AND** 空白处 MUST 露出卡片
