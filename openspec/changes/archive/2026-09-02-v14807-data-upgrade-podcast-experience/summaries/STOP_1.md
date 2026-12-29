# STOP_1 — 1.4.8.07 数据升级与播客体验

## 阶段结论

现有问题已经确认不是单一进度条 bug，而是升级任务选择、执行状态、数据清理和首页放行缺少统一事实来源：

- 相邻升级和跨多个版本基本执行同一份固定历史清单。
- DCS 展示副本和 packed 向量索引会因任意版本升级无条件刷新。
- DataStore、SQLite、JSON、目录迁移散落在 `AppContainer`、首次访问和 Worker 中。
- 固定百分比与实际条数无关，快速状态被合并后首帧常从 84%/88% 开始。
- 失败仍可能推进 `last_version_code` 或完成键。
- 升级与首页进树并行，居中 Dialog 在已创建的首页列表上叠加。

建议从 14807 建立统一版本注册表、数据探针、真实工作量、失败恢复、成功后清理和冷启动阻塞壳。运行时不能自动比较两个 APK 的代码差异；未来每个涉及持久化格式的版本必须显式登记迁移步骤。

## 核心约束

1. 新安装不扫空库、不显示升级壳。
2. 相邻升级只执行当前版本窗口内且数据探针命中的步骤。
3. 跨多个版本合并所有中间步骤，按依赖顺序执行。
4. 完全相同的存储不打开后整库重写。
5. 每步完成并校验后才写完成；全部阻塞步骤成功后才推进全局版本。
6. 清理只能发生在目标数据验证成功后，并纳入进度。
7. 升级完成前不进入首页，不启动冲突的 Feed 预热、packed hydrate 或后台 Worker。
8. 不削弱首页正常液态玻璃、按压形变和动效。
9. 冷启动壳用户可见文案走统一 Display Copy 展示组件。
10. 版本号 1.4.8.07 / 14807 已获用户授权；README、UPGRADE 必须同步。

## 图谱与代码调查

- `graphify_bootstrap: exists`：使用现有图谱。
- 查询命中 34 个节点，主体集中在 `UpgradeMigrationManager`，未展开散落迁移。
- `investigator: used`：本机只读调查补齐 Application 初始化、MainActivity 门闩、HomeViewModel Factory、SQLite、DataStore、sidecar 和三个 MigrationWorker。
- 未修改业务代码，未运行构建或测试。

## 主要风险

- 很老版本首次升级可能因全量结构迁移等待较久。
- 旧完成键语义不一致，14807 基线导入处理不当会漏迁或重复迁。
- 源数据清理顺序错误会造成永久丢失。
- 动态进度无法画在静态系统 Splash 上，需要切到 Compose 冷启动壳。
- 若把可安全重建的派生缓存全部设为阻塞，会无必要地延长冷启动。

## 建议产品形态

- 产品形态：Android 原生手机 App。
- 冷启动展示：系统 Splash 负责覆盖计划准备；计划就绪后显示 Compose 冷启动升级壳；完成后放行首页。
- 主方向：统一 `MigrationRegistry + MigrationStep + Orchestrator + VersionStore + ColdStartUpgradeShell`。

## 待决策

用户已决：

1. 升级失败后自动重试一次；仍失败则提供“重试”和“退出”。
2. 所有登记的升级、缓存刷新和清理全部完成后再进入首页。
3. 每次冷启动显示应用自定义启动画面；需要数据库升级时在其中显示实时进度。Android 12+ 强制系统启动画面不能删除，后续须按“不延长、尽快无缝切换”协调。
4. Android 原生手机 App；进入需求漏洞检查。

## 拟写入路径

本阶段不写 proposal、design、spec 或 tasks。预计后续立项时新增/修改的完整路径已列在：

- `openspec/changes/v14807-version-aware-database-migration/explore-notes.md`

## 产出

- `openspec/changes/v14807-data-upgrade-podcast-experience/.req-deliver-state.json`
- `openspec/changes/v14807-data-upgrade-podcast-experience/explore-notes.md`
- `openspec/changes/v14807-data-upgrade-podcast-experience/summaries/STOP_1.md`

## 新增范围后的第二轮探索

用户在需求挑刺修订期间新增播客播放和端侧 TTS 音频需求，原 STOP_1/STOP_2 不再覆盖完整范围，流程退回探索。

### 已定位的播放进度根因

- `PodcastPlaybackController.updateState()` 没有同步 `currentPositionMs`。
- 当前位置轮询只在 `isPlaying` 时运行，seek、暂停、READY 和媒体切换没有统一离散刷新。
- `PodcastScreen` 在当前播客暂停时传入全零 `PodcastListIdlePlaybackState`。
- `LightSpotHomeTabPagerLayers` 的 transport 快照故意排除 position，切歌保存旧曲时可能读取 0/旧值。
- 队列上一首/下一首和自动续播绕过新播客记忆位置。
- duration 未就绪时可能被压成 0，导致滑块分母为 0。

### 端侧 TTS 音频现状

- ARTICLE / DAILY / TOPIC 已有类型模型。
- 端侧系统 TTS 三类共用一个约 4 秒的 `podcast_intro_bed`。
- 当前编码管线是“片头 PCM → TTS 分段 PCM → 流式 M4A”，没有 BGM 混音、循环、自动压低、限幅或响度归一。
- 个性化页已有 `TrackCrossfadeDurationSettingCard`，可作为 UnifiedCard + UnifiedSlider 范本。
- 新设置键、配置导入导出字段和音频资产版本必须登记进 14807 存储差异账本。

### 行业参考

- NPR `Up First`：短、快、每日核心信息。
- NYT `The Daily`：单主题叙事，主题音乐按内容情绪调整编排。
- BBC `Global News Podcast`：多条国际新闻、稳定高频。
- Apple Podcasts 官方建议：约 `-16 dB LKFS ±1 dB`，true peak 不高于 `-1 dBFS`。
- 只参考结构与声音属性；三类片头/BGM必须原创或有明确商业授权，禁止复制第三方旋律和音频。

### 新待决策

1. 非当前播客卡片是否显示自己的记忆进度。
2. BGM 比例是一项全局设置还是三类分别设置。
3. 是否允许把比例调到 0 关闭 BGM。
4. 是否采用“用户比例为上限 + 语音期间自动压低”。
5. 设置是否只影响以后新生成的端侧系统 TTS 播客。
6. BGM 是否贯穿全部正文。
7. 音频资产采用本地原创程序化初版，还是等待已授权专业素材。
8. change 名是否改成覆盖数据库升级与播客体验的综合名称。
9. 是否重新进入需求挑刺。

本轮仍未修改业务代码、音频资产或版本文件。

## 第二轮探索决策

- 非当前卡片不显示记忆进度；开始播放时才根据“进度记忆”开关决定恢复旧位置或从 0 开始。
- 当前播放/暂停条目必须在卡片和全页面显示同一实时进度，暂停不归零。
- 三类 BGM 共用一个比例；0 可关闭 BGM，但片头不可关闭。
- 人声始终按媒体音量 100% 播放；BGM 按设置百分比播放，不额外自动压低。
- BGM 贯穿正文循环，并在播放时动态叠加，不烘焙进播客文件。
- BGM 设置和未来资源替换应实时影响所有历史端侧系统 TTS 播客。
- 新片头只影响以后新生成的端侧系统 TTS 播客。
- 音频资产先在本机原创生成，并保留替换专业授权素材能力。
- 启动体验继续按主流应用的连续品牌启动页观感验收。
- change 重命名为 `v14807-data-upgrade-podcast-experience`。
- 用户确认重新进入完整需求挑刺。

动态 BGM 仍有未决技术行为：播放倍速、主曲淡入淡出、音频焦点、旧播客音频来源识别和双音轨同步必须在下一关关闭。
