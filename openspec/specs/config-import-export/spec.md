# config-import-export

## Purpose

Personal configuration ZIP/JSON import and export: streaming I/O, additive schema fields, and parity for not-interested metadata and LLM settings.

## Requirements

### Requirement: Streaming personal configuration import and export

The app MUST import and export personal configuration using streaming JSON (and ZIP bundle for podcasts) so that large `image_cache_data` and media payloads do not require holding the full config in heap memory.

#### Scenario: Large export completes without OOM

- **WHEN** the user exports configuration with hundreds of favorite articles and cached images
- **THEN** export MUST complete without process death and MUST write valid JSON (parseable `config.json` in ZIP)

#### Scenario: Import progress is monotonic

- **WHEN** import runs through decompress, parse, apply, and convert stages
- **THEN** displayed progress percent MUST not decrease between stage updates

#### Scenario: Import and export progress reaches completion

- **WHEN** import or export completes successfully
- **THEN** the progress UI MUST show **100%** with the finish-stage label before the dialog dismisses
- **AND** progress during work MUST not be capped below 100% by UI or reporter clamps
- **AND** import MUST NOT report 100% until database conversion and old-data cleanup have finished

### Requirement: Import runs the same store conversion as cold-start upgrade

After personal configuration bytes are written, import MUST run `VersionAwareMigrationEngine.runAfterConfigImport` (the same steps as the upgrade page: inspect, execute, validate, cleanup, gc). Import MUST NOT implement a second conversion pipeline. The import progress dialog MUST show a `CONVERT` / 「转换数据库」 stage; the upgrade `DatabaseUpgradeScreen` MUST NOT appear. `CONFIG_VERSION` MUST remain `1`.

#### Scenario: Legacy config imported into an already-upgraded app

- **WHEN** the user imports a package exported from an older app into a device whose migration ledger is already terminal
- **THEN** the engine MUST re-inspect all current steps (ignoring completed watermarks)
- **AND** steps whose inspect reports work MUST execute, validate, cleanup old sources, and GC
- **AND** import MUST fail if conversion fails
- **AND** progress 100% / 「完成导入」 MUST occur only after cleanup

#### Scenario: Import conversion uses the import dialog

- **WHEN** conversion is running after apply
- **THEN** the existing import progress dialog MUST show the convert stage
- **AND** `DatabaseUpgradeScreen` MUST stay hidden

Export MUST include `volc_engine_api_key` only when the user has explicitly saved a custom key (`getApiKeyForConfigExport`); MUST NOT export the built-in `BuildConfig` fallback when no key is stored.

Import MUST skip `setApiKey` when the imported Volc key equals the stored key, or when no key is stored and the imported value equals the effective built-in default.

#### Scenario: Round-trip without changing Volc key

- **WHEN** the user exports and re-imports configuration without editing the Volc API key field
- **THEN** the Volc API key history list MUST not gain a new entry

### Requirement: Not-interested image cache survives import

When `image_cache_data` is imported, URLs for not-interested feed snapshot covers MUST remain in `ImageCacheDataStore` after import cleanup.

#### Scenario: NI cover cache after import

- **WHEN** the export includes `not_interested_feed_snapshots` with cover URLs and matching `image_cache_data` entries
- **THEN** after import the not-interested list MUST display covers from cache or snapshot URLs (not blank placeholders)

#### Scenario: NI snapshot export recovery

- **WHEN** not-interested links exist but snapshots are only recoverable from side caches
- **THEN** export MUST attempt recovery via `recoverNotInterestedFeedItemsForPreVectorization` (without link-only fallback) before omitting `not_interested_feed_snapshots`

New export fields MUST be additive optional keys; `CONFIG_VERSION` MUST remain `1` unless explicitly bumped by a separate release decision.

#### Scenario: Legacy package without NI snapshots

- **WHEN** the user imports a package that has `not_interested` links but no `not_interested_feed_snapshots`
- **THEN** import MUST succeed and MUST backfill snapshots from feed/side caches where possible

### Requirement: Not-interested feed item snapshots round-trip

Export MUST include `not_interested_feed_snapshots` (link → `FeedItem`) for not-interested links when non-placeholder items exist in NI snapshot store or feed cache.

#### Scenario: NI list after import

- **WHEN** the user exports with not-interested entries that have titles, pub dates, and cover URLs
- **THEN** after import on a device without those items in live feed cache, the not-interested settings list MUST show the same title, date, and cover (not link-only 1970 placeholders)

### Requirement: LLM settings include foreground pre-vectorization switch

`llm_settings` MUST include `prevec_foreground_allowed` (boolean) for export and MUST restore it on import.

#### Scenario: Prevec foreground switch round-trip

- **WHEN** the user enables 「前台继续预向量化」 and exports configuration
- **THEN** import on another install MUST restore the switch to enabled

### Requirement: AI profile refresh settings export

Personal configuration export/import MUST include `ai_profile_refresh_settings` with stable keys `debounce_tier` and `daily_cap_tier` (enum names). Daily auto-increment counter MUST NOT be exported.

#### Scenario: Profile refresh settings round-trip

- **WHEN** the user changes debounce or daily cap on 我的习惯 and exports configuration
- **THEN** import on another install MUST restore the same debounce and cap tiers

### Requirement: Post-import feed cover refresh

After a successful configuration import that includes image cache data, the app MUST refresh feed cover coordination state so imported pixels display without requiring redundant network downloads.

#### Scenario: Import completes with image_cache_data

- **WHEN** configuration import finishes successfully and includes `image_cache_data` entries used by visible feed cards
- **THEN** the app MUST notify feed cover coordination to bump load generations for affected URLs
- **AND** feed cards MUST display imported covers without requiring a full manual app restart

### Requirement: Liquid glass switch import and export

Personal configuration export MUST include `liquid_glass_enabled` (boolean) from `LiquidGlassSettingsDataStore`. Import MUST restore it via `?.let { setLiquidGlassEnabled(it) }` (范式 A: nullable field + let-writeback). `CONFIG_VERSION` MUST remain `1`. Cross-API import semantics: when a package exported from an API 33+ device (switch=true) is imported on an API 31-32 device, the DataStore value MUST be respected (true) but rendering MUST use Solution B (API<33 dispatch), with no visual or runtime impact.

#### Scenario: Round-trip liquid glass switch

- **WHEN** the user enables the liquid glass switch on an API 33+ device and exports configuration
- **THEN** import on another API 33+ install MUST restore the switch to enabled
- **AND** `LocalLiquidGlassEnabled.current` MUST initialize to `true` on next launch

#### Scenario: Legacy package without liquid glass field

- **WHEN** the user imports a package that lacks `liquid_glass_enabled` (exported before this change)
- **THEN** import MUST succeed and MUST NOT overwrite the device's current `LiquidGlassSettingsDataStore` value
- **AND** the `liquidGlassEnabled` field MUST deserialize to `null` (Gson) and `?.let` MUST NOT execute

#### Scenario: Cross-API import with switch true on API 31-32

- **WHEN** a package with `liquid_glass_enabled=true` (exported from API 33+) is imported on an API 31-32 device
- **THEN** `LiquidGlassSettingsDataStore.liquidGlassEnabled` MUST be set to `true`
- **AND** rendering MUST still use Solution B (Haze frosted glass) because API<33 dispatches to Solution B regardless
- **AND** no crash or AGSL `RuntimeShader` invocation MUST occur on API < 33
- **AND** if the device later upgrades to API 33+, the switch MUST automatically become visible and effective

### Requirement: Per-capability cloud DeepSeek model in export

`ExportedLlmSettings` MUST include optional `capability_cloud_models: Map<String, String>? = null` mapping capability key to `deepseek-v4-pro` or `deepseek-v4-flash`. Import MUST use `?.let` write-back. **`CONFIG_VERSION` MUST remain 1**.

#### Scenario: Export includes cloud models

- **WHEN** user exports personal configuration with per-capability cloud models set
- **THEN** JSON MUST include `capability_cloud_models` map
- **AND** `version` field MUST remain 1

#### Scenario: Legacy import without cloud models

- **WHEN** user imports configuration without `capability_cloud_models`
- **THEN** import MUST succeed
- **AND** existing cloud model settings MUST NOT be cleared

#### Scenario: Invalid model id on import

- **WHEN** import contains unknown model id for a capability
- **THEN** system MUST coerce to valid Flash or Pro or fall back to default mapping for that capability

### Requirement: HDR 显示开关字段导入导出

`ExportedConfig` SHALL 新增可空字段 `@SerializedName("hdr_display_enabled") val hdrDisplayEnabled: Boolean? = null`。导出时 SHALL 收集 `HdrDisplaySettingsDataStore.hdrDisplayEnabled.first()` 写入该字段；导入时 SHALL `config.hdrDisplayEnabled?.let { hdrDisplaySettingsDataStore?.setHdrDisplayEnabled(it) }` 写回。所有透传 `liquidGlassSettingsDataStore` 的函数签名 SHALL 同步透传 `hdrDisplaySettingsDataStore: HdrDisplaySettingsDataStore? = null`。`CONFIG_VERSION` 保持不变（可空字段无需 bump）。

#### Scenario: 导出含 HDR 开关值

- **WHEN** 用户导出配置且 HDR 开关为开启
- **THEN** 导出 JSON SHALL 含 `hdr_display_enabled: true`

#### Scenario: 导入写回 HDR 开关值

- **WHEN** 用户导入含 `hdr_display_enabled: false` 的配置
- **THEN** `HdrDisplaySettingsDataStore` SHALL 写入 `false`

#### Scenario: 导入缺字段保持现有值

- **WHEN** 用户导入不含 `hdr_display_enabled` 的旧配置
- **THEN** `HdrDisplaySettingsDataStore` SHALL 保持现有值不变（`?.let` 不触发）

### Requirement: Import strips NPU and Main Lite fields

个人配置导入 MUST 丢掉 NPU 档位、Embedding NPU 模式、Main Lite 路径/variant 等字段，MUST NOT 导入后再以旧 NPU/Lite 运行。导入后端侧 MUST 只可能指向 Main + CPU/OpenCL/自动（无 NPU）。

#### Scenario: Legacy export with MAIN_LITE

- **WHEN** 导入含 `MAIN_LITE` 或 main_lite 路径的配置
- **THEN** 系统 MUST 丢弃这些字段
- **AND** variant MUST 视为 MAIN（若 Main 未部署则端侧不可用）

#### Scenario: Legacy export with NPU tier

- **WHEN** 导入含 NPU forced_level 或 embedding npu 模式
- **THEN** 系统 MUST 丢弃或规范为 CPU（无 OpenCL）或自动/OpenCL（有 OpenCL）
- **AND** MUST NOT 尝试 NPU 加载

### Requirement: Podcast BGM volume round-trips as an optional field

个人配置导出 MUST 包含播客 BGM 百分比。导入字段 MUST 为可选；旧配置缺少该字段时 MUST 保留设备当前值。导入值 MUST 归一到0%～30%，默认值仍为15%。`CONFIG_VERSION` MUST 保持1。

#### Scenario: Export BGM volume
- **WHEN** 用户把播客 BGM 比例设为20%并导出配置
- **THEN** 导出数据 MUST 包含20%的播客 BGM比例

#### Scenario: Import BGM volume
- **WHEN** 用户导入包含10% BGM比例的配置
- **THEN** 播客设置 MUST 更新为10%
- **AND** 正在播放的符合资格播客 MUST 平滑应用该值

#### Scenario: Legacy import without BGM field
- **WHEN** 用户导入14807以前、不含 BGM比例的配置
- **THEN** 导入 MUST 成功
- **AND** 设备当前 BGM比例 MUST 保持不变

#### Scenario: Imported value is out of range
- **WHEN** 导入值低于0%或高于30%
- **THEN** 系统 MUST 将其归一到合法范围

### Requirement: Import/export screen consumes a dedicated ViewModel

`ConfigImportExportScreen` MUST 经 `ConfigImportExportViewModel` 装配导入/导出依赖；Screen MUST NOT 在 Composable 函数体内直接枚举 `AppContainer.*DataStore` 列表。导入/导出任务 MUST 由 ViewModel 经注入的 `appScope` + 前台 Service 持有，不随子页 Composable 销毁而取消。

#### Scenario: Screen does not enumerate AppContainer stores

- **WHEN** `ConfigImportExportScreen` 组合
- **THEN** 导入/导出所需 DataStore/Repository 列表 MUST 由 `ConfigImportExportViewModel` 的 Factory 装配
- **AND** Screen MUST NOT 直接列出 `AppContainer.favoritesDataStore` 等依赖

#### Scenario: Export continues after leaving screen

- **WHEN** 导出进行中用户退出导入导出子页
- **THEN** 导出 MUST 继续
- **AND** 进度 MUST 仍由前台 Service 上报

### Requirement: 导入后自动缓存立即调度

配置导入完成或「自动缓存文章内容」设置变更后，系统 SHALL 立即触发一轮自动缓存调度，不得等待下一个周期窗口。

#### Scenario: 改设置后立即生效

- **WHEN** 用户把自动缓存文章内容改为「始终」或「仅 WLAN」
- **THEN** 系统立即开始一轮符合条件的正文与媒体缓存，无需滑动或进入详情页

### Requirement: Import dispatches on schema version

Import MUST dispatch adapters using the exported schema version. Unknown store ids MUST be skipped and the UI MUST report how many items were skipped. Old zip fixtures MUST keep importing.

#### Scenario: Unknown store id

- **WHEN** a config zip contains a store id the current app does not know
- **THEN** import MUST skip that store
- **AND** the user MUST see a skipped-count message
- **AND** known stores MUST still apply

### Requirement: Configuration export includes heap merge and ignore rules

Personal configuration export and import MUST include inbox-triage user merge rules and ignored surge topic names. Import MUST apply them through the same store conversion engine as cold-start upgrade. Missing keys on an old package MUST mean empty rules, not a failed import.

#### Scenario: Old package without merge keys still imports

- **WHEN** the user imports a 14904 package that has no merge or ignore keys
- **THEN** import MUST succeed
- **AND** merge and ignore rule sets MUST be empty

### Requirement: Configuration export covers all user-portable inbox triage data

Under the existing `inbox_triage` key, export MUST also write the heaps (`heaps`: heap id, title, members with bucket), the home list mode (`home_list_mode`: `ai` or `ordinary`), and the per-link triage labels (`label_by_link`: NOW / LATER / SKIP). These are additive fields; `CONFIG_VERSION` MUST NOT change. Import MUST merge heaps, done links, and labels into local data with local winning on conflicts (an article already in a local heap stays there; a local label stays); a heap with the same id or title merges members, other imported heaps append. Buckets, anomaly alerts, and list mode MUST be overwritten by the package. A missing field MUST leave that local data untouched; in particular, a package that has buckets but no heaps MUST NOT clear local heaps. Run-pending flags and the candidate-set key MUST NOT be exported (derived, recomputed after import). After the import's migration re-check, the home screen MUST reload inbox triage heaps, buckets, rules, and list mode from disk and rewrite the cold-start snapshot, so pre-import in-memory state cannot overwrite the imported data.

#### Scenario: Old package keeps local heaps

- **WHEN** the user imports a package whose `inbox_triage` has buckets but no `heaps`
- **THEN** the local heaps MUST remain

Merge rules MUST round-trip their heap titles (`source_title`, `target_title`); old packages without titles MUST import with empty titles and be titled by the import migration re-check when the heaps are present. Every key of the inbox triage store, and every field inside its JSON keys, MUST be either exported under `inbox_triage` (written on export, read by the import handler, and applied to the store) or registered as not exported with a reason; guard `InboxTriageConfigExportCoverageGuardTest` MUST fail on any unregistered or stale entry. Import MUST have a single path (streaming registry import); a second whole-package writer MUST NOT be reintroduced.

#### Scenario: Heaps, list mode, and labels round-trip

- **WHEN** the user exports on one device and imports on another
- **THEN** the AI-mode heaps, the AI/ordinary list choice, and the per-link triage labels MUST be restored
- **AND** heap members MUST end up in the weighted-day order after the import migration re-check

### Requirement: 新播客的字与声音对齐可随个人配置迁移

此版本之后新生成、并且带有字时间的播客，其字时间 MUST 包含在个人配置的导出中。把该配置导入到另一份安装后，当前段已播报部分变主题色 MUST 仍然按原来的字时间工作。没有字时间的播客导入后 MUST 保持整段高亮。分流关注 MUST 随个人配置导出与导入。

#### Scenario: 导出再导入后进度变色仍对齐

- **WHEN** 用户导出包含一篇带字时间的新播客的个人配置
- **AND** 在另一份安装中导入该配置并播放这篇播客
- **THEN** 已播报部分的主题色边界 MUST 仍与音频位置一致

#### Scenario: 分流关注随配置走

- **WHEN** 用户导出包含分流关注的个人配置并在另一份安装导入
- **THEN** 导入后的分流关注 MUST 与导出时相同
- **AND** 关注主题页的主题 MUST 只来自配置里的关注主题

### Requirement: 火山私人字段整套导入导出

个人配置导出 MUST 在用户已保存时包含火山 API Key、应用编号、访问密钥和实例号这一整套。MUST NOT 导出未保存时的内置回退。导入 MUST 按这一整套写回。只改动其中一部分再导入时，历史规则 MUST 与设置页保存同一套的规则一致。

#### Scenario: 已保存的一整套被导出

- **WHEN** 用户已经保存火山 API Key、应用编号、访问密钥和实例号
- **THEN** 导出的个人配置 MUST 包含这四个值

#### Scenario: 未保存不导出内置值

- **WHEN** 用户没有保存这些私人字段
- **THEN** 导出 MUST NOT 写入一份内置默认值

### Requirement: 使用时长随配置导入导出

个人配置导出 MUST 带上累计使用时长。导入文件里有时长时，MUST 与本机已有时长叠加。导入文件里没有时长时，MUST 保留本机时长。

#### Scenario: 导入有时长则叠加

- **WHEN** 用户导入一份带使用时长的配置，且本机已有时长
- **THEN** 导入后的使用时长 MUST 等于本机原时长加上文件里的时长

#### Scenario: 导入无时长则保留本机

- **WHEN** 用户导入一份没有使用时长字段的旧配置
- **THEN** 本机使用时长 MUST 保持不变

### Requirement: 不感兴趣独立向量库随配置导入导出

个人配置导出 MUST 带上不感兴趣独立向量库的全部条目，字段与主库收藏向量分开。导入 MUST 把这些条目写回不感兴趣向量库，MUST NOT 写入主向量库。旧包没有该字段时 MUST 保留本机不感兴趣向量库。`CONFIG_VERSION` MUST 保持 1。

#### Scenario: 导出含不感兴趣向量

- **WHEN** 本机不感兴趣向量库里已有向量并导出个人配置
- **THEN** 导出文件 MUST 包含 `not_interested_vector_store_entries`

#### Scenario: 导入写回不感兴趣库

- **WHEN** 用户导入一份带不感兴趣向量条目的配置
- **THEN** 这些向量 MUST 出现在不感兴趣向量库
- **AND** MUST NOT 仅因为这次导入被写进主向量库

#### Scenario: 旧包不覆盖本机不感兴趣向量

- **WHEN** 用户导入一份没有不感兴趣向量字段的旧配置
- **THEN** 本机不感兴趣向量库 MUST 保持不变

### Requirement: 阅读洞察子集随画像同一份数据导入导出

个人配置导出 MUST 带上阅读洞察子集，作为画像数据的一部分。导入 MUST 把洞察子集写回同一份画像数据。旧包没有洞察子集时 MUST 保留本机已有洞察子集。`CONFIG_VERSION` MUST 保持 1。

#### Scenario: 导出含阅读洞察子集

- **WHEN** 本机已有阅读洞察并导出个人配置
- **THEN** 导出文件 MUST 包含阅读洞察子集

#### Scenario: 导入写回画像

- **WHEN** 用户导入一份带阅读洞察子集的配置
- **THEN** 习惯页和书房摘要 MUST 能读到导入后的洞察

#### Scenario: 旧包不覆盖本机洞察

- **WHEN** 用户导入一份没有阅读洞察子集的旧配置
- **THEN** 本机阅读洞察子集 MUST 保持不变
