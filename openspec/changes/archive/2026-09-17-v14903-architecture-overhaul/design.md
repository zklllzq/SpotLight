---
surface: android-native
req-deliver-change: v14903-architecture-overhaul
version-bump-authorized: true
visual-preview-enabled: false
---

# Design — v14903-architecture-overhaul

## Context

见 `proposal.md` Why。现网五个万能类行数与审计时一致。`AppShellNavigationViewModel` 与 `JsonPreferenceStore` 尚未落地。`PanelCoordinatorViewModel` 已在 `ui/panel/`。权威施工顺序见仓库 `.cursor/plans/lightspot-architecture-overhaul.plan.md`。本 design 只定怎么搬，不另起范围。

## Goals / Non-Goals

**Goals:**

- 三个 Activity 级所有者 + AppContainer 装配图 + 构造注入。
- 搬家不重写：阶段 0 快照锁开文章 / 搜索 / 分流等可感知路径。
- 旋转包对照切分支前主线安装；用户可见表现不变。
- 七阶段都完成后再写入 1.4.9.03。

**Non-Goals:**

- 不上 Hilt/Koin、Room、Compose Navigation。
- 不降玻璃/形变/边距。
- 不把面板、搜索框、播客播放中、AI 分流模式纳入杀掉恢复硬验收。
- 不执行 TopicWatchlistAnalysisRunner；不动 rust-lightspot / tts_deps+qnn_htp_bridge（登记为本版非目标）。
- 阶段 3b 渲染 4→2 可选，不挡 1.4.9.03 除非本阶段已开工。

## Decisions

### D1 手写 Dependencies，不上框架

- **选择**：`*Dependencies` 数据类 + Factory，字段 ≤15，lazy/provider 保持冷启动语义。
- **不选**：Hilt/Koin。

### D2 版本号在七阶段之后

- **选择**：gradle 的 1.4.9.03 / 14903 只在阶段 6 完成且真机套餐通过后写。中途包仍用 1.4.9.02。
- **不选**：每阶段合入就 bump。

### D3 旋转基线 = 切分支前的主线安装

- **选择**：用进入 `req/v14903-architecture-overhaul` 之前主线上的 1.4.9.02 安装录 lsctl「旋转与记忆」包。合并前逐条一致。
- **不选**：以本分支相对审计 commit 现装为准。

### D4 快照锁人能感觉到的路径

- **选择**：阶段 0 characterization 覆盖开文章、搜索、分流（及后续阶段点名的播控/导入）。源码守卫是加锁，不是替代。
- **不选**：只锁行数和禁止直读。

### D5 杀掉恢复硬清单

- **选择**：Tab / 设置子页 / 子栈 / 文章 / 滚动走导航所有者 SavedStateHandle。
- **不选**：本版硬验收面板、搜索框、播客播放中、AI 分流模式。

### D6 合设置树，改 spec 不改可见旋转

- **选择**：竖屏设置 L2 接入已有 `SettingsL2Content`。mem-109 字面「禁止合并组合树」改为「可见行为不变 + 场景包」。
- **不选**：继续维护两套设置 L2 可见性块。

### D7 命名七后缀

- **选择**：Runner / Coordinator / Scheduler / Policy·Gate / Store / Repository / Engine。plan 里残留 UseCase 名一律 Coordinator 或 Policy。禁新 Helper/Manager/Util。
- **不选**：引入 UseCase 层。

### D8 每阶段独立 tag，目录跟手改

- **选择**：阶段结束 squash+tag；能点的面与 CliCatalog 同一批。
- **不选**：七阶段做完再补目录。

### D9 unified 收敛不改采样矩阵

- **选择**：同族单入口；不合并 Page/Host/TopBar/画廊/岛/滑条的 LayerBackdrop；岛兄弟叠放保持。
- **不选**：为瘦文件合并采源。

### D10 图片阶段 3 收判定，3b 才合并渲染

- **选择**：exists/warm/hdrCapable/sidecar 四判定进 `ArticleImagePipeline`；渲染 4→2 独立为 3b。
- **不选**：本版把渲染合并绑死为 P0。

## Risks / Trade-offs

| 风险 | 缓解 |
|------|------|
| 搬家改掉可感知行为 | D4 快照；红测先修；每阶段装机 5 分钟 |
| 合设置树导致旋转漂 | D3 主线基线；D6 场景包为定义 |
| 中途 bump 误导发版 | D2 版本字段放最后 |
| 文件仍超 15 个依赖字段 | 超出即再拆，不扩七阶段范围则本阶段内拆到 ≤15 |
| ANR 时想降玻璃 | 禁止；只架构修（mem-076） |

## 项目记忆合规

与 `proposal.md` 同表。design 步骤不得违反 mem-076/003/109/034/042/231。阶段 1 合树是已声明的 spec 修订，不是静默覆盖 mem-109。

## Migration Plan

- 阶段 3：PodcastEntry 进度 → PositionStore（已有值不覆盖）+ 诊断事件。
- 阶段 6：OnDeviceLlm 设置/运行时拆库；导入 schemaVersion 分派；旧 zip fixture。
- 1.4.9.03 声明有存储变化。阶段 3/6 必须从 1.4.9.02 升级安装验收。

## Open Questions

无。形态已确认为安卓手机；本 change 跳过视觉 mockup 审阅。
