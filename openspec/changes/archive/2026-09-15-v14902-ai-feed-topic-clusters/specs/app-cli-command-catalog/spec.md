## ADDED Requirements

### Requirement: AI list mode and manual rerun are catalogued gestures

The home AI-mode toggle and the AI-mode manual rerun control MUST each have a catalog command with a portrait chain and a landscape chain. Mode MUST hit the circular home filter-row toggle. Rerun MUST hit the inference-history card control, not a home filter-row pill. Both MUST hit the real on-screen control. A switch command MUST move only toward the requested mode and MUST NOT flip off then on when already there. The removed inbox-triage card MUST NOT leave a zombie command.

#### Scenario: Toggle already in AI mode

- **WHEN** the home list is already in AI mode and the mode command asks for AI mode
- **THEN** the adapter MUST NOT first switch back to the ordinary list
- **AND** the command MUST report already-there or success without a fake off-on cycle

#### Scenario: Old card command is gone or retargeted

- **WHEN** the inbox triage card is removed
- **THEN** a command that still points only at that card MUST NOT remain registered
- **AND** manual rerun MUST be reachable from a live hit on the new control

### Requirement: Cluster cards open via existing article hits

Opening an AI-mode feed card or anomaly evidence MUST use the existing article-open command with a link taken from `article.card.` hits. Heap titles MUST NOT be registered as article-open targets. Title hits MUST open the heap index panel. Choosing a panel row MUST close the panel and jump via the existing home list scroll session. The adapter MUST NOT call `scrollToItem`. Follow and anomaly mark-read MUST each have a catalog command with portrait and landscape chains. Anomaly ignore MUST NOT remain registered.

#### Scenario: Title has no article-open hit

- **WHEN** the observer lists hits on an AI-mode home list
- **THEN** heap titles MUST NOT appear as article-open hits
- **AND** each visible AI-mode feed card that can open MUST expose an `article.card.` hit

#### Scenario: Title hit opens the index panel

- **WHEN** a heap-title command runs
- **THEN** the heap index panel MUST open
- **AND** the adapter MUST NOT open an article

#### Scenario: Panel row jumps with the list scroll session

- **WHEN** a panel-row jump command runs
- **THEN** the panel MUST close
- **AND** the list MUST move using the existing home list scroll session
- **AND** the adapter MUST NOT call `scrollToItem`

#### Scenario: Follow and anomaly actions are catalogued

- **WHEN** the catalog is validated after this change
- **THEN** follow and anomaly mark-read MUST each have a live hit and both orientation chains
- **AND** none of those commands MAY remain as zombies pointing at removed chrome
- **AND** `home.anomaly.ignore` and `home.anomaly.dismiss` MUST NOT remain registered

### Requirement: Heap more and title hits have no empty anomaly aliases

Opening the topic L2 MUST use `home.heap.more`. Heap titles MUST use `home.heap.title` only. `home.anomaly.open` and `home.anomaly.expand` MUST NOT remain registered as empty aliases on the same title. Observer hits used to pick `$HIT_ARTICLE` MUST be on-screen only (cap 80) and MUST NOT include off-screen heap rows.

#### Scenario: Empty anomaly open is gone

- **WHEN** the catalog is validated after this change
- **THEN** `home.anomaly.open` and `home.anomaly.expand` MUST NOT be registered
- **AND** tapping a heap title MUST only expose `home.heap.title`

#### Scenario: Off-screen rows are not article hits

- **WHEN** an AI-mode heap has rows below the viewport
- **THEN** `$HIT_ARTICLE` MUST NOT be filled from those off-screen rows
