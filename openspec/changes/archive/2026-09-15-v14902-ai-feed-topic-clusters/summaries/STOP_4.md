# STOP_4 — 审方案摘要

**change**：`v14902-ai-feed-topic-clusters`  
**phase**：4  
**state**：`openspec/changes/v14902-ai-feed-topic-clusters/.req-deliver-state.json`  
**分支**：`req/v14902-ai-feed-topic-clusters`

## 一句话

方案可以按「先抽协调器和统一集合卡再接线」落地。审查里加进来的组标题面板、关注、篇数、异常已读/忽略、集合大图钻玻璃都已写进方案。结论：**可实施**。

## VERDICT

可实施

## 规格真改动

立项时约 26 条新增。审查回写后再增：组标题面板定位、关注、篇数、异常已读/忽略、集合大图钻玻璃、对应命令与迁移说明。无整段删除、无改名。

## 已确认（只列生效）

- 安卓；不出图
- 先抽分组协调器和统一集合卡，再接到同一棵首页树
- 组标题可点：拉开面板列出全部可见组名和组数；点一项收起并用现有列表滑动定位；大图和行仍开对应资讯；不新开主题页
- 组标题旁篇数（筛后可见篇数）和一键关注；关注写入既有关注，名=堆议题名
- 不做集合收起展开
- 异常可标已读或忽略
- 横屏集合大图左滑也须同卡钻进已有侧栏玻璃
- 手动重跑放在顶栏筛选行；关注钮放在每一堆组标题旁
- 其余挑刺结论仍在：全部首页进堆、第一次默认普通列表、同一次起名、筛空藏堆、不关玻璃、完整命令目录

旧「组标题本版不可点」已被组标题面板这条覆盖。大图和行开文仍然成立。

## 待决定

过关：方案审完了，下一步做什么？

- 可以，准备开始写代码（建议）
- 审计结论要改
- 只改待办清单
- 先停，这次不做了

不出图，不再问谁来截底图。

## 审查段

| 段 | 状态 |
|---|---|
| 问题澄清 | 跳过 |
| 代码健康 | DONE（用户授权清 lint 后：0 错 0 警；全量单测 3653 通过） |
| 产品视角 | DONE |
| 设计规范 | 跳过 |
| 界面文字 | DONE |
| 工程实现 | DONE |
| 根因 | 跳过 |
| 出图 | 跳过（已选不出图） |

## 代码健康基线

lint 已清零（0 错 / 0 警，`lint-results-release.txt` = `No issues found.`；`BUILD SUCCESSFUL in 1m 23s`）。清债：播客 Media3 改 `androidx.annotation.OptIn`；迁移水印走 `commitMigrationWatermark()`；可用空间走 `StorageManager.getAllocatableBytes`。全量单测强制重跑：3653 通过、0 失败。综合 10。编译缓存不得再当健康证明。集合需求未开工。

## 视觉预览

- `visual_preview.enabled`：**false**
- `visual_preview.approved`：**false**
- approved 文件：无

## 回写了哪些方案文件

- `proposal.md`：扩范围与命令
- `design.md`：D7–D10、架构分层、健康基线、统一审计报告
- `tasks.md`：第 9 组 + 修正标题/重跑/命令任务
- 规格：`home-ai-feed-topic-clusters`、`landscape-summary-pager-under-rail`、`app-cli-command-catalog`、`app-cli-product-sync`、`version-aware-data-migration`

## 明确不做

集合收起展开；主题详情页；单独来源数；第二棵资讯树；关玻璃/关回弹/按压只铺色；改 chip 边距；改底栏岛与目录滑条。

## Memory 合规

PASS。已对照方案 C、禁新增采样层、同卡钻玻璃、面板 OverlayCaptureStack、关注走既有主题仓库、页面不直读总容器、命令开关只拨一次。无 override。
