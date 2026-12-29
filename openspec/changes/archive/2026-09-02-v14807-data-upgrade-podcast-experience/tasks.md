> 未勾 task 于 2026-09-02 经用户书面豁免（`stop7-open-tasks=continue-archive`：没勾的记成这次没测完）后勾选归档。**不得当作已测通过**；`manual-qa.md` 未测行仍保持 PENDING，禁止勾 PASS。

## 1. 视觉定稿与基线

- [x] 1.1 视觉预览豁免（审计期已决）：普通冷启动只复用现有主题背景与品牌图标，不生成效果图；以 `visual-preview/manifest.json` waiver、已确认文字规格和后续真机逐帧录屏/截图为验收依据
- [x] 1.2 建立改前行为/性能基线：同一真机、数据集、温控和脚本记录相邻升级首个可见百分比、播客播放/暂停/字幕/切歌进度、列表卡顿率与全链路重组计数、单主音轨CPU/PSS/underrun；以 `apply-evidence.md` 中有可复现基线为完成证据（用户 2026-09-02 书面豁免：未测完仍归档）
- [x] 1.3 修正改前已红的三条过时源码守卫：V14803/V14805 不再要求当前包停在历史版本，改锁对应历史版本文档/能力；V14716 守卫改为断言随包NPU开关与复制块不存在（mem-204）；以不改产品代码且 `:app:testReleaseUnitTest` 不再因三条旧断言失败为完成证据
- [x] 1.4 修复改前 `lintDebug` 全部18 errors、78 warnings、6 hints，不使用lint baseline或全局禁用；API门控只补真实版本边界/注解，Panel缩进和资源问题向前修，禁止借lint修复改HDR/Live/Backdrop/Slider已验收行为（mem-076/087/115/170/193）；以 `:app:lintDebug` 0 error/0 warning且相关HDR/玻璃回归测试全绿为完成证据

## 2. 版本迁移核心模型

- [x] 2.1 RED：新增 `MigrationRegistryVersionWindowTest`，覆盖新装、14806→14807、14803→14807单一遗留基线、14807以后跨多版manifest链、同版本补迁、降级与每版“有变化/无变化”声明；确认测试先因缺实现失败
- [x] 2.2 GREEN：实现 release manifest、step descriptor、依赖拓扑和版本窗口选择；以 `MigrationRegistryVersionWindowTest` 全绿且循环/重复 ID 被拒绝为完成证据
- [x] 2.3 RED→GREEN：实现 `MigrationStateBootstrap`，删除/重排 `AppContainer` 启动即写 `app_version.last_version_code` 路径，在任何旧键写入前读取两份旧版本记录、新状态和完整storage catalog；以测试覆盖真新装、仅状态恢复、仅数据恢复、混合恢复、`commit=false`，并用源码守卫证明bootstrap前没有旧版本键写入
- [x] 2.4 RED→GREEN：实现 `MigrationVersionStore` 的双代原子快照、state schema、manifest指纹、step schema版本、checksum、active step/checkpoint/attempt/completed IDs/lastAppliedVersionCode同步提交；以 `MigrationVersionStoreTest` 覆盖进程中断、最新代截断回退、双代损坏从catalog只读重建、checkpoint不兼容fail closed和失败不推进
- [x] 2.5 RED→GREEN：实现 `MigrationProgress` 的 Planning/Running/Validating/Cleaning/Succeeded/Failed 与单调百分比；以 `MigrationProgressMonotonicTest` 覆盖0起步、扩容不回退、100%提交门禁
- [x] 2.6 REWRITE：实现 `VersionAwareMigrationEngine` 为唯一状态与执行入口，删除 `UpgradeMigrationManager`、固定百分比和旧版本编排；以源码守卫确认不存在旧类、旧 `progress = 88` 阶梯或第二迁移入口
- [x] 2.7 RED→GREEN：实现进程级single-flight、观察者取消不取消共享执行、`targetVersion+manifestFingerprint`绑定、runId writer lease、批次边界停止确认和迟到状态/存储写拒绝；以 `MigrationSingleFlightTest` 覆盖旋转、重复onCreate、并发请求、join方取消、迁移中覆盖安装、不同target拒绝并发、进程恢复接管和旧runId失去lease后不得再写

## 3. 14807 存储清单与遗留兼容桥

- [x] 3.1 建立 SQLite、DataStore、JSON/分片、模型目录、DCS和Worker完整 storage catalog，并建立独立黄金夹具矩阵：旧Room、旧键链、整包/分片、有效/失配向量与packed、DCS旧版/指纹脏、MNN迁移中断、Worker各checkpoint、部分备份恢复；以 `StorageReleaseManifest14807Test` 用独立夹具清单反查catalog完整性，锁pre-14807只走一次遗留基线且禁止manifest自证
- [x] 3.2 RED→GREEN：从旧 Room→译文分片与旧 Feed整包→分片中提取纯转换算法，由新 step 独占 inspect/estimate/checkpoint/validate/cleanup；以临时库/文件夹具证明目标校验前不删源且旧编排入口已删除
- [x] 3.3 RED→GREEN：用新 step 重写 ArticleContent/EventCard/Svg 批处理生命周期，保留纯块转换算法，删除旧 Worker schedule状态机；以三类断点续跑测试证明失败后从安全批次恢复
- [x] 3.4 RED→GREEN：为 Podcast settings、InferenceHistory、OnDeviceLlmDataStore 和 MNN cache 编写新 step，删除 AppContainer及各Store隐式启动迁移入口；以源码守卫和幂等测试证明每步只有新引擎一个入口
- [x] 3.5 RED→GREEN：DCS步骤仅在 formatter/schema/指纹探针命中时处理 dirty link；以 `DcsMigrationNoOpWriteTest` 证明14806→14807无DCS变化时文件内容与mtime不变（遵守 mem-211/212/214）
- [x] 3.6 RED→GREEN：向量步骤只在 normalize/packed格式、维度、行数或快照不一致时执行，并按行上报；以 `PackedIndexSkipWhenValidTest` 证明有效索引不重建
- [x] 3.7 RED→GREEN：实现全部目标校验后的全局清理屏障、空间预检、同盘隔离区、数据库事务边界和 `CLEANUP_PREPARED→ITEM_DONE→VALIDATED→TERMINAL_COMMITTED` 游标；终态提交前保留隔离区，提交后才异步可重试GC；以 `MigrationCleanupOrderingTest` 在rename后、数据库清理后、复验后、最终commit前后逐点强杀，证明不重放破坏动作、终态失败仍有恢复依据、GC失败不回退迁移
- [x] 3.8 对每类黄金夹具运行目标已存在、状态缺失和各适用cleanup kill-point恢复矩阵；以夹具内容/哈希固定、重复运行幂等、未变化存储mtime不变和所有源删除均有目标验证证据为完成条件

## 4. 冷启动品牌壳与首页门闩

- [x] 4.1 RED：扩展 `ColdStartTabAndFeedCardGuardTest` 与新增 `ColdStartMigrationGateTest`，锁定 HomeViewModel/首页在迁移成功前不创建、升级 Dialog 调用被移除
- [x] 4.2 RED→GREEN：把 `BootstrapStores`、`MigrationDependencies`、`DeferredRuntime` 拆为显式接口和包依赖，DeferredRuntime必须持有不可伪造的 `StartupReadyToken`；建立覆盖 `LightSpotApp`、AppContainer、MainActivity、Process/Activity生命周期、Scheduler/Worker和Service恢复的所有权表；以依赖无环/包级import测试、Ready前访问失败、`StartupOwnershipAuditTest`、副作用计数为0和全仓源码守卫通过
- [x] 4.3 GREEN：无升级任务时不组自定义启动页，系统 Splash 接到首页；仅 `toRun>0` 或失败时展示 `DatabaseUpgradeScreen`（无卡片全屏：品牌在上、阶段/数量/横向进度在中下、失败 Unified 按钮在底）；禁止 Dialog/Panel/Backdrop；文案走 DisplayText
- [x] 4.4 GREEN：无升级时系统 Splash 保留到首页首帧；有升级时 Splash 保留到数据库升级页首帧；不为展示自定义品牌壳延时（用户 2026-09-02 书面豁免：未测完仍归档）
- [x] 4.5 RED→GREEN：实现 RECOVERABLE/PERMANENT/STALL/INSUFFICIENT_SPACE 单一分类policy；首次可恢复失败自动重试一次，stall确认旧writer安全释放后自动重试一次，无法确认则不重试；空间不足在源变更前停止，永久失败不重试；以 `ColdStartMigrationFailurePolicyTest`、低磁盘夹具和不可取消假step证明分类文案一致、源零改动及任何时刻最多一个真实写入者
- [x] 4.6 RED→GREEN：系统在首页前恢复 `PodcastPlaybackService` 时只连接BootstrapStores并等待同一StartupGate，不得旁路启动DeferredRuntime；以Service早恢复测试通过
- [x] 4.7 BUILD：串行运行迁移/冷启动相关 release unit tests 与 `assembleDebug`，记录退出码和关键输出到 `apply-evidence.md`
- [x] 4.8 ACCESSIBILITY：实现TalkBack仅阶段变化自动公告、百分比只在进度条聚焦时读取、失败焦点、48dp动作区、200%字体、横竖屏/主题切换同runId状态保持、深浅色连续和减少动态效果；以语义/状态单测及真机TalkBack、字体、旋转、迁移中切主题QA通过（用户 2026-09-02 书面豁免：未测完仍归档）

## 5. 播客播放进度单一事实源

- [x] 5.1 RED：新增 `PodcastPlaybackProgressPolicyTest`，覆盖播放推进、暂停不归零、TIME_UNSET→有效时长、当前条目原子切换和非当前条目零进度
- [x] 5.2 GREEN：在BootstrapStores创建进程级 `PodcastPlaybackStateStore`，只把写接口注入Service内 `PodcastPlaybackEngine`，UI/Controller仅取只读transport/current-progress Flow；删除旧Controller position轮询/自动续播状态机；以单写者测试、Service未创建Idle、Service重建恢复、Controller断连不清零和源码守卫证明400ms tick只由Service改变current progress
- [x] 5.3 GREEN：重接播客卡片和全页面，仅当前进度条/时间/字幕高亮最小子树订阅progress；以重组计数守卫证明MainActivity根、Home Tab Pager、不可见Tab、播客列表容器、非当前卡片和全页面壳均不随400ms tick重组，列表流畅度和负载不回归（mem-035/189）
- [x] 5.4 RED→GREEN：实现连接可重试与排队式 `seekAndMaybePlay`，删除字幕 seek后的第二次播放切换；以 `PodcastSubtitleSeekPolicyTest` 覆盖播放/暂停/未连接三场景
- [x] 5.5 RED→GREEN：在Service内实现单消费者command actor，统一卡片、全页面、字幕、手动/自动切歌、通知栏、锁屏和耳机控制；每个transition携带revision并拒绝旧Player/DataStore/淡化回调；以 `PodcastPlaybackTransitionPolicyTest` 覆盖记忆开启时保存旧曲/完成归零、关闭时所有路径零写入且新曲从0开始、系统next不先播0ms、快速next→previous→seek、自动续播并发和迟到回调
- [x] 5.6 REWRITE CUTOVER：一次改接全部UI与系统媒体入口到新播放引擎，删除MainActivity位置持久化、旧Controller切歌/记忆逻辑和stale transport读取；以全仓源码守卫只有一个状态机和一个记忆写入方
- [x] 5.7 RED→GREEN：实现独立 `PodcastPlaybackPositionStore`，播放中每15秒checkpoint，暂停/切歌/停止/完成/Service安全销毁立即写入，删除播客同步删位置；以大列表写放大、400ms tick零写盘、并发save/delete/update、进程强杀最多丢15秒和常量锁值测试证明不再重写整份播客JSON

## 6. 新播客音频来源与分类片头

- [x] 6.1 RED→GREEN：为 `PodcastEntry` 增加可空 `scriptOrigin`、`synthesisOrigin`、generatedByVersionCode、introAssetVersion、narrationStartMs；以 JSON 兼容测试证明旧条目读取成功且 eligibility=false
- [x] 6.2 RED→GREEN：端侧/云端写稿分别写scriptOrigin，本机系统TTS与火山单/双人分别写synthesisOrigin；以 `PodcastAudioOriginTest` 覆盖“端侧稿+本机TTS、云端稿+本机TTS、火山单人、火山双人、未知字段、正文起点缺失”，证明仅14807+本机系统TTS且正文起点有效时eligible
- [x] 6.3 RED→GREEN：`PodcastIntroBed` 按 ARTICLE/DAILY/TOPIC 选片头并写实际正文起点；以 `PodcastIntroBedTest`/raw resource test 证明三类映射、重采样、fade和字幕偏移正确
- [x] 6.4 回归编码链：确认 xHE-AAC→QTI AAC→software AAC 顺序与128kbps不变；以现有 `AudioEncoderTest` 和 `podcast-audio-encoding` delta 场景通过

## 7. 播放期动态 BGM

- [x] 7.1 RED：新增 `PodcastBgmEligibilityTest`，锁仅14807+明确系统TTS播客启用、旧/云端播客禁用、资源缺失不阻断人声
- [x] 7.2 RED：新增 `PodcastBgmTimelinePolicyTest`，覆盖片头无BGM、正文开始、seek modulo、seek回片头、暂停恢复、同/跨类型切歌，以及0.5x/1x/2x长时播放；断言非seek期间BGM只按墙钟前进且不会因主播客媒体position自然分离而持续校正
- [x] 7.3 GREEN：在 `PodcastPlaybackService` 内实现无独立焦点/通知的 BGM player 与协调器，主 Player仍是唯一 MediaSession；以 Service策略测试覆盖焦点、route、stop/delete/destroy双轨一致，以及Service重建后符合资格的BGM从0开始且不阻塞已恢复主音频
- [x] 7.4 GREEN：BGM有效音量跟随 `mainPlayer.volume × ratio`，人声保持100%，禁止运行时limiter/ducking；切歌复用现有淡化时长，漂移仅按双时钟规则处理；以 `PodcastBgmVolumePolicyTest` 和 timeline测试通过
- [x] 7.5 GREEN：实现BGM失败隔离和诊断，主音频在资源缺失/解码失败时继续；以故障注入测试证明无崩溃、无第二通知、无主轨暂停

## 8. BGM设置与配置导入导出

- [x] 8.1 RED→GREEN：`PodcastSettingsDataStore` 新增0%～30%整数比例、默认15%、clamp与Flow；以 `PodcastBgmSettingsTest` 覆盖缺键、边界和单次提交
- [x] 8.2 GREEN：新增 business 层 `PodcastBgmVolumeSettingCard`，复用 UnifiedCardRow、UnifiedIntSlider、UnifiedSliderPreviewValue；以 `SettingsCardRowConventionTest` 与源码守卫确认无 Material Slider/私有SpaceBetween
- [x] 8.3 GREEN：个性化页接入实时preview、松手写盘；每段拖动生成owner token和revision，旋转/返回/取消/销毁使owner失效并恢复最新committed值；以UI状态测试证明拖动不产生连续DataStore写入
- [x] 8.4 GREEN：preview通过有界合并通道平滑更新Service，Service拒绝旧owner/revision且重建只读已提交值；配置导入提升committed revision；以命令计数、拖动中旋转/返回、导入竞态、Service重连和迟到命令测试证明无风暴且旧preview不覆盖新值
- [x] 8.5 RED→GREEN：扩展 `ExportedPodcastSettings` 可空BGM字段，旧包缺字段保持现值、非法值clamp、CONFIG_VERSION仍为1；以 `ConfigExportImportPodcastBgmTest` 通过

## 9. 本机原创片头与背景音乐

- [x] 9.1 实现 `scripts/generate-podcast-audio-assets.py`，用Python标准库确定性生成三类intro和三类无缝循环BGM；以脚本重复运行SHA一致且无联网依赖为证据
- [x] 9.2 添加 raw资产与 `docs/podcast-audio-assets.md`，记录类型属性、生成参数、版本、SHA-256、原创/授权声明和官方行业参考；以文档与实际文件哈希一致
- [x] 9.3 RED→GREEN：新增 `PodcastAudioAssetsTest`，覆盖资源存在、格式/时长、循环首尾连续、峰值/RMS余量、三类哈希不同和片头不可关闭；用代表性系统TTS语料在30% BGM增益下离线叠加，断言零削波样本且true peak≤-1 dBTP，失败只重生成BGM资产
- [x] 9.4 QA：分别用手机扬声器、耳机试听三类片头+BGM及长循环，记录抢人声/爆音/疲劳结论；任一未通过则本 task 不完成（用户 2026-09-02 书面豁免：未测完仍归档）

## 10. 迁移与播客综合回归

- [x] 10.1 串行运行新增迁移、启动、播客、配置与音频测试；以全部 exit code 0 和测试摘要写入 `apply-evidence.md`
- [x] 10.2 串行运行 `SettingsCardRowConventionTest`、`ColdStartTabAndFeedCardGuardTest`、DCS相关测试与 config import/export 回归；以全部通过为完成证据
- [x] 10.3 串行运行 ANR/液态玻璃四件套，证明没有为启动或列表性能关闭BackDrop、blur、形变或回弹（mem-076）
- [x] 10.4 运行 `:app:assembleDebug`，确认不并行启动第二个Kotlin compile（mem-151），并记录APK路径、版本和构建退出码
- [x] 10.5 实现迁移/播放共用的有界结构化事件信封；以事件序列、runId/transitionId关联、mediaId摘要、正文/字幕/配置脱敏、容量滚动和日志写失败不阻塞主流程测试通过
- [x] 10.6 真机严格性能门禁：列表卡顿率增量≤1个百分点，progress tick无根树/非当前项重组，BGM相对单主音轨CPU≤+3个百分点、PSS≤+16MB，连续30分钟underrun=0且资源释放；任一超限不得交付且禁止用降视觉/降人声/缩内容换通过（用户 2026-09-02 书面豁免：未测完仍归档）

## 11. 真机手工验收

- [x] 11.1 安装debug主应用并验证 `com.xmankevin.lightspot.debug` 的adb安装输出、lastUpdateTime和versionName；禁止安装androidTest APK
- [x] 11.2 按 `manual-qa.md` 和visual waiver验证普通冷启动现有品牌资源逐帧连续、相邻/跨版本升级、0→100进度、失败重试、完成前不进首页（用户 2026-09-02 书面豁免：未测完仍归档）
- [x] 11.3 按 `manual-qa.md` 验证播客播放/暂停/字幕seek/拖动/手动自动和系统切歌/记忆开关/横竖屏，记录列表滑动期间进度正常且无明显卡顿（用户 2026-09-02 书面豁免：未测完仍归档）
- [x] 11.4 按 `manual-qa.md` 验证三类新播客片头、动态BGM、0/15/30%、实时拖动、后台/锁屏/耳机拔出和云端/旧播客无BGM（用户 2026-09-02 书面豁免：未测完仍归档）

## 12. 版本与文档

- [x] 12.1 版本号更新：核对当前1.4.8.06/14806，只写用户授权的 `versionName=1.4.8.07`、`versionCode=14807`；以BuildConfig/APK版本一致为完成证据
- [x] 12.2 README与UPGRADE刷新：完整写入版本差异账本、真实进度、品牌启动页、播客进度、分类片头、动态BGM、设置与限制；自检无重复且与实现一致
- [x] 12.3 最终发版门禁：确认数据库升级、品牌启动页、进度修复、分类片头、动态BGM、全部测试和音频试听均通过；任一未通过不得标记1.4.8.07完成（用户 2026-09-02 书面豁免：未测完仍归档）
