## ADDED Requirements

### Requirement: Heap merge, ignore, and debug heap commands are catalogued

User-visible 合并, 合并到这里, 取消合并, 忽略, 取消忽略, and Debug AI-heap inject actions MUST exist in the command catalog with both portrait and landscape chains. Former `debug.anomaly` catalog names MUST be replaced by heap-debug names (aliases MAY remain one version). Adapters MUST NOT assign `selectedTab`, `openSubPage`, or list `scrollToItem`.

#### Scenario: Merge has portrait and landscape chains

- **WHEN** the catalog is checked for heap merge
- **THEN** a command MUST exist for opening merge from an ordinary heap
- **AND** it MUST document the portrait chain and the landscape chain
- **AND** both chains MUST finish on the heap catalog panel
