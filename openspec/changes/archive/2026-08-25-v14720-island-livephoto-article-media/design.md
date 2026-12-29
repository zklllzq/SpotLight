---
surface: android-native
req-deliver-change: v14720-island-livephoto-article-media
version-bump-authorized: true
visual-preview-enabled: true
---

# Design: v14720-island-livephoto-article-media

## Context

LightSpot 为 Android Compose 应用。底栏 `UnifiedBottomCapsuleBar` 整板 `PanelHost` 弹簧；正文 HDR 有 per-layer 无角标；无 Live Photo；`TableBlock` 内 `InlineImageSpan` 走 `UnifiedImage` 但不进 `orderedMediaGalleryItems`。STOP_1/2 已锁范围、发版门槛与 must-fix 条款。

约束：单 HDR overlay；主窗 SDR；C=Kyant / B=Haze；mem-067 底栏在页采样外；TDD + installDebug；禁 androidTest。

## Goals / Non-Goals

**Goals:**

- 胶囊外条+可拖岛（TAB 持久岛；编辑栏按住才有岛）；Rail 不改
- 图片 HDR/Live 角标（正文/全屏/表内）；视频不打 HDR 标
- 全厂商 Live + HDR 同时可开；debug 内嵌样本验收
- 表格嵌图正确渲染并进 gallery + mem-053 hero
- 1.4.7.20 / 14720 + README/UPGRADE
- 方案 C：`UnifiedSwitch` / `UnifiedSlider` / `UnifiedCapsuleButton` / `UnifiedCircleButton` 对齐 Backdrop Catalog 对应液态控件；方案 B 保持现有外壳

**Non-Goals:**

- iOS 系统 TabView / Mini Player dock 融合
- Feed 封面、头像、设置页 Live/角标
- 横屏 Rail 岛
- 邻域融球
- 第二块 HDR SurfaceView
- 用关玻璃/关弹簧/砍光晕过性能关
- Screen 直调 catalog 组件、另起第二套 Switch/Slider/Button API
- 方案 C 抄 catalog 的 iOS 绿开关 / 蓝滑条（本版着色 = 主题 `primary`）
- UnifiedTag 改走 LiquidButton（未选）

## Decisions

1. **发版原子性**  
   五项（岛、图片 HDR 标、Live 全厂商含 debug 矩阵、表+hero、方案 C 开关/滑条/胶囊钮/圆钮对齐 catalog）缺一禁止打 `1.4.7.20`。不拆 versionCode。  
   CEO 原 `mode-hold-scope` 已被本轮 Ask 覆盖：`scope-when=this-v14720`，`scope-which=also-button`，`accent-color=theme-primary`，`button-press-motion=keep-unified-chrome`。

2. **QA 合同**  
   以 STOP_1 + proposal + 本 design 为准。INIT 最早「所有图片 / 视频封面 HDR 标」作废。

3. **surface**  
   STOP_3 已确认 `android-native`（旧值 `mobile-native` 映射完成）。视觉预览 platforms=`android`。

4. **岛拓扑**  
   兄弟三层：外条采页；隐藏染色行 `layerBackdrop` + `clearAndSetSemantics`；岛 **必须** 使用 Kyant `CombinedBackdrop(页, 隐藏层)`。仓库/依赖里若无该类型 → **本版失败**，STOP Ask，**禁止** Haze 冒充方案 C，**禁止** 只采单源冒充双源。岛不在外条/隐藏层子树内。方案 B 各走 Haze。

5. **岛交互**  
   TAB：`selectedIndex` 持久岛；**仅一个 Tab 也显示岛**（`d2b-island-even-one`）。拖岛阻尼+速度形变；对准槽位预选+`performUnifiedInteractiveChromePreviewHaptic`；松手切 TAB。外条无 `OuterTransform`。  
   非 TAB：无手指无岛；按住出现；可拖邻项松手激活。  
   验收「够像」：外条胶囊 + 一格宽可拖岛 + 按压变大 + C 开时岛有 lens；**不必**系统岛融合播放条。否决：整板仍弹簧、岛不能拖、C 开岛无玻璃。

6. **手势**  
   范围内图片：单击 → 全屏 gallery（含 hero）。长按 → Live 播放（无 Live 则忽略长按，不进画廊）。全屏：保存左侧播放钮，间距 8dp 级与现有 footer 按钮间距对齐（`UnifiedDialogFooterButtonSpacing` 或 8.dp 铁律同类）。播完停末帧；松手或播放钮播完 → 封面帧。旋转/后台：回封面帧。

7. **Live 厂商矩阵（立项必须有表）**  
   Debug APK **各至少 1 个内嵌合法样本**（版权自有或可再分发）。检测失败 → 静图封面，**该厂商条目 QA 失败**（本版必须做齐，不得用资讯流补）。  

   | 家族 | 识别要点（实现期填具体 XMP/文件布局） | 播放 |
   |---|---|---|
   | Apple Live Photo | JPEG/HEIC + 配对 MOV 或容器内 motion | 视频轨 |
   | Google Motion Photo | JPEG XMP MicroVideo/MotionPhoto | 尾部 mp4 |
   | 华为 | HW Burst/Live 标记 + companion | 厂商轨 |
   | 小米 | Xiaomi motion / MVIMG | 厂商轨 |
   | OPPO/vivo | OPPO/vivo live 标记 | 厂商轨 |
   | HarmonyOS | Harmony live/motion 标记 | 厂商轨 |

   未知容器：静图；不静默当成功。识别成功但播放中途失败（解码/Media3）：立刻回封面、不崩；该厂商 debug 条目 QA **失败**，本版不得装过关。
   Live 路径打 log：厂商、检出结果、播放错误，**以及** 文件路径与文件 hex dump（CEO `s8-full-dump`）。debug 矩阵 QA 须能用这些 log 对上失败条目。
   范围内文章图检测 Live/HDR **必须** 针对原始文件字节，禁止只用 Coil 解码位图（CEO `s4-keep-original-bytes`）。仅正文/全屏/表内图；Feed 封面不在范围。条数仍须 bounded（mem-060），禁止 per-px 采样键爆炸。

8. **Live ∩ HDR**  
   总开关开且设备 capable：Live 播放与封面均可走现有 per-layer HDR；全屏沿用现有 gallery colorMode，**禁止** MainActivity 整窗 HDR。禁止为性能/冲突关掉 Live 或关掉 HDR（总开关关闭时仅 HDR 回落 SDR，Live 仍播 SDR）。不能同时成立则 **本版失败**，不降级交付。

9. **角标**  
   图片左上角；HDR 仅 `HdrImageDetector` 真阳性且将渲染 HDR 时。Live 仅检测为 Live。两者并排，间距 8.dp；格子再小也保持 8.dp，画不下则裁在图像内（`d2b-badges-clip-in-image`），不藏标、不改间距。文案走 DisplayCopyGateway。组件：Unified 层纯视觉 chip（可用 UnifiedTag **静止/不可按压** 或专用 overlay），**禁止** InteractiveChipPressPopup。视频组件永不打 HDR 标。

10. **表格**  
    Parser 必须保留 cell img URL（雷峰网对照文不得再输出空 `| | |`）。`orderedMediaGalleryItems` walk Table/InlineImageSpan。点击与 ImageBlock 同 Coordinator。Hero 用 `computeHeroDisplayRect` 容器插值。空表/超宽表/解析丢图 → P0 失败。补 leiphone HTML fixture。

11. **光晕**  
    岛 Host 注册单光点；shapeMask=岛；拖动 `onPointsChanged`。半径随岛尺寸，不把整板 0.68 套外条。

12. **版本/文档**  
    versionName 1.4.7.20、versionCode 14720；UPGRADE 新开 1.4.7.20 块。

13. **CEO 0C-bis / 0F / Sec1–8**  
    实现路线 `approach-three-layer`。审查姿势原 `HOLD SCOPE`；本轮已扩 catalog 开关/滑条/按钮，不再冻结为四件套。岛与控件 C 玻璃 **必须** `CombinedBackdrop` / `drawBackdrop`；类型不存在则本版失败并 Ask，禁 Haze 冒充 C。Sec9–11 无新范围；Outside Voice 跳过。

14. **Catalog 液态控件（本轮锁定）**  
    对齐源：`/Users/kevincheung/Downloads/androidApp-release.apk` = Backdrop Catalog；源码 `LiquidToggle` / `LiquidSlider` / `LiquidButton`（Kyant0/AndroidLiquidGlass catalog，**不在** maven `backdrop` 成品里）。开关/滑条用的 `DampedDragAnimation` 须 Apache-2.0 迁入 `ui/unified`。**禁止**为按钮迁入 Catalog `InteractiveHighlight`。禁止 Screen 依赖 catalog APK。  
    分派：`LiquidGlassDispatch`。C = catalog 配方；B = 现有外壳。  
    开关：未按 thumb lens=0、白/黑表面；按下 `pressProgress=1` 时 lens + 色散 + 高光/内阴影 + `pressedScale=1.5`。轨道 64×28dp，thumb 40×24dp。开态轨道色 = `primary`（非 catalog 绿）。  
    滑条：6dp 轨道 + 40×24 玻璃 thumb；点按轨道跳值；保留 `UnifiedSlider` 磁吸/档位。已填充段 = `primary`。  
    按钮：**只借 Catalog `LiquidButton` 的玻璃**（vibrancy+blur2+lens12/24）。点击/按压/拖拽形变与位移 **B/C 都**走现有统一 chrome：`unifiedInteractiveChromeOuterTransform` + `animateInteractiveChromeDeform` + 统一 haptic / 光晕 overlays。圆钮 shape = Circle。**禁止**迁入或改用 Catalog `InteractiveHighlight`。禁止为 ANR 拆形变或 tint-only。  
    必须成对验收未按 + 按下；禁止单张混态、禁止再 AI 生成假稿。

```
页 Backdrop ──▶ 外条（采页，无 OuterTransform）
页 Backdrop ──▶ CombinedBackdrop ──▶ 岛 Host（弹簧+C/B+光晕）
隐藏染色行 ──▶ CombinedBackdrop ↗
              （alpha=0, layerBackdrop, 无障碍清空）
Rail ─ 不改
```

用户流（Sec11）：

```
竖屏 Tab ──▶ 拖岛吸附 ──▶ 松手切 Tab
编辑胶囊 ──▶ 按住出岛 ──▶ 拖邻项松手
文章图 ──单击──▶ gallery+hero
       ──长按──▶ 才解码 Live ──末帧──松手回封面
RSS 入库 ──保留原始字节──▶ 检测 HDR/Live 角标
debug Live 页 ──内嵌样本──▶ 厂商矩阵（不靠资讯流过关）
设置开关 ──液态开──▶ LiquidToggle 配方；关──▶ 现有 Material Switch
滑条/胶囊钮/圆钮 ──同上分派──▶ C=catalog / B=现有
```

## 项目记忆合规

见 proposal 同表。设计不引入 override。

## Risks / Trade-offs

- [OEM 样本版权/体积] → 仅内嵌可再分发短样；矩阵不齐 = 不发版  
- [双玻璃 GPU] → 架构修采样/错峰，禁砍效果  
- [表内小图 hero] → 与 ImageBlock 同锚点 API，失败即 P0  
- [catalog 控件不在 maven] → 开关/滑条迁 `DampedDragAnimation`；按钮不迁 `InteractiveHighlight`；禁依赖 catalog APK

## Migration Plan

- Debug 先装；Rail 行为不变；旧缓存文章须仍能解析出表图（fixture 锁）  
- 回滚：未授权不 git restore；发版前五项门禁全绿

## 视觉预览规格

visual_preview.required: true
platforms: [android]

| screen_id | platform | 标题 | 入口/路由 | nav_steps（简要） | 变更摘要 |
|-----------|----------|------|-----------|-------------------|----------|
| home-tab-island | android | 竖屏底栏 TAB 岛 | 冷启动首页 | 冷启动; 竖屏; 底栏可见 | 外条+可拖选中岛；对准槽位预选+haptic；外条不整板按瘪 |
| inference-edit-capsule | android | 推理任务编辑胶囊 | 推理任务列表→编辑 | 打开推理任务; 进编辑模式 | 无按压无岛；按住出岛；可拖邻项松手激活 |
| article-inline-badges | android | 资讯正文图角标 | 打开含 HDR/Live 图的文章 | 打开 debug 样本或对照文; 滚到内嵌图 | 左上角 HDR/Live 标；并排 8dp；视频不打 HDR 标 |
| article-fullscreen-live | android | 全屏看图 Live 播放 | 单击正文/表内图 | 点图进 gallery; hero 结束 | 保存钮左侧 UnifiedCircleButton 播放；两钮有间距 |
| article-table-nested | android | 表格嵌图 | 雷峰网对照文 | 打开 fixture 文; 滚到表 | 表内图可点、hero、角标；不得空单元格 |
| debug-live-verification | android | Debug Live 验证页 | 设置→调试→Live | 设置; 进 Live 验证（对齐 HDR 调试页） | 各厂商内嵌样本；不靠资讯流 |
| settings-liquid-switch | android | 设置页 UnifiedSwitch | 设置任意含开关页 | 开/关液态玻璃各截未按+按下 | C=catalog LiquidToggle；B=现有 Material 开关；着色 primary |
| podcast-liquid-slider | android | 播客 UnifiedSlider | 播客卡或全屏进度 | 开/关液态玻璃各截未按+按下 | C=catalog LiquidSlider；B=现有滑条；保留磁吸 |
| chrome-liquid-buttons | android | 胶囊钮+圆钮 | 顶栏/底栏可见两钮 | 开/关液态玻璃各截未按+按下 | C=LiquidButton 玻璃；按压仍统一 chrome；圆钮保持圆；B=现有 Haze |

### 定稿标准
- 布局与 baseline 一致，仅变更上表范围
- 字体/色板遵循现有 Unified / 方案 B·C 玻璃，禁止降视觉过关
- 本 change Phase 4 2B 结束前须 `visual-preview/approved/` 有定稿

### 已定稿 mockup（2B-c · `catalog-source-signoff`）

签字文件：`visual-preview/approved/CATALOG-SIGN-OFF.md`。岛/开关/滑条 = Catalog 对应组件未按+按下；按钮 = Catalog 玻璃 + 统一 chrome 按压。AI 岛稿作废。

## Open Questions

- 各厂商 XMP 精确字段在实现 RED 前用内嵌样本填进测试常量（不得空表立项）

## 代码健康基线

（Phase 4 · 0B · 只读。无 CLAUDE.md Health Stack；沿用上版 `compile + 玻璃回归` 测量，不是全量单测。）

分支：`main`。测量时刻 2026-08-23。

| 类 | 工具 | 结果 | 分 |
|----|------|------|----|
| Type check | `:app:compileDebugKotlin` | EXIT 0，约 1s（up-to-date） | 10 |
| Tests | 玻璃五件套 + DialogWidth（Release unit） | EXIT 0，3s；34 tests / 0 fail | 10 |
| Lint | 未跑 | SKIP | N/A |
| Dead code | 无 knip | SKIP | N/A |
| Shell | 未跑 shellcheck | SKIP | N/A |
| GBrain | 未安装 | SKIP | N/A |

**综合分：10.0 / 10**（权重在 typecheck 与 tests 间重分配）。

建议（不改本 change 范围）：

1. Apply 前仍须各 task `assembleDebug`；本基线不能代替四项发版门禁。
2. 全量 `:app:testReleaseUnitTest` 未跑，不能当成「全部单测已绿」。
3. 健康栈不要写进 LightSpot `CLAUDE.md`（该文件只管 graphify）。

## 审计：现状扫描

- 近期：v14719 依赖钉点已进 `main`；本 change 工作区目前只有 OpenSpec 立项文件，未改 App 源码。
- 已有：底栏 `UnifiedBottomCapsuleBar`+整板 PanelHost；HDR per-layer + `HdrVerification`；无 Live；表内 `UnifiedImage` 不进 gallery。
- 无独立产品 DESIGN.md / office-hours 文档（用户已跳过 0A）。
- 禁区仍生效：单 overlay、主窗 SDR、B/C 分派、不降视觉。

## DESIGN.md（草案）

> 2A `d2a-no-research-island` + `d2a-write-draft`。无独立仓库 DESIGN.md；本段只约束 **1.4.7.20 四件套**，不重做品牌。第一眼记住：**底栏会滑的岛**。

- **审美**：沿用方案 B Haze / 方案 C Kyant 液态玻璃；不新开网页字体或紫渐变。
- **装饰**：玻璃、弹簧、HDR 光晕在 **岛** 上；外条不 `OuterTransform`。
- **布局**：竖屏胶囊 = 外条 + 一格宽可拖岛；角标左上，HDR/Live 间距 8.dp；全屏播放钮在保存左侧，间距 8.dp。
- **颜色**：现有 `colorScheme`；隐藏槽位行强调色 tint；角标文案走 DisplayCopy。
- **字体**：App 主题 typography；禁止为本 change 引入 Inter/Roboto 等网页栈。
- **间距**：横滑/顶栏冻结值不动（16/8/6/40/10）。
- **动效**：岛 spring + 吸附预选 haptic；Live 仅长按/播放钮解码；解码期间保持封面，直到第一帧（`d2b-cover-until-frame`）；gallery hero 容器四角插值。
- **稳**：Unified 组件；角标非 Popup；Rail 不改。
- **险（已接受）**：验收不像 iOS 系统岛；无 `CombinedBackdrop` 则本版失败；RSS 原始字节不限额。

## What already exists

- `UnifiedBottomCapsuleBar` / PanelHost 整板弹簧、`HdrGlowOverlayCoordinator`、`HdrVerification`、`ArticleImageBlockContent`、`orderedMediaGalleryItems`（尚未 walk 表）、Kyant Backdrop 2.0.0、玻璃回归五件套

## Error & Rescue Registry

| 路径 | 失败 | 救援 | 用户 |
|------|------|------|------|
| 无 CombinedBackdrop 类型 | compile-red | STOP Ask；禁 Haze 冒充 C | 不发 1.4.7.20 |
| Live 认不出 | 静图 | 该厂商 debug QA 失败 | 封面仍在 |
| Live 播失败 | Media3/解码 | 回封面；该厂商 QA 失败 | 不崩 |
| RSS 丢原始字节 | 检测失败 | 单测红；向前修缓存 | 角标/Live 没了 |
| 表丢图/无 hero | P0 | fixture+gallery walk | 不发版 |
| 玻璃 ANR 冲动 | 禁降视觉 | 架构正修 | 不砍岛/Haze |

## 界面状态表（2B-a）

设计完整度自评 **8/10**（补齐解码封面、单 Tab 岛、小图角标裁切后；真机稿仍待 2B-b）。

| 功能 | LOADING | EMPTY | ERROR | SUCCESS | PARTIAL |
|------|---------|-------|-------|---------|---------|
| TAB 岛 | 冷启动跟 selectedIndex | 无 Tab 不画底栏（现有） | CombinedBackdrop 缺失则本版失败 | 岛在选中格，可拖 | 单 Tab 仍有岛 |
| 编辑胶囊 | — | 无按压无岛 | — | 按住出岛 | 拖到邻项未松手=预选 |
| Live | 解码中保持封面 | 非 Live 长按忽略 | 回封面，debug 该厂商失败 | 播到末帧 | 开关关=SDR 仍播 |
| HDR 标 | 检测中不标 | 非 HDR 无标 | 假阳性禁标 | 将渲染才标 | 与 Live 并排可裁 |
| 表内图 | 图加载走 UnifiedImage | 解析空格=P0 失败 | 点击无 hero=P0 | gallery+hero | 超宽表仍 P0 |

层次（5 秒）：先看见岛 → 再认角标 → 再点表内图。横屏 Rail 不改。隐藏染色行 `clearAndSetSemantics`，可见槽位行承担无障碍。

## 工程审查（Phase 4 · 3）

> 2026-08-23。审查对象 = 本 change plan（无功能分支 diff）。Outside Voice 按 CEO 跳过。文件数 >8 为预期（用户已锁五项），不缩范围。

### Step 0

复用既有：`UnifiedBottomCapsuleBar` + `UnifiedInteractiveChromePanelHost`（整板弹簧宿主）、`LiquidGlassDispatch`、`FrostedBarBackgroundLayer`、`orderedMediaGalleryItems`、`HdrImageDetector`、`HdrVerification`、Kyant `backdrop` 2.0.0（含 `rememberCombinedBackdrop`）。禁止另起底栏壳、禁止 Screen 直调 catalog。

复杂度：岛 / Live / 表 / catalog 控件会改 unified + article + data，属完整交付而非捷径。E2E 禁 androidTest（mem-153），手测走 `installDebug`。

### 架构（已核实）

- [P1] (confidence: 10/10) `UnifiedBottomToolbar.kt:97-117` — 外条整颗包在 `UnifiedInteractiveChromePanelHost` 里。岛落地必须把 `OuterTransform` 从外条拆走、只留在岛上，热区仍走 `unifiedInteractiveChromePanelHitZone`（:161）。
- [P1] (confidence: 10/10) `ArticleMediaGalleryItem.kt:21-35` — `orderedMediaGalleryItems` 对 `TableBlock` 走 `else -> Unit`，表内图进不了 gallery。tasks 4.1 已锁 RED。
- [P2] (confidence: 9/10) `app/` 无 `rememberCombinedBackdrop` 引用；类型在依赖 2.0.0。实现期源码锁 `import com.kyant.backdrop.backdrops.rememberCombinedBackdrop`，禁 Haze 冒充。
- [P2] (confidence: 8/10) Catalog `DampedDragAnimation` 不在 maven 成品；只迁开关/滑条。按钮禁 `InteractiveHighlight`（`keep-unified-chrome`）。
- [P2] (confidence: 8/10) 方案 C 按钮 = Catalog 玻璃叠在现有 `unifiedInteractiveChromeOuterTransform` 上（mem-118 嵌套不挂 DirtyGate）。

失败救援见上文 Error & Rescue Registry。双采 GPU：错峰/缩观察范围，禁砍玻璃/形变。

### 并行

| Step | 模块 | 依赖 |
|------|------|------|
| 岛三层 | `ui/unified` 底栏 | — |
| 表+gallery | `data/model` + article | — |
| Live/HDR 角标 | article + debug 样本 | 表 walk 后才能点表内 Live |
| Catalog 开关/滑条/按钮玻璃 | `ui/unified` Switch/Slider/Button | 与岛同改 unified，**不宜并行 worktree** |

Sequential implementation, no parallelization opportunity（都碰 `ui/unified` 玻璃）。

## 测试覆盖图

框架：JVM `:app:testReleaseUnitTest`；真机 `installDebug` + `manual-qa.md`。禁 androidTest。

```
CODE PATHS                                              USER FLOWS
[+] 岛采样                                                [+] 竖屏 TAB
  ├── 岛非 layerBackdrop 子孙  [GAP] RED 3.1               ├── 拖岛吸附切 TAB     [→QA]
  ├── C CombinedBackdrop 双源  [GAP] 源码锁 3.4            ├── 单 Tab 仍有岛       [→QA]
  ├── B 走 Haze 禁冒充 C       [★★★] 玻璃五件套回归         └── 外条不整板按瘪       [→QA]
  └── 外条无 OuterTransform    [GAP] RED 3.2
[+] orderedMediaGalleryItems                            [+] 表内图
  ├── Image/Quote/Collapse     [★★ 现有 walk]              ├── 可点+hero          [→QA]
  └── TableBlock               [GAP] CRITICAL 现 else→Unit └── 空单元格=P0        [→QA]
[+] Live 检测/播放                                       [+] debug 矩阵
  ├── 六厂商纯函数             [GAP] RED 6.1               ├── 长按播完回封面     [→QA]
  ├── 原始字节非 Coil 位图     [GAP] RED 4.3/6.1           └── 资讯流不得冒充过关
  └── 播失败回封面             [GAP] 6.3
[+] HDR 角标                                             [+] 范围内静图
  ├── 将渲染才标               [GAP] RED 5.1               └── 视频永不打 HDR 标 [→QA]
  └── DCS 文案                 [GAP] 5.2
[+] UnifiedSwitch/Slider 分派                            [+] 设置/播客
  ├── C catalog / B Material   [GAP] RED 3b.1              ├── 未按+按下          [→QA]
  └── Slider 磁吸仍在          [★★ 现 UnifiedSliderSnap]
[+] Capsule/Circle 按压                                  [+] 开/关液态
  ├── OuterTransform 仍在      [★★★ Tag/按钮回归须保持]    └── C 只换玻璃不换物理 [→QA]
  └── 禁 InteractiveHighlight  [GAP] 源码锁 3b.5

COVERAGE（实现前）: 现有回归覆盖玻璃 B/C 与滑条磁吸；岛/表/Live/catalog 分派均为 GAP，须随 task RED。
E2E: 全部 [→QA] installDebug，禁止 connectedAndroidTest。
```

## 统一审计报告

> 分支：main | 更新：2026-08-23T10:40:00+08:00

### 一句话结论
工程审查已完成。五项可按现有 Unified + Kyant 2.0.0 落地。卡点是视觉 2B-b 没签字，不能进 Phase 5。

### 阶段状态
| 阶段 | 状态 | 要点 |
|------|------|------|
| 问题澄清 (0A) | 跳过 | 用户未选 |
| 健康基线 (0B) | DONE | 综合分 10.0/10（compile+玻璃 34 测） |
| CEO 审查 (1) | DONE | CombinedBackdrop 必有；RSS 原始字节；长按才播 |
| 设计系统 (2A) | DONE | 草案已写入 |
| 设计审查 (2B) | DONE | 2B-c：`catalog-source-signoff`；`approved/CATALOG-SIGN-OFF.md` |
| 工程审查 (3) | DONE | 测试覆盖图已写；表 walk / 外条 PanelHost 已核实 |
| 根因分析 (4) | 跳过 | 非 bug 根因单 |

**Memory 合规：PASS**（mem-003/067/069/092/118/153/043；未缩玻璃/形变）

### 你已确认的决定
- surface=`android-native`；视觉审阅开
- 0C-bis：`approach-three-layer`
- 范围扩：`this-v14720` + `also-button` + `theme-primary` + `button-press-motion=keep-unified-chrome`
- Sec1–8 同前（CombinedBackdrop / 原始字节 / 懒解码 / hex dump）

### 待你决定
- 无（revise-plan 已落成 `harden-p1-tasks`）。下一步是独立 Ask `dev-gate`（是否现在 TDD）。

### 专业修改摘要（架构/代码/测试）
- 外条现状是整板 `UnifiedInteractiveChromePanelHost`；岛必须拆 OuterTransform 到岛
- `orderedMediaGalleryItems` 必须 walk `TableBlock`（现 `else -> Unit`）
- 按钮 C 只换玻璃；按压锁统一 chrome
- RED：3.1/3.2/3.4/3b.1/3b.5/4.1/5.1/6.1

### 明确不做（NOT in scope）
- 横屏 Rail 岛、Feed/头像角标、融球、第二 HDR overlay、androidTest
- UnifiedTag 改 LiquidButton、按钮改 Catalog InteractiveHighlight、抄 catalog 绿/蓝
- 未签字用 AI 岛稿冒充定稿

**VERDICT:** 可实施

## GSTACK REVIEW REPORT

| Review | Trigger | Why | Runs | Status | Findings |
|--------|---------|-----|------|--------|----------|
| CEO Review | Phase 4 · 1 | Scope | 1 | DONE | CombinedBackdrop 硬门；范围后扩 catalog 控件 |
| Eng Review | Phase 4 · 3 | Architecture & tests | 1 | issues_open | 岛外条 PanelHost、TableBlock 未 walk；视觉关未过 |
| Design Review | Phase 4 · 2B | UI | 1 | DONE | catalog-source-signoff |
| Outside Voice | — | — | 0 | skipped | CEO 跳过 |

- **VERDICT:** CEO + ENG CLEARED — Catalog 视觉签字；P1 已写硬进 tasks。等 `dev-gate`。
NO UNRESOLVED DECISIONS
