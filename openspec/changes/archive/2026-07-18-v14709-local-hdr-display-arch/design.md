---
surface: android-native
req-deliver-change: v14709-local-hdr-display-arch
version-bump-authorized: true
visual-preview-enabled: pending
---

## Context

当前 `MainActivity` 在 Manifest 声明 `android:colorMode="hdr"` + 运行时 `window.colorMode = ActivityInfo.COLOR_MODE_HDR`，把整个主窗口切到 HDR 色彩模式，仅为支持按压光晕的 Compose 超白绘制（`ColorSpaces.ExtendedSrgb` peak=3.4/3.6 + `BlendMode.Plus`）。

副作用（官方 mixed-sdr-hdr 机制）：HDR 内容出现时系统提升屏幕峰值亮度，SDR white point 被压低（典型到 ~50 nits），整窗 SDR 内容被 dimming → 非 HDR 资源变暗、屏幕功耗升高、设备发热、截图变 SDR。光晕只占按压那一小块，代价却是整窗承担。

同时 HDR 资源（Ultra HDR JPEG/Gainmap、HDR 视频 HLG/PQ）当前完全按 SDR 显示：图片 Coil 3.4 全 SDR（ARGB_8888/RGB_565，无 Gainmap 处理，`toBitmap().copy()` 丢 gainmap）；视频 Media3 ExoPlayer + TextureView（强制 tone-map HDR→SDR），`VideoPlayerActivity` 无 colorMode=hdr。无任何 per-layer HDR 机制。

约束：
- Compose 不暴露 per-Composable SurfaceControl，局部 HDR 载体必须是 `SurfaceView`（或自建 `SurfaceControl` 子 layer）。
- TextureView 强制 SDR，不能做 HDR 视频/图片。
- per-layer HDR API：`SurfaceControl.Transaction.setDesiredHdrHeadroom`（API 35）、`setExtendedRangeBrightness`（API 34）。
- Gainmap API 34+；Ultra HDR 静图官方路径要求窗口切 `COLOR_MODE_HDR`，per-layer 需 SurfaceView + AGSL 自渲染。
- 现有铁律：mem-039 顶层注入、mem-070 复用 UnifiedInteractiveChromePhysics、mem-031 ArticleImageBlockContent 统一入口、mem-053 hero 容器形变、mem-076 ANR 不降视觉、mem-079 Tag 接统一 chrome、mem-056 TDD。

## Goals / Non-Goals

**Goals:**
- 主窗口回 SDR，解决功耗/发热/非 HDR 资源变暗/截图亮度异常。
- HDR 显示总开关（默认开，关闭一切回落 SDR），纳入个人配置导入导出。
- 按压光晕局部 HDR（SurfaceView overlay，三态门控）。
- HDR 图片全屏正确显示 HDR（切窗口 colorMode + Gainmap 保留）。
- HDR 图片正文内联局部 HDR（SurfaceView + AGSL gainmap 合成）。
- HDR 视频全屏正确显示 HDR（SurfaceView PlayerView + 窗口 colorMode）。
- HDR 视频正文内联局部 HDR（SurfaceView + per-layer API + 叠层重构）。
- HDR 能力检测与 per-layer HDR API 封装（降级路径）。
- 版本 1.4.7.08 → 1.4.7.09；README + UPGRADE 刷新。

**Non-Goals:**
- WebView 嵌入视频（YouTube/B站）HDR 受控（Chromium 决定，应用级不可控，README 说明）。
- 截图 HDR 内容保持 HDR（官方限制，截图必 tone-map SDR）。
- API < 34 设备 HDR 显示（降级 SDR）。
- 修改 chip 边距/按压形变/液态玻璃方案 B/C 既有铁律值。
- 旋转相关（mem-105/106/112）改动。

## Decisions

### D1：主窗口回 SDR，局部 HDR 走 SurfaceView 载体
- **选择**：移除 `MainActivity` 整窗 HDR，主窗口 `COLOR_MODE_DEFAULT`；光晕/HDR 图片/HDR 视频走 SurfaceView overlay 或独立 Surface。
- **理由**：整窗 HDR 的 dimming 副作用是当前问题根因；SurfaceView 是 Android 唯一能做 per-layer HDR 的载体（TextureView 强制 SDR）。
- **替代**：动态切窗口 colorMode（按压时 HDR、松手 SDR）——松手切回 SDR 时光晕骤灭有割裂，且按压期间整窗仍变暗；否决。

### D2：HDR 显示总开关 + 顶层 CompositionLocal 门控
- **选择**：`HdrDisplaySettingsDataStore`（默认 true）+ `LocalHdrDisplayEnabled` 顶层 provides；所有 HDR 路径调用前先查 `LocalHdrDisplayEnabled.current`，关闭走 SDR 分支。
- **理由**：用户核心诉求是降功耗，开关让用户可控；与 `HdrCapabilitiesRepository`（设备能力）两层独立门控，任一为否即 SDR。范式对齐 mem-039 液态玻璃开关。
- **替代**：无开关，纯设备能力门控——用户无法主动降功耗；否决。

### D3：按压光晕三态门控 + SurfaceView overlay（Phase 5）
- **选择**：不 capable→SDR 光晕（原 Compose 绘制 peak=1）；capable+开→`HdrGlowOverlaySurfaceView` 自渲染 HDR；capable+关→SDR 光晕。
- **理由**：保留 HDR 光晕视觉（用户选 accept-risk），同时关闭可降功耗。复用 `UnifiedInteractiveChromeState`/`UnifiedInteractiveChromePhysics`（mem-070/079）。
- **替代**：光晕全走 SDR（砍 HDR）——用户选保留；否决。光晕走 Compose ExtendedSrgb peak>1——主窗口回 SDR 后被 clamp，无效；否决。

### D4：HDR 图片全屏切窗口 colorMode（Phase 3）
- **选择**：全屏图片屏检测 `hasGainmap()` → 切 `window.colorMode = COLOR_MODE_HDR`，退出切回 `COLOR_MODE_DEFAULT`；Coil 保留 Gainmap，HDR 源禁用 RGB_565，扩展 heic/avif/jpeg_r MIME。
- **理由**：Ultra HDR 官方路径要求窗口 HDR；全屏是独占场景，dimming 副作用只影响该屏自身。per-layer Ultra HDR 需 AGSL 自渲染，工程量过大，全屏不值得。
- **替代**：全屏也用 SurfaceView 自渲染——工程量与收益不匹配；否决。

### D5：HDR 图片正文内联局部 HDR（Phase 4，最难）
- **选择**：新增 `HdrImageSurfaceView`（`AndroidView{SurfaceView}` + AGSL gainmap 合成），`ArticleImageBlockContent` HDR 源走该路径，SDR 源走原 Compose Image。
- **理由**：用户明确要求正文内联 HDR 图片局部 HDR。per-layer 走 `HdrLayerController`（API 34/35）。API < 34 降级 SDR。
- **替代**：正文内联只 SDR（全屏才 HDR）——用户选保留；否决。
- **风险**：SurfaceView 在 LazyColumn 打洞/滚动复用/gainmap 解码性能；POC 验证。

### D6：HDR 视频全屏 SurfaceView + 窗口 HDR（Phase 2A）
- **选择**：`VideoPlayerActivity` Manifest `colorMode=hdr` + 运行时切；新增 `exo_player_surface_view.xml`（`surface_type=surface_view`）；ExoPlayer 默认 `HDR_MODE_KEEP_HDR` 自动 passthrough。
- **理由**：全屏独占，窗口 HDR dimming 只影响该屏；SurfaceView 是 HDR 视频唯一载体。
- **替代**：保留 TextureView——强制 SDR；否决。

### D7：HDR 视频正文内联 SurfaceView + per-layer（Phase 2B）
- **选择**：`VideoBlockView` 内联改 SurfaceView；叠层重构（封面独立 SurfaceView `setZOrderMediaOverlay` 或视频 `setZOrderOnTop` + 蒙层下沉 Compose）；`HdrLayerController` 调 per-layer HDR；ExoPlayer `Format.colorInfo` 检测 HDR；`ActiveVideoPlayerCoordinator` 协调 Surface 类型与 HDR 生命周期。
- **理由**：用户明确要求内联 HDR 视频局部 HDR。主窗口保持 SDR，per-layer API 让视频 layer HDR。
- **替代**：内联保留 TextureView（SDR）——用户选保留；否决。
- **风险**：叠层重构可能触发 ANR 回归（mem-098）；POC 验证。

### D8：HDR 能力检测 + per-layer API 封装
- **选择**：`HdrCapabilitiesRepository`（`Display.Mode.supportedHdrTypes` API 34+ 降级 `getHdrCapabilities` + `getHdrSdrRatio`）；`HdrLayerController`（`setDesiredHdrHeadroom` API 35 / `setExtendedRangeBrightness` API 34 降级）。
- **理由**：统一 HDR 能力与 per-layer 控制入口，供光晕/图片/视频复用；降级路径集中。

### D9：版本 1.4.7.08 → 1.4.7.09
- **选择**：`app/build.gradle.kts` versionCode 14708→14709、versionName 1.4.7.08→1.4.7.09（用户 INIT 已授权）。

### D10：迁移前置——main 未提交改动先提交（CEO 审计 `commit-main-first`）
- **选择**：切 `feature/local-hdr-1.4.7.09` 前，先把 main 当前 12 个未提交文件（ArticleContentEngine/FeedRepository/WebScraper 等，与 HDR 无关）提交到 main，确保 main 干净再切分支。
- **理由**：直接 `git checkout -b` 会把未提交改动带到 feature 分支，污染 HDR change 边界、混淆验收。
- **替代**：stash 后切分支（HDR 合并后再 pop）—— stash 跨分支易丢失且用户需记得恢复；否决。带进 feature 分支——污染 change；否决。

### D11：非 HDR 设备开关可见性——始终显示 + 置灰禁用（CEO 审计 `always-show-disabled`）
- **选择**：HDR 显示开关卡片始终显示；非 HDR 设备（`HdrCapabilitiesRepository.isHdrCapable() == false`）上 `UnifiedSwitch` 置灰禁用（`enabled = false`），副标题替换为「本设备不支持 HDR 显示。」
- **理由**：用户可感知该功能存在但本设备不支持，避免「开了无效果」的困惑；对齐 mem-039 顶层注入范式，开关卡片始终在液态玻璃卡片组内。
- **替代**：非 HDR 设备隐藏卡片——用户不知道该功能存在；否决。始终显示且可点（非 HDR 设备开了无效果）——误导；否决。

### D12：HDR 开关切换瞬间——立即重建当前 HDR SurfaceView 为 SDR（CEO 审计 `rebuild-immediately`）
- **选择**：`LocalHdrDisplayEnabled` 变化时，正在显示的 HDR SurfaceView（光晕 overlay / HDR 图片 / HDR 视频）立即重组重建为 SDR 路径；HDR SurfaceView Composable 用 `key(hdrDisplayEnabled)` 包裹触发重建。
- **理由**：用户预期切换即时生效；接受短暂闪烁（重建瞬间）。跨 Surface 淡入淡出工程量过大且 SurfaceView 不支持 alpha 渐变。
- **替代**：切换只影响下次进入该场景（当前 HDR 不中断）——用户预期即时生效；否决。HDR 淡出再 SDR 淡入——跨 Surface 复杂、SurfaceView 无 alpha；否决。

### D13：画廊混合 HDR/SDR——逐张切 colorMode + 技术弱化闪烁（CEO 审计 `per-image-toggle`）
- **选择**：`ArticleFullscreenGallery` 逐张切 `window.colorMode`——当前图为 HDR 切 `COLOR_MODE_HDR`，滑到 SDR 图切回 `COLOR_MODE_DEFAULT`；弱化闪烁：切换前预切（滑动 settled 前提前切）+ 切换瞬间 280ms `UnifiedEnterTransition` 淡入淡出遮罩 + 避免 colorMode 切换与图片解码同帧。
- **理由**：HDR 图在 HDR 窗口下正确显示、SDR 图在 SDR 窗口下不被 dimming；逐张切保证每张图都在正确窗口模式。单图全屏（非画廊）按 D4 原路径。
- **替代**：画廊内任一 HDR 就整画廊切 HDR——SDR 图被 dimming 变暗；否决。画廊始终 SDR 仅单图全屏切 HDR——画廊内 HDR 图无法 HDR 显示；否决。画廊内 HDR 图走 SurfaceView per-layer——工程量过大；否决。

### D14：POC 不通——逐个 Ask 用户决策（CEO 审计 `ask-per-poc`）
- **选择**：Phase 2B/4/5 的 POC 验证若不通，停下 Ask 用户逐个决策，选项为「降级 SDR 仍交付 / defer 到下版本 / 换方案」。
- **理由**：每个 POC 失败的根因与影响不同，不预设统一策略；用户决策保留控制权。记录到 memory-candidates。
- **替代**：统一降级 SDR——可能掩盖可换方案的 case；否决。统一 defer——可能错过可降级交付的 case；否决。

### D15：HDR 相关测试策略——Robolectric ShadowSurfaceView（eng 审计 `add-robolectric`）
- **选择**：`HdrImageSurfaceViewTest`/`HdrLayerControllerTest`/光晕 overlay 测试用 Robolectric `ShadowSurfaceView`（项目已有 `org.robolectric:robolectric:4.14.1`）测 Surface 生命周期（`surfaceCreated`/`surfaceDestroyed`）+ per-layer HDR API 调用时机（mock `SurfaceControl.Transaction`，断言 `setDesiredHdrHeadroom`/`setExtendedRangeBrightness` 调用）；`HdrImageDetectorTest`/`HdrCapabilitiesRepositoryTest` 测纯逻辑；实际 HDR 像素渲染靠 manual-qa。
- **理由**：SurfaceView/AGSL 实际渲染在单测难验证、本项目禁 androidTest；Robolectric 可覆盖 Surface 生命周期与 API 调用时机的逻辑层，渲染层靠真机。对齐项目现有 Robolectric 单测范式。
- **替代**：单测只测纯逻辑 + 渲染全靠 manual-qa——Surface 生命周期与 API 调用时机无回归保护；否决。

## Risks / Trade-offs

| Risk | Mitigation |
|---|---|
| per-layer HDR 是否真不触发整屏 dimming（核心假设未验证） | Phase 5 POC 真机验证；不通则光晕降级 SDR（D3 已留退路） |
| SurfaceView 在 LazyColumn 打洞/滚动复用/gainmap 解码性能 | Phase 4 POC；必要时用 setZOrderMediaOverlay；Coil 缓存 gainmap 解码结果 |
| AGSL gainmap 合成与系统 ImageView 渲染不一致（OEM 差异） | 多设备验证；参考官方 gainmap 公式；不一致则全屏走 D4 窗口路径 |
| 光晕 overlay 跨 Surface 同步跟手动画 | 复用 UnifiedInteractiveChromeState；POC 验证帧对齐；不通则 D3 降级 SDR |
| 内联视频叠层重构 ANR 回归（mem-098） | 跑 ANR 四册死断言；POC 验证；不通则 2B defer |
| HDR 开关切换瞬间平滑降级（重建 Surface/闪烁） | 切换时延迟重建；验收 |
| 非 HDR 设备开关可见性（Phase 0 始终显示 vs Phase 4 capable 门控） | Phase 0 始终显示（开了无副作用），Phase 4 加 capable 门控 |
| WebView 视频 HDR 不可控误导 | README 说明开关对 WebView 无效 |
| 截图 HDR 仍变 SDR | README 说明官方限制 |
| 切窗口 colorMode 闪烁 | 进入前预切；验收 |

## Migration Plan

- **分支**：从 main 切 `feature/local-hdr-1.4.7.09`，各 Phase 在该分支提交，验收通过后用户本人合并 main。
- **Phase 顺序**：Phase 0（开关+门控）→ Phase 1（主窗口回 SDR）→ Phase 2A（HDR 视频全屏）→ Phase 3（HDR 图片全屏）→ Phase 2B（内联 HDR 视频，POC 后）→ Phase 4（正文内联 HDR 图片，POC 后）→ Phase 5（光晕 overlay，POC 后）。
- **回滚**：每个 Phase 独立可回滚（仅回滚该 Phase 提交，需用户本轮书面授权）；Phase 4/5 POC 不通则该 Phase 降级 SDR 或 defer，不阻塞前序 Phase。
- **降级**：API < 34（Gainmap）/ < 35（per-layer headroom）或非 HDR 屏 → 全部 SDR；HDR 开关关 → 全部 SDR。

## Open Questions

- per-layer HDR 是否真不触发整屏 dimming（Phase 5 POC 验证）
- AGSL gainmap 合成与系统 ImageView 渲染一致性（多设备）
- 内联 HDR 视频嵌套块无 listState 场景 SurfaceView 可用性
- ~~HDR 图片全屏画廊混合 HDR/SDR 切 colorMode 策略~~（已决策 D13：逐张切 + 弱化闪烁）
- ~~HDR 开关切换瞬间平滑降级方案~~（已决策 D12：立即重建为 SDR，接受短暂闪烁）
- ~~Phase 4/5 POC 不通时的降级/defer 决策点~~（已决策 D14：逐个 Ask 用户）

## 统一审计报告
> 分支：main（审计阶段；切分支见 D10） | 更新：2026-07-17T16:55+08:00

### 一句话结论
plan 整体可实施，经 CEO + 2B-a + eng 审计补 6 项决策（D10-D15）后，VERDICT 为「可实施（含 POC 不通待决策点）」；前置阻塞是 main 未提交改动需先提交再切分支。

### 阶段状态（表）

| 阶段 | 状态 | 说明 |
|------|------|------|
| 0A office-hours | SKIP | 问题陈述清晰（proposal Why 充分），无需澄清 |
| 0B health | DONE | 工具链检测：Android lint + 409 单测 + Robolectric 4.14.1 + scripts/*.sh；无 detekt/ktlint/shellcheck 专用工具。Phase 4 plan 审计阶段不跑全量 gradle（留 Phase 6 QA），基线为工具链检测 + 项目成熟度推断（101 memory、ANR 四册回归单测、TDD 流程）→ 保守基线 7.5/10。建议：①本次 HDR change 引入 Robolectric SurfaceView 测试后补 detekt 规则防 HDR 路径 `!!`；②AGSL shader 与 per-layer API 调用加日志便于真机排查；③HDR 开关切换重建路径加单测防回归 |
| 1 CEO | DONE | Step0 审计：0A 问题对（整窗 HDR dimming 是根因，局部 HDR 是正解）、0B 复用对齐 mem（UnifiedInteractiveChromePhysics/LiquidGlassSettingsDataStore 范式/ArticleImageBlockContent 入口）、0C 12 月理想态=全场景局部 HDR + 开关可控，本 plan 朝该态移动。surfaced 5 项决策（D10-D14）已 Ask 落地 |
| 2A design-consultation | SKIP | 已有 DESIGN.md |
| 2B-a plan-design-review（文字） | DONE | 本次 UI 变化仅一张 HDR 开关卡片（复用液态玻璃卡片组范式）。评分：IA 8/10、Visual Hierarchy 8/10、Copy 7→9/10（补非 HDR 设备置灰态文案）、Interaction 7→9/10（补置灰态）、Accessibility 6→9/10（补 UnifiedSwitch contentDescription）、Consistency 9/10、Edge cases 8/10。补全已写入 tasks 2.7 |
| 2B-b 视觉定稿 | SKIP | 用户 STOP_3 选 `visual-review-no`；本次 UI 变化极小 + HDR 视觉真机才能体现，mockup 无价值 |
| 3 eng-review | DONE | 架构/质量/测试/性能审计：①测试策略补 Robolectric ShadowSurfaceView（D15，项目已有依赖）；②Coil 保留 gainmap 配置补全（tasks 6.2）；③HdrLayerController Surface 生命周期绑定补全（tasks 7.4）；④AGSL gainmap 公式参考补全（tasks 7.6）。plan 可实施 |
| 4 investigate | SKIP | 本次是架构改造非 bug 根因 |

### 你已确认的决定
- D10 `commit-main-first`：main 未提交改动先提交再切分支
- D11 `always-show-disabled`：非 HDR 设备开关置灰禁用 + 副标题「本设备不支持 HDR 显示。」
- D12 `rebuild-immediately`：开关切换立即重建当前 HDR SurfaceView 为 SDR，接受短暂闪烁
- D13 `per-image-toggle`：画廊逐张切 colorMode + 技术弱化闪烁
- D14 `ask-per-poc`：POC 不通逐个 Ask 用户决策
- D15 `add-robolectric`：Robolectric ShadowSurfaceView 测 Surface 生命周期 + per-layer HDR 调用

### 待你决定
- 本关无待决策项（D10-D15 已确认；POC 不通的逐个决策留 Phase 2B/4/5 POC 时）

### 专业修改摘要
- tasks.md：1.0 迁移前置；2.7 非 HDR 设备置灰 + contentDescription；2.8 开关切换重建；5.10/7.10/8.7 POC 不通 Ask；6.1 画廊逐张切 + 弱化闪烁；6.2 Coil 保留 gainmap 配置；7.4 Surface 生命周期绑定；7.6 AGSL gainmap 公式参考；7.8/8.5 Robolectric 测试策略
- design.md：补 D10-D15；Open Questions 划掉 3 项已决策

### 明确不做（NOT in scope）
- WebView 视频 HDR（Chromium 决定，README 说明）
- 截图 HDR 保持（官方限制，README 说明）
- API < 34 设备 HDR 显示（降级 SDR）
- chip 边距/按压形变/液态玻璃方案 B/C 既有铁律值改动
- 旋转相关（mem-105/106/112）改动
- detekt/ktlint/shellcheck 专用工具引入（本次仅用现有 Android lint + Robolectric）

**Memory 合规：PASS**（plan 对齐 mem-039/070/031/053/076/079/056/083/005/043；D12 重建为 SDR 是用户开关降级非为 ANR 降视觉，不触 mem-076）

**VERDICT: 可实施（前置：D10 main 先提交；POC 不通留 D14 逐个 Ask 决策点）**
