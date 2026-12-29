# STOP_4 全文 — v14810-system-fixes

## 审计方式

四路并行：① 方案一致性（CEO 视角）② 工程可行性对照真实代码 ③ 8 个 bug 根因逐条代码复核 ④ 界面规格对照 UI 铁律。另跑 debug+release 编译基线（BUILD SUCCESSFUL）。

## 关键发现与处置

### 已修入方案（事实性修正）

1. **bug5 假设②证伪**：导入后并非「blanket 清封面缓存态」，实际只清失败 URL；真正问题是导入键对齐 + backfill 强制下载。design D5 已改。
2. **bug6「改设置不触发」证伪**：有调度但被 90s 节流域迟；「导入不触发」属实。tasks 5.4 补「缩短调度链」。
3. **bug1 路径修正**：画像前台卡不经队列 worker；两条路径都停「加载模型中」；补报「生成中」必须条件化（不冲掉细阶段）；「缓冲中」覆写路径纳入。
4. **m3 1.4.0 兼容性**：`contentWindowInsets` 须传 lambda；decorFits 对齐是 no-op。design D3 已改。
5. **双语义拆分**：`notifyRepositoryCoverWarmed` 混用「网络成功/仓库命中」，新增 tasks 5.5 先拆语义。
6. **治理文档路径统一**：`openspec/changes/v14810-system-fixes/docs/`。
7. **规格补内容**：LiveUpdate 文案/icon 契约入 spec；清理卡片形式（UnifiedCardRow+确认弹窗+反馈）入 spec；圆角回落值与直角屏边界入 spec；时间轴色板拍板（12 色+stageId 映射）；「界面显示」组内顺序与开关不动声明入 spec。

### 审计结论

- 一致性：19+2 项诉求全部有 规格/任务/决策 三件套落点。
- 冲突：与 UI 铁律零硬冲突。
- 根因：8 bug 中 6 证实、2 部分证伪（已修正）、bug4 平台行为待真机。
- 单测可写性：绝大多数可纯函数/守卫/robolectric；仅 insets 实效、手势端到端、OEM 权限、性能验收须真机。
- 新性能风险：同步 warm 禁主线程读盘、force 调度联动限流（已入方案）；isFullText 预取媒体与防发热冲突（待决策）。

## 规格检查

审计后重跑 `openspec validate --strict`：passed。

## 待决策（4 项）

1. isFullText 文章离线预取媒体 vs 防发热
2. 圆角老系统回落值
3. 「界面显示」组内顺序
4. 时间轴色板方案
