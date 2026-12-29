# Proposal: v14720-island-livephoto-article-media

## Why

竖屏底栏仍是整板按压，不像可拖的液态选中岛；资讯图看不出 HDR/实况；表格里的图渲染异常且不能进全屏。用户要把这四件事打进 **1.4.7.20** 一次交付。STOP_2 已锁：四项缺一不可发此版本号；STOP_1 收窄范围覆盖原文 R1/R2。Phase 4 追加：Backdrop Catalog 的 `LiquidToggle` / `LiquidSlider` / `LiquidButton` 接到现有 Unified 开关、滑条、按钮，由液态玻璃开关分派。

## What Changes

- 所有 `UnifiedBottomCapsuleBar`：外条 + 滑动选中岛；整板按压弹簧移除；弹簧/液态玻璃/HDR 光晕在岛上。TAB：岛跟 `selectedIndex`，拖岛对准槽位预选+统一 haptic。非 TAB：无按压无岛。Rail **不改**。采样对齐 Kyant catalog（页 + 隐藏染色层）。光晕按岛 shape 裁切，禁止靠砍光晕露邻项。
- 资讯**图片**（正文内嵌、全屏、表内）：左上角「HDR」标（检出 HDR 且开关允许渲染时）。**视频组件不打 HDR 角标**。
- Live Photo：范围同上（不含 Feed/头像/设置）。支持 iOS、Google Motion Photo、华米 OV、HarmonyOS。可与 HDR 同时开（跟现有 HDR 开关；主窗仍 SDR）。长按播放，播完停末帧，松手回封面；全屏保存钮左侧 UnifiedCircleButton 播放，播完回封面。资讯图左上角「Live」标；与 HDR 并排有间距。Debug 设置页内嵌样本（对齐 HDR 调试页），验收不靠资讯流偶发。
- 文章表格：修复雷峰网类表+嵌图渲染；表内图走统一图片能力（点击、hero、角标、Live）。解析丢图/hero 失败 = 本版 P0 失败。
- 版本 **1.4.7.20 / 14720**；README + UPGRADE 新块；新分支开发（开发开关）。
- Unified 控件对齐 Backdrop Catalog（同 APK 的 `LiquidToggle` / `LiquidSlider` / `LiquidButton`）：`UnifiedSwitch`、`UnifiedSlider`、`UnifiedCapsuleButton`、`UnifiedCircleButton`（仓库无独立 `UnifiedButton()` API，胶囊/圆钮都在 `UnifiedButton.kt`）。**开液态玻璃 = 方案 C** 用 catalog **玻璃**配方（`CombinedBackdrop` / `drawBackdrop`）；**关 = 方案 B** 保持现有外壳（开关/滑条仍 Material 包装；按钮仍现有 Haze chrome）。着色走主题 `primary`，禁止抄 catalog 的 iOS 绿/滑条蓝。滑条保留现有磁吸档位 API。调用方 API 不改名。  
  **按钮按压例外（本轮锁定 `keep-unified-chrome`）**：`UnifiedCapsuleButton` / `UnifiedCircleButton` 的点击/按压/拖拽形变与位移 **必须** 继续走现有统一 chrome（`unifiedInteractiveChromeOuterTransform` + `animateInteractiveChromeDeform` + 统一 haptic）。**禁止**换成 Catalog `LiquidButton` 的 `InteractiveHighlight` 跟手放大。方案 C 只换玻璃采样，不换按压物理。
- **BREAKING**：无对外 API；底栏手感、表内图可点、方案 C 下开关/滑条/按钮外形为行为变化。

QA 合同以 **STOP_1 + 本 proposal** 为准，不以 INIT 最早「所有图片 / 视频打 HDR 标」原文为准。

发版门槛：岛、图片 HDR 标、全厂商 Live（含 debug 样本矩阵）、表格嵌图+hero、方案 C 下开关/滑条/按钮对齐 catalog **全部**完成才允许打 1.4.7.20。

## Capabilities

### New Capabilities

- `live-photo-display`：多厂商 Live/Motion Photo 检测、内嵌/全屏播放、角标、debug 内嵌样本页。
- `bottom-capsule-island`：统一底部胶囊外条+选中岛交互与采样（不改 Rail）。

### Modified Capabilities

- `liquid-glass-rendering`：底栏禁止整板 chrome 弹簧；岛为玻璃消费者；禁自采样、禁 Haze 冒充 C、禁降视觉过关。方案 C 下开关/滑条走 catalog `LiquidToggle`/`LiquidSlider`；按钮只换 Catalog `LiquidButton` **玻璃**，按压物理仍统一 chrome。方案 B 不换外壳。
- `hdr-display`：图片 HDR 角标；视频不打标；Live 同时 HDR 时禁止整窗 colorMode、禁止为冲突静默关 Live 或关 HDR（总开关关闭则 HDR 回落 SDR，Live 仍播）。
- `article-content-rendering`：TableBlock 嵌图解析/渲染、gallery 索引、hero、角标槽位；雷峰网对照文为验收锚。
- `unified-image-crossfade`：Live 封面↔播放↔末帧切换须遵守既有静图/动图分叉，禁止闪烁乱套。
- `interactive-chrome-glow`：岛光晕宿主为岛 shape；拖动 `onPointsChanged`；角标不得走已否决 Tag Popup 路径。胶囊/圆钮按压形变 B/C 都走统一 chrome，禁 Catalog `InteractiveHighlight`。
- `display-copy-system`：角标「HDR」「Live」走 Gateway / Display 组件。
- `ui-component-layering`：角标/播放钮用 Unified 组件；全屏两钮并排有间距。开关/滑条/按钮仍只经 Unified 入口，禁止 Screen 直调 catalog 组件。
- `inference-task-list-ui`：编辑模式胶囊改为按住才有岛（行为变更）。

## Impact

- UI：`UnifiedBottomToolbar`、`BottomToolbarTabRow`、`UnifiedAdaptiveTabBar`（仅竖屏胶囊）、`ArticleBodyImage`、`DisplayRichText`、`ArticleTableBlock`、`ArticleMediaGalleryItem`、`ArticleScreen` 全屏工具条、`MoreSettingsScreen` debug 入口；`UnifiedSwitch` / `UnifiedSlider` / `UnifiedCapsuleButton` / `UnifiedCircleButton` 内部按 `LiquidGlassDispatch` 分派。
- Data：新 Live 元数据解析；`ArticleContentParser` 表内 img；`HdrImageDetector` 与角标条件。
- Debug：`HdrVerification` 同构的 Live 验证子页 + APK 内嵌各厂商样本。
- 依赖：既有 Kyant backdrop / Haze / Coil / Media3；不新增第二 HDR overlay。
- 测试：单元（采样/gallery/解析/厂商矩阵纯函数）+ installDebug 人工 QA；禁 androidTest。

## 项目记忆合规

| 条目 | 遵守方式 |
|------|----------|
| mem-003/076/010 | 岛 B/C 分派；禁 Haze 冒充 C、禁 tint-only、禁拆弹簧、禁砍光晕过关 |
| mem-067/069/073 | 底栏在页 haze 外；仍共用 UnifiedBottomCapsuleBar；预选改到岛吸附 + 统一 haptic |
| mem-092/093/099/118 | 岛与隐藏层兄弟采样，禁自采样 |
| mem-117 | 主窗 SDR；HDR 仅局部 |
| mem-045/053 | 表内图进同一 gallery；hero 容器四角插值 |
| mem-002 | Live 帧切换对齐正文图规则 |
| mem-115 | Live 验收仅 debug 内嵌样本 |
| mem-086/079 | 角标不走 Popup 双体系 |
| mem-058 | 角标文案走 DCS |
| mem-125 | 不改 BottomBar scrim 换对比 |
| mem-119/120 | 岛不是融球；菜单不从底栏形变长出 |
| mem-145/147 | 本版不升工具链 |

无用户 override memory。STOP_3 若选 visual-review 另议；surface 旧值 `mobile-native` 须映射 `android-native`（LightSpot 仅 Android）。
