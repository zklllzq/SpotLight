## ADDED Requirements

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
