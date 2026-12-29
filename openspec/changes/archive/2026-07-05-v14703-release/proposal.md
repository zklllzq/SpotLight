## Why

1.4.7.02 交付后暴露多项体验与稳定性问题：资讯内容页中 diantv 等直链视频站点点击跳浏览器而非内嵌播放；统一面板/弹窗背后遮罩模糊与背板毛玻璃职责混乱且背板毛玻璃在独立窗口内不生效；端侧 LLM 驻留后切前后台界面重刷；预向量化/增强预向量化/不感兴趣整理在后台/锁屏息屏假运行；AI 分流结束后速览批次补算；统一视觉组件（顶栏/输入框/按钮/横屏侧栏）存在不一致；AI 能力管理设置页交互冗余。1.4.7.03 收敛这些回归并统一视觉与面板/弹窗体系。

## What Changes

- **资讯视频适配**：diantv.tmtpost.com 等直链 mp4 站点在资讯内容页中支持内嵌 ExoPlayer 播放（参考 B 站 `BilibiliPlayInfoResolver.enrich` 模式，新增 `DiantvPlayInfoResolver` 实时 enrich 真实 mp4 直链 + token，不缓存）
- **正文链接打开缓存文章**：正文内命中本地缓存文章的链接打开资讯详情页，动效与层级与正常进入资讯一致（经 `ArticleDetailOverlay` 横向 slide）
- **图片全屏过渡 + GIF 圆角**：hero 圆角 clip 动态化（`computeHeroCornerMorphProgress`），GIF 与静态图统一进同一 hero 管线，沿用容器四角插值形变（mem-053）
- **统一面板/弹窗体系收敛**：移除分支面板/弹窗，全部走 `UnifiedPanel`/`UnifiedDialog`；移除背后遮罩模糊（页内 Compose BlurEffect 8dp + 窗口 FLAG_BLUR_BEHIND 64px），遮罩仅暗色 alpha；修复背板毛玻璃不生效（Haze 作用在背板，须解决独立 VRI 内卡死）；统一背板色/透明度/模糊 token；修复内容未撑满时面板拉到 max（设 min height 规范）
- **统一顶栏**：背景板色改为页面背景色（保留毛玻璃）；恢复滚动驱动显隐（内容上划 16dp 后底板柔和淡入，重新激活 `LocalFrostedBackplateAlpha`）；横屏双栏各自滚动各自触发；全盘收归 `UnifiedTopBar`
- **统一输入框**：底板色对齐 `UnifiedButton` scrim（0.62/0.45）与嵌入背板区分；移除 1dp 阴影参考统一底部组件阴影
- **统一按钮 disabled 视觉**：`UnifiedButton` 系列 disabled 时 icon+文字 alpha 0.45 置灰（对齐 `ReadDimAlpha`），不改 shadow 方案（mem-044）
- **横屏左侧边栏底板**：底板改 `primaryContainer` 主题色蓝（#F0F7FF/#141E38）frosted tint，保留毛玻璃
- **端侧 LLM 驻留保活**：减少驻留期切前后台界面重刷重载（跳过 120s resetEngine 误判 + 延长 autoRefresh 间隔 + 驻留期不卸载）
- **后台任务真运行**：修复预向量化/增强预向量化/不感兴趣整理在后台/锁屏息屏假运行；加电池白名单申请 UI；NPU 后端息屏受限记入已知限制（CPU/OpenCL 成立）
- **AI 分流速览批次**：严守 mem-020/021/024；handoff 顺序固化；bump 抑制改 idle detection（分流空闲 + N 秒无新文章才放行速览）；严格完成判定
- **AI 能力管理设置页重构**：每能力=一卡片组（5 行连体 First/Middle/Last：标题+开关/运行方式/端侧后端/端侧模型/云侧模型），组间 `UnifiedSectionLabel`+16dp；DISABLED 切回用 last-value（持久化「上次 choice」）
- **版本号更新**：versionCode 14702→14703，versionName 1.4.7.02→1.4.7.03（用户明示授权）

## Capabilities

### New Capabilities

无新建 capability。所有改动扩展既有 18 个 capability。

### Modified Capabilities

- `article-content-rendering`: A1 diantv 直链视频内嵌播放（新增 `DiantvPlayInfoResolver` + `VideoSource.DiantvEmbed`）；A2 正文链接命中本地缓存文章打开详情页（联合 `ArticleBlockCacheFileStore` 反查 + 走 `ArticleDetailOverlay` 动效）；B 图片全屏 hero 圆角动态化 + GIF 统一管线
- `unified-panel-scroll-fade`: C1 收敛分支面板到 `UnifiedPanel`；C2 移除页内 Compose BlurEffect + 窗口 FLAG_BLUR_BEHIND，背板毛玻璃靠 Haze（解决独立 VRI 卡死）；C3 统一背板色/透明度/模糊 token；C4 修复内容未撑满拉到 max + 设 min height 规范
- `unified-dialog-scroll-fade`: C1 收敛分支弹窗到 `UnifiedDialog`；C2 移除窗口 FLAG_BLUR_BEHIND，背板毛玻璃靠 Haze（解决独立 VRI 卡死）；C3 统一 token
- `liquid-glass-rendering`: C2 模糊重新分层（mem-040 红线：禁自研 AGSL，Haze 卡死须 Phase 5 解决）；D1 顶栏背板色=页面背景色；D4 横屏侧栏底板 `primaryContainer` frosted tint
- `unified-topbar-frosted-glass`: D1 恢复滚动驱动显隐（16dp 阈值，重新激活 `LocalFrostedBackplateAlpha` 为动画值）；横屏双栏各自滚动各自触发；全盘收归 `UnifiedTopBar`（清理 `FrostedLShapeChrome`/`UnifiedNavigationRail` 死代码）
- `ui-component-layering`: D2 `UnifiedTextField` 底板色对齐 `UnifiedButton` scrim + 移除 1dp 阴影；D3 `UnifiedButton` 系列 disabled alpha 0.45 置灰（禁换 shadow，mem-044）
- `on-device-mnn-inference`: E1 端侧 LLM 驻留保活（切前后台不重刷：跳过 120s resetEngine 误判 + 延长 autoRefresh 间隔 + 驻留期不卸载）
- `pre-vectorization-runtime`: E2 后台任务真运行（锁屏息屏切 RUNNING_FULL + FGS+WakeLock + stall 闭环 + 不感兴趣整理剥离 pause + 电池白名单申请 UI + NPU 后端已知限制）
- `ai-task-orchestration`: F AI 分流速览批次修复（handoff 顺序固化 + 严守 mem-020/021/024 + bump 抑制改 idle detection + 严格完成判定）
- `ai-profile-settings`: G AI 能力管理设置页重构（每能力=5 行连体卡片组 + 开关映射 DISABLED↔last-value + `UnifiedMenuSettingRow` + 组间 `UnifiedSectionLabel`+16dp）

## Impact

- **代码**：`util/video/`（新建 `DiantvPlayInfoResolver` + `VideoSource.DiantvEmbed`）、`data/parser/ArticleContentParser.kt`、`ui/article/`（VideoBlockView/ArticleBodyImage/ArticleFullscreenGalleryHero）、`ui/components/UnifiedPanel.kt`、`ui/unified/UnifiedDialog.kt`、`ui/unified/UnifiedGlassSurface.kt`、`ui/unified/FrostedChrome.kt`、`ui/unified/UnifiedTopBar.kt`、`ui/unified/TopBarFrostedBackdrop.kt`、`ui/unified/UnifiedTextField.kt`、`ui/unified/UnifiedButton.kt`、`ui/unified/AdaptiveScaffold.kt`、`data/llm/residency/OnDeviceModelResidencyController.kt`、`data/llm/OnDeviceTaskQueue.kt`、`data/llm/prevec/`、`data/llm/orchestration/AiInsightBatchScheduler.kt`、`ui/screens/AiCapabilitySettingsScreen.kt`、`ui/screens/LlmSettingsViewModel.kt`、`ui/screens/HomeViewModel.kt`、`MainActivity.kt`、`LightSpotApp.kt`、`app/build.gradle.kts`（version bump）
- **依赖**：无新增第三方依赖（Haze 沿用 2.0；不引入 `haze-liquidglass` 自研 AGSL，mem-040）
- **APIs**：无公开 API 变化
- **系统**：FGS + WakeLock + 电池白名单（E2）；窗口 FLAG_BLUR_BEHIND 移除（C2）

## 项目记忆合规

**触达禁区与用户强调（mem-001..054）**：

- **mem-040**（liquid-glass-c3-deferred）：阶段 C2/D1/D4 沿用 Haze 2.0 方案 B，**禁自研 AGSL**；Haze 在独立 VRI 卡死须 Phase 5 解决（用户已确认 Haze 能生效但卡死）
- **mem-044**（unified-circle-shadow-octagon）：阶段 D3 改按钮置灰仅改 alpha，**禁换 shadow 方案**
- **mem-049**（unified-menu-systemic-only）：阶段 G 改菜单锚点须用 `UnifiedMenuSettingRow` 标准管线，**禁按 Screen 分叉**
- **mem-051**（unified-overlay-glass-single-pipeline）：阶段 C 所有 blur/透明度改动集中在 `UnifiedGlassSurface`/`FrostedChrome`，**禁 Screen 局部 patch**
- **mem-053**（article-fullscreen-gallery-hero）：阶段 B hero 须容器四角插值形变（`computeHeroDisplayRect`+圆角 morph），**禁 graphicsLayer scale/pivot 替代**
- **mem-054**（article-fullscreen-photo-zoom）：阶段 B 保留 PhotoView hero addon=1 + 屏宽×3 放大
- **mem-020/021/024**（ai-insight-batch）：阶段 F 严守三条 — skip 桶仅 prune existingPending；worker launch 前同步置 batchJob 原子 claim；merge preserve 禁幽灵/queueEmpty 禁 retain/dismiss 仅当 newPending 空
- **mem-022**（ai-insight-debug-discipline）：阶段 F 须先 logcat 复现再改，禁 pending/phase 补丁式双入口
- **mem-029**（capability-userstop-separation）：阶段 G 开关映射 DISABLED 不设 `userStopRequested`（能力 disable ≠ 用户列表取消）
- **mem-032**（batch-empty-abort-reschedule）：阶段 E2/F worker 空退/无成果 requeue 后须立即 `backgroundWorkStateNotifier` 触发 `resumeSchedule`
- **mem-034**（prevec-npu-contention-source）：阶段 E2 NPU 争用判定单一来源 `PreVecWorkBlockers.isBlockedByMainLlmModelLoad()`，**禁旁路 Policy**；CPU/OpenCL 不受主 LLM 加载阻塞
- **mem-036**（suspend-fun-io-dispatch）：阶段 F 重过滤与 I/O 须 `withContext(Dispatchers.IO)`
- **mem-039**（liquid-glass-global-switch）：阶段 C/D `LocalLiquidGlassEnabled` 应用根顶层注入，**禁子树 provides**
- **mem-041**（my-habits-unified-cards）：阶段 G 对齐 `UnifiedSectionLabel`+`UnifiedCard` 规范
- **mem-042**（no-rollback-without-head）：全流程遵守 no-rollback 铁律
- **mem-002**（unified-image-crossfade）：阶段 B GIF 排除 static crossfade，正文 Cached 图直出无 crossfade
- **mem-031**（article-body-image-pipeline）：阶段 B `ImageBlock` 须经 `ArticleImageBlockContent` 统一入口，`ImageBlockView` 禁分叉

**override 声明**：无 override，全部遵守。

**STOP_2 决策回写**（已纳入本 proposal 范围）：见 `openspec/changes/.explore-notes-v14703-draft.md` §STOP_2 决策回写。
