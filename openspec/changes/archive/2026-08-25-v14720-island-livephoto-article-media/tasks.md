# Tasks — v14720-island-livephoto-article-media

> surface: **android-native**；视觉审阅 **开启**（Phase 4 交付「视觉定稿」，非编码）。
> 顺序按编号；出红停该批，不得开下一批。五项（岛 / 图片 HDR 标 / 全厂商 Live+debug 矩阵 / 表+hero / 方案 C 开关·滑条·胶囊钮·圆钮对齐 catalog）未全绿 **不得** bump `1.4.7.20` / `14720`。
> 每实现 task：**RED** → **GREEN** →（可选 REFACTOR）→ **BUILD** →（UI）**QA** → 本 task 完成。
> 禁 androidTest / connectedAndroidTest（mem-153）。installDebug 证据包名 `com.xmankevin.lightspot.debug`（mem-043/048）。
> 禁关 Haze / tint-only / 拆按压形变 / 砍光晕换绿（mem-003/076/098）。禁整文件 restore。
> 改行为须同 task 改单测（mem-056）；源码锁路径含 `../app/` 回退（mem-103）。测试数据须合业务现实（mem-038）。

## 1. 分支

- [x] 1.1 开发开关后从 `main` 拉 `feature/v14720-island-livephoto-article-media`（本 task 不在立项期执行）
- [x] 1.2 本 task 完成

## 2. 视觉定稿（Phase 4 交付，非编码）

- [x] 2.1 Phase 4 · 2B：采集 baseline（见 visual-preview.md §Baseline）
- [x] 2.2 生成 mockup 或 HTML 降级稿
- [x] 2.3 用户选稿 → `visual-preview/approved/` + 更新 manifest.json（`catalog-source-signoff`，非 AI 岛稿）
- [x] 2.4 `state.visual_preview.approved = true`
- [x] 2.5 本 task 在 Phase 4 勾选完成（Phase 5 开始前须已为 [x]）

## 3. 底栏采样与岛骨架

- [x] 3.1 **RED（P1 源码锁）**：读 `app/` 源（禁只锁 `visual-preview/refs/`）：① 岛 Composable 不得作为 `layerBackdrop` 子孙；② 方案 C 岛 `drawBackdrop`/`rememberCombinedBackdrop` 的 import 必须是 `com.kyant.backdrop.backdrops.rememberCombinedBackdrop`（缺类型=本版失败）；③ 方案 B 走 Haze，禁 Haze 冒充 C。自检 mem-067/092/095/118
- [x] 3.2 **P1**：外条 `UnifiedBottomToolbarCapsuleShell` **禁止**再把整板包进带 `OuterTransform` 的 `UnifiedInteractiveChromePanelHost`；形变只在岛 Host。TAB 持久岛；编辑栏按住才有岛。RED 断言 `UnifiedBottomToolbar.kt` 外条路径无 `unifiedInteractiveChromeOuterTransform` / 整板 PanelHost 弹簧
- [x] 3.3 隐藏染色槽位行：`alpha=0` + `layerBackdrop` + `clearAndSetSemantics`
- [x] 3.4 **P1**：岛 `UnifiedInteractiveChromeHost`；方案 C **必须** Kyant `rememberCombinedBackdrop(页, 隐藏层)`（`app/` 有 import；无此类型则本版失败 STOP Ask，禁 Haze 冒充 C）；方案 B=Haze。RED 与 3.1 同源码锁
- [x] 3.5 拖岛阻尼+速度形变；对准槽位预选 + `performUnifiedInteractiveChromePreviewHaptic`；外条禁整板 HitZone 预选（mem-069）
- [x] 3.6 岛光晕 `shapeMask`=岛；拖动 `onPointsChanged` 禁每帧 Snapshot（mem-124）；禁砍光晕露邻项
- [x] 3.7 推理编辑胶囊接入共用岛，禁止另起磨砂条
- [x] 3.8 **GREEN** + **BUILD** `assembleDebug`；玻璃五件套 + DialogWidth + Tag 形变回归绿（mem-098/104）
- [x] 3.9 本 task 完成

## 3b. Catalog 液态 Switch / Slider / 按钮

- [x] 3b.1 **RED**：`LiquidGlassDispatch` 分派纯函数；C 开时 UnifiedSwitch/Slider/Capsule/Circle 走 catalog 配方源码锁；B 关时仍为现有外壳。着色锁主题 `primary`（禁 catalog 绿/蓝硬编码）
- [x] 3b.2 将 catalog `DampedDragAnimation` Apache-2.0 迁入 `ui/unified`（仅开关/滑条；**禁止**迁入 `InteractiveHighlight`）
- [x] 3b.3 `UnifiedSwitch`：C=`LiquidToggle`（CombinedBackdrop 页+轨道）；B=现有 Material Switch
- [x] 3b.4 `UnifiedSlider`：C=`LiquidSlider`；保留磁吸/档位；B=现有 Slider
- [x] 3b.5 `UnifiedCapsuleButton` / `UnifiedCircleButton`：C 只换 `LiquidButton` **玻璃**（圆钮 Circle shape）；**B/C 按压都**走 `unifiedInteractiveChromeOuterTransform` + `animateInteractiveChromeDeform`。禁止 Catalog `InteractiveHighlight`。B 仍现有 Haze。可见按压不得弱于现有地板
- [x] 3b.6 **GREEN** + **BUILD**；玻璃五件套回归仍绿
- [x] 3b.7 本 task 完成

## 4. 表格嵌图 + gallery hero

- [x] 4.1 **RED（P1 CRITICAL）**：雷峰网 HTML fixture；断言 cell img URL 不丢。`orderedMediaGalleryItems` **必须** `is ArticleBlock.TableBlock ->` walk 单元格 `InlineImageSpan`/img URL；**禁止**再走 `else -> Unit` 丢掉表图（`ArticleMediaGalleryItem.kt` 现状即 P0）。缺 walk = 本 task 红、本版失败
- [x] 4.2 Parser 保留表内 `<img>`；`ArticleTableBlockView` 可点；hero 走 `computeHeroDisplayRect`（mem-053）；禁 graphicsLayer 冒充容器插值（mem-045）
- [x] 4.3 正文图仍走 `ArticleImageBlockContent` 统一入口（mem-031）。范围内文章图保留原始字节供 Live/HDR 检测（`s4-keep-original-bytes`）；**RED** 断言 RSS/缓存路径不把 Motion Photo 裁成无 XMP 的 JPEG
- [x] 4.4 **GREEN** + **BUILD**；空单元格 / 无 hero / 无点击 = 本版失败
- [x] 4.5 本 task 完成

## 5. 图片 HDR 角标

- [x] 5.1 **RED**：范围内静图检出且将渲染 HDR 时有角标；视频组件/封面永不打 HDR 标
- [x] 5.2 角标 DisplayCopyGateway + Display 组件（mem-058）；左上；与 Live 并排 8.dp
- [x] 5.3 禁止 `InteractiveChipPressPopup`（mem-086/079）；unified 层禁 `data.*`
- [x] 5.4 **GREEN** + **BUILD**
- [x] 5.5 本 task 完成

## 6. Live Photo 检测与播放

- [x] 6.1 **RED**：厂商矩阵纯函数（Apple / Google / 华为 / 小米 / OPPO·vivo / HarmonyOS）；未知容器静图且该条 QA 失败。另 **RED**：假 RSS 入库后原始字节仍在（`s6-unit-and-debug-qa`）；资讯流不作为过关证据
- [x] 6.2 Debug 页对齐 `HdrVerification` 内嵌各厂商 ≥1 合法样本（mem-115）；验收不靠资讯流
- [x] 6.3 范围内：长按或全屏播放钮才解码播放（`s7-lazy-on-press`）；末帧停、松手回封面；单击仍进 gallery。全屏保存左侧 `UnifiedCircleButton` 播放，间距 8.dp。RSS/抓取路径保留 Live+HDR 原始字节，解析不设体积上限（`s3-unbounded`）。log 含路径与 hex dump（`s8-full-dump`）
- [x] 6.4 HDR 开关开：Live+HDR 都要，禁静默关一个；主窗 SDR（mem-117）；开关关：HDR→SDR，Live 仍播
- [x] 6.5 封面↔播放↔末帧 遵守 `unified-image-crossfade`（mem-002）；禁缓存静图闪 crossfade
- [x] 6.6 **GREEN** + **BUILD**；矩阵缺样本或播放中途失败（回封面）不得宣称该厂商通过
- [x] 6.7 本 task 完成

## 7. 版本号更新

- [x] 7.1 核对当前 versionName/versionCode
- [x] 7.2 写入 `1.4.7.20` / `14720`（只改授权字段）
- [x] 7.3 **BUILD**：产物版本与目标一致；五项门禁已绿后才允许 bump
- [x] 7.4 本 task 完成

## 8. README 与 UPGRADE 刷新

- [x] 8.1 UPGRADE：新开 1.4.7.20 块
- [x] 8.2 README：与本 change 对齐
- [x] 8.3 自检：无重复、与实现一致
- [x] 8.4 本 task 完成

## 9. 真机 QA 收口

- [x] 9.1 `installDebug` + dumpsys 证据（mem-043/048/052）
- [x] 9.2 按 `manual-qa.md` 逐行；玻璃 B/C 与岛按压不得降级（用户选 accept-partial-qa：会话手测 + 自动化绿，真机表未全填）
- [x] 9.3 本 task 完成
