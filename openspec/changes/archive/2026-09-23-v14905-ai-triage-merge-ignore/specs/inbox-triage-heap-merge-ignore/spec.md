## Purpose

Defines user-controlled AI-heap merge and surge-ignore: ordinary-heap 合并, catalog 合并到这里 / 取消合并, SURGE 忽略 / 取消忽略, persistence, and configuration import/export. Automatic model alias merging is out of scope.

## ADDED Requirements

### Requirement: User can merge a named heap into another named heap

Ordinary AI-mode named heaps MUST show a 合并 action to the left of 关注 on the section label. Tapping 合并 MUST open the same heap-index catalog as tapping the heap title. Each catalog card except the current heap, 未分类, and anomaly heaps MUST offer 合并到这里. After confirm, the source heap MUST disappear, its cards MUST move into the target heap with the existing list item placement animation, and later incremental or full triage that assigns the source catalog MUST still display those articles in the target heap.

合并 MUST NOT target 未分类. MUST NOT use an anomaly heap as source or target. MUST NOT merge a heap into itself. A→B then B→C MUST resolve to C. Multiple sources MAY merge into one target.

#### Scenario: Merge moves cards and hides the source heap

- **WHEN** the user taps 合并 on heap A and 合并到这里 on heap B
- **THEN** heap A MUST leave the AI list
- **AND** A's cards MUST appear under B using the existing list item motion
- **AND** a later incremental triage that assigns a new article to A's catalog MUST show that article under B

#### Scenario: Forbidden merge targets stay unavailable

- **WHEN** the merge catalog is open from a named ordinary heap
- **THEN** 未分类, anomaly heaps, and the current heap MUST NOT show 合并到这里

#### Scenario: Chain and multi-source

- **WHEN** A is merged into B and B is merged into C, or D and E are both merged into C
- **THEN** articles from A, D, and E MUST display under C
- **AND** later triage MUST keep displaying them under C until the user cancels the rules

### Requirement: Merge rules appear at the bottom of the heap catalog

The heap-index panel MUST list a 合并规则 section below the catalog, each rule on a unified card with 取消合并 on the right. Tapping 取消合并 MUST restore the source heap when that catalog still exists in the current triage result, move cards back with the existing list motion, and stop applying that rule to later triage. If the source catalog no longer exists, the rule MUST be removed and cards MUST stay where they are; the UI MUST NOT invent an empty source heap.

#### Scenario: Cancel merge restores the source heap

- **WHEN** the user taps 取消合并 for A→B and A still exists in the current triage catalogs
- **THEN** heap A MUST reappear
- **AND** the previously moved cards MUST return to A with existing list motion
- **AND** later triage that assigns A's catalog MUST show A again

### Requirement: User can ignore a surge anomaly heap by extracted topic name

SURGE anomaly heaps MUST show 忽略 to the left of 已读. Tapping 忽略 MUST remove that heap immediately and MUST prevent later SURGE heaps whose extracted topic name matches from appearing. Identity MUST be the extracted topic name, not the raw title string. Cancel-ignore MUST allow future matching surges; it MUST NOT immediately insert an empty surge heap.

#### Scenario: Ignore hides current and future matching surges

- **WHEN** the user taps 忽略 on a SURGE heap whose extracted topic name is T
- **THEN** that heap MUST leave the list
- **AND** a later SURGE whose extracted topic name is T MUST NOT appear

#### Scenario: Cancel ignore only affects future surges

- **WHEN** the user taps 取消忽略 for topic T
- **THEN** the ignored-topic row MUST disappear
- **AND** the list MUST NOT immediately show an empty SURGE heap for T

### Requirement: Ignored surge topics appear below merge rules

The heap-index panel MUST list 已忽略的骤增话题 below 合并规则, each on a unified card with 取消忽略.

#### Scenario: Ignored topics sit below merge rules

- **WHEN** at least one merge rule and one ignored topic exist
- **THEN** the catalog MUST show 合并规则 above 已忽略的骤增话题
- **AND** both sections MUST use unified cards with a trailing capsule action

### Requirement: Merge and ignore rules persist and round-trip configuration

Merge and ignore rules MUST persist in the inbox-triage store and MUST be included in personal configuration export/import. Killing the process MUST keep the rules. Debug-injected heaps MUST NOT persist.

#### Scenario: Kill process keeps merge and ignore

- **WHEN** the user has merge and ignore rules and the process is killed
- **THEN** the next cold start MUST still apply those rules

#### Scenario: Export then import keeps rules

- **WHEN** the user exports configuration and imports it on another install of this version
- **THEN** merge rules and ignored topic names MUST be restored
