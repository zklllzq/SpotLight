## Why

LightSpot 当前把任意版本升级当成同一套固定迁移，进度与实际数据量无关，失败后还可能提前推进版本；同时首页先创建再叠升级弹窗，造成采样不稳定和列表卡顿。播客播放状态也存在同类“多处状态、无统一事实源”问题，导致卡片、全页面、字幕跳转和切歌后进度停在最左侧；端侧系统 TTS 播客还缺少按类型区分的原创片头和播放期背景音乐。

1.4.8.07 需要一次性建立可持续的版本差异账本、真实升级进度和冷启动放行机制，并把播客播放状态与动态音频收敛到后台播放会话，避免继续叠加局部补丁。

Phase 4 用户已选择彻底重写迁移内核与播客播放内核；最终构建不得保留新旧双编排。可复用范围仅限已经验证的纯数据转换算法和统一视觉组件。

## What Changes

- 新增版本感知迁移注册表：每个版本显式声明受影响存储、格式版本、字段/文件增减、数据探针、工作量、依赖、提交、校验和清理。
- 删除旧 `UpgradeMigrationManager` 固定编排、AppContainer隐式迁移和Worker旧调度状态机，由新迁移引擎一次性接管全部入口。
- 相邻、跨版本和跨多个版本升级只执行版本窗口内且当前数据确实需要的步骤；完全相同的存储不得整库刷新。
- 14807 建立历史兼容基线，收编旧 Room、DataStore、JSON/分片、向量 SQLite、DCS sidecar、MNN 目录和后台 MigrationWorker；失败不推进全局版本。
- 升级计划、执行、校验、清理和版本提交全部纳入从 0% 到 100% 的单调真实进度；首次可恢复失败、以及旧写入者确认安全停止后的停滞各自动重试一次，永久失败、存储不足和写入者状态不确定时不自动重试并提供对应恢复动作。
- 移除首页上的数据库升级居中 Dialog。每次冷启动使用连续的 LightSpot 品牌启动体验；有迁移时在应用启动页显示阶段、数量和实时进度，全部登记工作完成后才创建首页。
- 修复播客播放状态：Controller 同步当前位置与真实时长；播放、暂停、字幕 seek、手动/自动切歌、通知栏/锁屏控制和记忆恢复使用同一契约。
- 删除旧 Controller 内的position轮询、自动续播、切歌和记忆写入状态机，由 Service内新播放引擎唯一管理。
- 仅当前播放或暂停的播客卡片及全页面订阅实时进度；非当前卡片不显示记忆位置，且不得增加整张列表的重组负载。
- 进度记忆继续受现有开关控制：开启时恢复/保存各播客位置，关闭时新播放与切歌从 0 开始且不写记忆。
- 14807+ 新生成且明确标记为端侧系统 TTS 的 ARTICLE / DAILY / TOPIC 播客使用三套原创分类片头；片头不可关闭，旧播客不重编码。
- 新增播放期动态 BGM：仅上述新播客按类型循环播放；片头结束后进入，seek/暂停/切歌与主音频同步；BGM保持正常速度并由同一后台播放体系管理。
- 个性化设置新增统一卡片与 UnifiedSlider：BGM 比例 0%～30%，默认15%；人声增益100%，不自动 ducking；拖动实时预览，松手持久化并平滑更新正在播放的 BGM。
- 本机生成三类原创片头和 BGM 初版，记录来源与资产版本，保留未来替换专业授权资产的映射；严禁复制第三方节目旋律或音频。
- 配置导入导出新增可选 BGM 比例字段；旧配置缺字段不得覆盖本机现值。
- 修复改前代码健康债：三条过时源码守卫，以及 `lintDebug` 的18个错误、78个警告和6个提示；不得用 lint baseline、全局禁用或恢复已删除NPU路径掩盖问题。
- 版本更新为 `1.4.8.07` / `14807`，同步完整刷新 README 与 UPGRADE。数据库升级、品牌启动页、播放进度、分类片头和动态 BGM 全部通过才允许交付该版本。

## Capabilities

### New Capabilities

- `version-aware-data-migration`: 版本差异账本、任务选择、真实工作量、失败恢复、校验、清理与版本提交。
- `cold-start-brand-shell`: 连续品牌冷启动界面、迁移进度/失败状态展示及首页放行。
- `podcast-playback-state`: 播放位置、时长、字幕 seek、记忆进度和所有切歌/系统控制入口的一致状态契约。
- `podcast-dynamic-audio`: 14807+ 端侧系统 TTS 播客的分类 BGM、实时音量、后台播放同步与原创资产质量。

### Modified Capabilities

- `podcast-audio-encoding`: 端侧系统 TTS 新播客按 ARTICLE / DAILY / TOPIC 使用不同原创片头，并记录可判定的音频来源/资产版本。
- `config-import-export`: 播客 BGM 百分比作为可选字段导入导出，保持旧包兼容。
- `display-copy-system`: DCS sidecar 仅在 formatter/schema 变化且数据探针命中时进入版本感知升级；升级承载从 Dialog 改为冷启动品牌页。

## Impact

- 启动与迁移：`LightSpotApp.kt`、`MainActivity.kt`、`AppContainer.kt`、`UpgradeMigrationManager.kt`，以及新 `core/migration/` 和 `ui/startup/` 模块。
- 存储：Feed/Room/sidecar、两份向量 SQLite、Podcast DataStore、OnDevice LLM DataStore、InferenceHistory、旧缓存目录和三个 MigrationWorker。
- 播放：`PodcastPlaybackService`、`PodcastPlaybackController`、MainActivity 播放编排、播客卡片、全页面、字幕与队列切换。
- 音频：`PodcastIntroBed`、PodcastService、原创 raw 资产、BGM 播放层、响度/峰值与循环验证。
- 设置与备份：`PodcastSettingsDataStore`、`PodcastPersonalizationScreen`、business 设置卡、`ConfigExportImport`。
- 测试：版本窗口/失败注入/无差异不写/进度数学/冷启动门闩、播放状态隔离、字幕/切歌/记忆、动态 BGM 生命周期、资产与配置兼容。
- 不新增联网下载，不上传项目或音频；所有音频资产在本机生成。

## 项目记忆合规

- 遵守 mem-211：DCS formatter/schema 真变化时必须在升级期间完成后再进首页；新安装不扫空库。
- 遵守 mem-212 / mem-214：sidecar 清理跟随 raw 生命周期；标题表只合并、不整表替换。
- 遵守 mem-076：不以关闭 Backdrop、UnifiedSlider 动画、按压形变或降视觉换启动/列表性能。
- 遵守 mem-035 / mem-189：实时播客 position 隔离到当前条目，不让整张列表订阅高频状态；不分叉列表滚动体系。
- 遵守 mem-058：冷启动与失败文案使用 DisplayText 等统一展示入口。
- 遵守 mem-010：动态音频负载不得通过缩短播客素材或脚本规避。
- 遵守 mem-083：README/UPGRADE 覆盖数据库、启动、播放进度、片头、BGM、设置与验收全部主题。
- 遵守 mem-151：后续 Kotlin 构建和测试串行执行。
- 遵守 mem-182：新增回归守卫对应本 change 的规格或后续 memory 条目。
- 遵守 mem-042：实现期只向前修复，不擅自 restore/reset/对齐 HEAD。
