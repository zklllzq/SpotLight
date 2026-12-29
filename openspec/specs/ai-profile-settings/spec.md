# ai-profile-settings

## Purpose

User-configurable AI profile automatic refresh frequency: debounce tiers, daily incremental caps, unified cloud/on-device gating at `AiProfileScheduler`, and export/import parity.

## Requirements

### Requirement: User-configurable incremental profile refresh debounce

The app MUST allow users to configure AI profile automatic refresh debounce from 我的习惯 page via `UnifiedMenuSettingRow`.

#### Scenario: Debounce tiers

- **WHEN** user selects debounce tier IMMEDIATE, STANDARD (30s), POWER_SAVE (5min), or MANUAL_ONLY
- **THEN** `AiProfileScheduler` MUST apply the corresponding debounce delay to all automatic profile enqueue paths
- **AND** MANUAL_ONLY MUST suppress automatic enqueue except exempt triggers

#### Scenario: Default debounce

- **WHEN** user has never changed the setting
- **THEN** debounce MUST default to STANDARD (30 seconds)

### Requirement: Daily incremental profile refresh cap

The app MUST allow users to configure a daily cap on automatic incremental profile refreshes.

#### Scenario: Cap tiers

- **WHEN** user selects cap UNLIMITED, LOOSE (5), STANDARD (3), or MINIMAL (1) per calendar day
- **THEN** automatic incremental enqueues beyond the cap MUST be skipped until next local midnight
- **AND** the app MUST show a subtle message on 我的习惯 when cap is reached

#### Scenario: Exempt triggers

- **WHEN** trigger is ManualRefresh, DailyBeforeInboxTriage, FullAfterClassification, AfterCleanup, or first-time Full
- **THEN** cap and MANUAL_ONLY debounce MUST NOT block execution

#### Scenario: Pending merge after cap

- **WHEN** cap blocks an automatic refresh but profile-relevant data changed
- **THEN** pending changes MUST merge and MAY run after cap resets

### Requirement: Cloud and on-device unified scheduler gating

Profile refresh frequency settings MUST apply at `AiProfileScheduler` before cloud or on-device routing.

#### Scenario: Cloud incremental obeys debounce

- **WHEN** incremental profile routes to cloud Flash/Pro
- **THEN** debounce and daily cap MUST still apply at enqueue time

### Requirement: Settings export and import

Personal configuration export/import MUST include profile refresh debounce and daily cap keys.

#### Scenario: Export includes new keys

- **WHEN** user exports personal configuration
- **THEN** export MUST include profile refresh settings with stable key names

### Requirement: Per-capability cloud DeepSeek tier picker

AI Capability Management settings MUST provide a cloud tier picker per capability styled like the on-device forced-level picker, offering **DeepSeek V4 Flash** and **DeepSeek V4 Pro** (names consistent with existing cloud labels). Picker MUST be enabled when capability run mode uses cloud inference.

#### Scenario: User selects Pro for daily summary

- **WHEN** user sets MULTI_SUMMARY capability cloud tier to DeepSeek V4 Pro
- **THEN** cloud routing for that capability MUST use `deepseek-v4-pro`
- **AND** task list pipeline label MUST reflect Pro

### Requirement: Cloud model routing follows capability settings only

The system MUST NOT use separate trigger-based defaults (such as full refresh Pro / incremental Flash) for AI profile cloud calls. All cloud model selection MUST follow the per-capability setting in AI Capability Management, including AI_USER_PROFILE.

#### Scenario: AI profile cloud call uses capability setting

- **WHEN** AI profile cloud refresh runs
- **THEN** model id MUST come from AI_USER_PROFILE capability cloud tier setting
- **AND** MUST NOT use independent trigger-based model selection

#### Scenario: Search helper uses capability setting

- **WHEN** semantic search invokes cloud DeepSeek
- **THEN** model id MUST respect SEMANTIC_SEARCH capability cloud tier setting

### Requirement: AI 能力管理设置页卡片组重构

`AiCapabilitySettingsScreen` 12 张能力卡 SHALL 重构为每能力=一卡片组（5 行连体 `UnifiedCard` First/Middle/Last）：①`UnifiedCardContainer` 标题+副标题+`UnifiedSwitch`（checked = currentChoice != DISABLED）②`UnifiedMenuSettingRow`「运行方式」③「端侧运行后端」④「端侧运行模型」⑤「云侧运行模型」。组间 SHALL 用 `UnifiedSectionLabel`（首组 `isFirstSection=true`）+ `SectionGroupGap` 16dp，替代当前 `Spacer(12.dp)`。

#### Scenario: 每能力呈 5 行连体卡片组

- **WHEN** 用户进入 AI 能力管理设置页
- **THEN** 12 个能力各呈 5 行连体卡片组，组间有组标签与 16dp 间距

### Requirement: AI 能力开关映射 DISABLED 与 last-value

能力开关 `UnifiedSwitch` SHALL 映射 `checked = currentChoice != DISABLED`。`onCheckedChange` 关闭时设 `DISABLED`，开启时恢复**上次关掉前用的运行方式**（last-value，持久化）。系统 SHALL 在 `LlmSettingsViewModel` 新增持久化「上次 choice」字段，`setModelChoice` 写入 last + 当前。能力 disable SHALL 不设 `userStopRequested`（mem-029，能力 disable ≠ 用户列表取消）。

#### Scenario: 关闭开关设 DISABLED

- **WHEN** 用户关闭某能力开关
- **THEN** 该能力 `setModelChoice(DISABLED)`，不设 `userStopRequested`

#### Scenario: 开启开关恢复上次运行方式

- **WHEN** 用户关闭后再打开某能力开关
- **THEN** 系统恢复上次关掉前用的运行方式（last-value），而非默认 choice 或 CLOUD_ONLY

### Requirement: AI 能力菜单走 UnifiedMenuSettingRow 标准管线

能力组内 4 个设置项（运行方式/端侧后端/端侧模型/云侧模型）SHALL 走 `UnifiedMenuSettingRow` 标准管线（`onCardClick` 触发 `toggleModelMenu` + `UnifiedMenu`），禁按 Screen 分叉 overlay/anchor（mem-049）。云侧模型行不可用时（`cloudPickerEnabledForRow=false`）SHALL 整行置灰（alpha 0.45，对齐按钮 disabled）。

#### Scenario: 整卡点击弹 UnifiedMenu

- **WHEN** 用户点击「端侧运行后端」卡片
- **THEN** 弹出 `UnifiedMenu`（经 `UnifiedMenuSettingRow` 标准管线），非按 Screen 分叉的自定义菜单

#### Scenario: 云侧模型行不可用置灰

- **WHEN** 某能力当前运行方式为「始终端侧」，`cloudPickerEnabledForRow=false`
- **THEN** 「云侧运行模型」卡片整行 alpha 0.45 置灰，点击无响应

### Requirement: 画像不感兴趣主题剔除 RSS 源名

AI 画像的不感兴趣主题 SHALL 以用户选择的类型与手动输入为主；RSS 订阅名 SHALL NOT 作为主题进入画像；历史画像中的 RSS 源名 SHALL 在清理流程中剔除。

#### Scenario: 画像主题无 RSS 源名

- **WHEN** 画像生成或刷新后查看不感兴趣主题
- **THEN** 主题列表不含任何 RSS 订阅名

### Requirement: Reading depth uses 500 characters per minute

Reading engagement MUST be dwell time divided by the estimated time to read the stored word count. The estimate MUST use 500 characters per minute. Stored facts that were computed at 350 characters per minute MUST be recomputed from their stored dwell and word count by the version migration step. The same step MUST run again after a personal-config import. The system MUST NOT recompute them as a side effect of reading the profile. The system MUST NOT invent a new reading signal.

#### Scenario: New session uses 500

- **WHEN** a reading fact is written after this version
- **THEN** engagement MUST use 500 characters per minute

#### Scenario: Old facts are refreshed on upgrade and config import

- **WHEN** the app upgrades to this version, or a personal config is imported, and stored reading facts still use another speed
- **THEN** those facts' engagement values MUST be recomputed from stored dwell and word count at 500 characters per minute
- **AND** opening the profile MUST NOT be what triggers the recompute

### Requirement: A saved profile replaces raw follow and not-interested extras

When a profile exists, inbox triage MUST use the profile summary. It MUST NOT also attach live follow topics and tags, not-interested links, or vector affinity. Those extras MUST be used only when no profile is stored. Reading-fact titles MUST NOT be listed again once they are already inside the profile summary.

#### Scenario: Profile present does not repeat raw extras

- **WHEN** a profile is already stored and triage runs
- **THEN** the triage prompt MUST NOT add live follow topics, not-interested links, or vector affinity on top of the profile
- **AND** those extras MUST still be available when no profile is stored

### Requirement: 现在读进入阅读习惯

可跳过的文章因 AI 收藏或生成文章播客而变为现在读之后，这一变化 MUST 作为 AI 画像中阅读习惯的一项输入，并在之后的 AI 分流里被使用。MUST NOT 为了这项输入去缩短收藏或标签送给模型的正文。

#### Scenario: 画像读到这次改档

- **WHEN** 一篇可跳过的文章因收藏或文章播客变为现在读
- **AND** 之后生成或更新 AI 画像
- **THEN** 阅读习惯 MUST 包含这次「现在读」
- **AND** 之后的分流 MUST 能使用这份更新后的阅读习惯

### Requirement: 缺端侧模型或云端密钥时自动纠偏运行方式

端侧模型未就绪或云端密钥缺失时，进程 MUST 自动纠偏相关能力的运行方式。设置页 MUST 提示缺什么，MUST NOT 静默保持不可用的选择。

#### Scenario: 缺密钥时提示

- **WHEN** 某能力依赖云端且用户未配置可用密钥
- **THEN** 系统 MUST 纠偏该能力运行方式
- **AND** 设置页 MUST 说明缺少密钥

### Requirement: 重新生成画像时一并生成阅读洞察

用户在我的习惯页重新生成画像时，系统 MUST 在同一条画像任务里生成阅读洞察。阅读洞察 MUST 作为画像子集写入同一份画像数据。关掉 AI 画像后，自动和手动的画像刷新 MUST 一并停止洞察生成。清理画像时，阅读洞察子集 MUST 一起清理。

#### Scenario: 手动重新生成带上洞察

- **WHEN** 用户在我的习惯页触发重新生成
- **THEN** 画像与阅读洞察 MUST 作为同一条任务完成
- **AND** 生成后的洞察 MUST 作为画像子集可读

#### Scenario: 关掉画像后不再生成洞察

- **WHEN** AI 画像能力被关掉
- **THEN** 系统 MUST NOT 再生成阅读洞察

#### Scenario: 清理画像带走洞察

- **WHEN** 用户清理画像
- **THEN** 阅读洞察子集 MUST 一起被清掉

### Requirement: 习惯页用一组展示关注和排斥倾向

我的习惯页 MUST 把关注主题、关注标签、排斥主题放进单独一组，组标签 MUST 是「关注和排斥倾向」。MUST NOT 再把这三类各自单独成组。这组 MUST NOT 随阅读洞察周期筛选变化。披露 MUST 做成主题标签关系图，并按这三类分开写清。不感兴趣样例 MUST 只留在画像库里读写，习惯页 MUST NOT 列出。关联业务 MUST 继续读取画像里的数据。

#### Scenario: 打开习惯页看到关注和排斥倾向一组

- **WHEN** 用户打开已生成画像的我的习惯页，且关注或排斥不为空
- **THEN** MUST 出现组标签「关注和排斥倾向」
- **AND** MUST NOT 再出现关注主题、关注标签、排斥主题、不感兴趣样例这四组独立组标签
- **AND** 这组关系图里 MUST 能按关注主题、关注标签、排斥主题分开看到对应内容
- **AND** MUST NOT 列出不感兴趣样例
