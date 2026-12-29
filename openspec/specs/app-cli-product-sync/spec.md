# app-cli-product-sync Specification

## Purpose
产品面增删改必须同步命令目录；漏登记或入口已删仍可调用都算失败。

## Requirements

### Requirement: 增删改必须同步目录

此后新增、删除或改名的页面、功能、交互入口或用户可见视觉状态，MUST 在同一变更中更新命令目录与双向对照表。未登记的新入口 MUST NOT 被宣称为可测。

#### Scenario: 新子页没有命令则对照失败

- **WHEN** 产品新增一个用户可打开的设置子页
- **THEN** 同一变更 MUST 增加对应命令与对照行
- **AND** 缺行时双向对照验收 MUST 失败

### Requirement: 入口删了命令必须明确失败

产品已删除或永久隐藏的入口，对应命令 MUST 明确失败或回「这台没有这项」，MUST NOT 继续打到已不存在的路径或静默成功。

#### Scenario: 僵尸命令不得绿

- **WHEN** 目录仍留着已删除入口的命令名
- **THEN** 调用该命令 MUST 失败或回没有这项
- **AND** 双向对照 MUST 把该条标为僵尸失败

### Requirement: 对照表双向都要绿

交付与后续回归 MUST 跑双向对照：从页面逻辑与菜单推到目录，再从目录推回实现。任一方向缺项 MUST 失败。

#### Scenario: 只能正向不够

- **WHEN** 所有命令都能找到实现，但仍有用户菜单项没有命令
- **THEN** 对照验收 MUST 失败
- **AND** MUST NOT 只跑「命令 → 实现」单向

### Requirement: 发令说明与会话总结须跟目录同一套说法

项目技能、宿主机帮助与采集说明 MUST 与目录同一套说法：面用左栏/右栏/还留着旧页，连发用本机逐步跑，总结 HTML MUST 每次都写且分段与表头用大白话。MUST NOT 另开规则文件只放总结文案。MUST NOT 用内部词（路由、层、到达与面）当用户可见表头。

#### Scenario: 总结表头是人话

- **WHEN** 结束一次命令会话并写出 HTML
- **THEN** 表头 MUST 含停在哪一页、左栏、右栏、还留着旧页
- **AND** MUST NOT 用「路由」「层」当表头

### Requirement: AI-mode home ships catalog, guide, and serial meals together

Shipping the AI-mode list MUST update `CliProductSurface` and `CliCatalog` together, plus `CliUserPath`, `CliAgentGuide`, the lightspot-cli skill, and `lsctl help|collect`. Adding a user-tappable control MUST update those surfaces in the same batch as the UI change. MUST NOT land the control first and backfill commands later. Serial meals MUST only chain already-registered commands via `lsctl serial --id <scene> --run`. MUST NOT add `journey.*` commands. Landscape home judgements MUST use left / right / leftover panes and MUST treat home as the left pane.

#### Scenario: New control ships with its command

- **WHEN** a new tappable home heap or filter-row control is added
- **THEN** its catalog id, portrait chain, landscape chain, and on-screen hit MUST exist in the same source change
- **AND** MUST NOT be deferred to a later command-only task

#### Scenario: Guide still mentions the old triage card

- **WHEN** the inbox triage card is gone
- **THEN** agent guide, skill, and `lsctl help` MUST NOT tell the operator to tap that card
- **AND** they MUST describe the circular top-bar mode control, the inference-history rerun control, the heap-title panel, follow, `home.heap.more`, and anomaly mark-read

#### Scenario: Serial meal uses hits not placeholder URLs

- **WHEN** a serial meal opens an article from an AI-mode heap
- **THEN** the meal MUST fill the link from `$HIT_ARTICLE` or an equivalent live hit
- **AND** MUST NOT embed a placeholder URL

### Requirement: Each stage ships catalog with the UI

If a stage changes a control the user can tap, that stage MUST update the command catalog, portrait and landscape chains, and agent guide in the same delivery. A later stage MUST NOT be used to backfill missing commands for an already-merged stage.

#### Scenario: Navigation owner lands with catalog

- **WHEN** the navigation owner replaces Activity rememberSaveable tab state
- **THEN** tab and back commands MUST still hit the same user-visible chains
- **AND** the catalog sync guard MUST stay green in that stage

### Requirement: Product surface generates heap merge and ignore commands

`CliProductSurface` MUST generate the heap merge/ignore/debug-heap commands; `CliCatalog` MUST only forward. Bidirectional guards MUST fail if the UI actions exist without catalog rows or catalog rows point at removed debug-anomaly copy.

#### Scenario: Surface and catalog stay paired

- **WHEN** 合并 is visible on an ordinary heap
- **THEN** the generated product surface MUST include the matching merge command id
- **AND** `CliCatalog` MUST expose that same id without a second handwritten table

### Requirement: Product surface mirrors model Zip import wording

The product surface catalog MUST stay bidirectional with the CLI catalog for the model Zip import settings action after the label change.

#### Scenario: Bidirectional sync after label change

- **WHEN** the model Zip import settings label is updated
- **THEN** product surface and CLI catalog MUST both reflect the new label for that action
- **AND** guards that lock catalog sync MUST remain green

### Requirement: 书房顶栏、习惯入口与洞察页删除须同步命令

书房主列表加上统一顶栏、我的习惯入口挪到第一项并在生成后换成摘要卡、阅读洞察独立页删除，MUST 在同一变更中更新命令目录与双向对照表。已删除的阅读洞察独立入口，对应命令 MUST 删除，MUST NOT 继续打到已不存在的路径。

#### Scenario: 洞察独立页删了命令也删

- **WHEN** 阅读洞察独立页从产品中删除
- **THEN** 命令目录 MUST 不再保留打开该页的命令
- **AND** 双向对照验收 MUST 通过

### Requirement: 阅读洞察周期筛选改形态后命令仍同步

阅读洞察周期筛选改到组标签右侧后，原有本周、上周、近 30 天命令 MUST 仍在同一变更里可调用。命令成功后，组标签右侧当前档位 MUST 与命令结果一致。对照表 MUST 双向为绿。

#### Scenario: 改筛选形态后命令仍在

- **WHEN** 周期筛选改成组标签右侧菜单
- **THEN** 本周、上周、近 30 天三条命令 MUST 仍能切到对应周期
- **AND** 界面右侧当前档位 MUST 跟着变
