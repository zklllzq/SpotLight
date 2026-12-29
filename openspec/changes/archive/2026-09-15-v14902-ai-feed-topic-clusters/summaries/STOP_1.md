# STOP_1 — 探索摘要（补全命令目录后）

**change**：`v14902-ai-feed-topic-clusters`  
**phase**：1（仍未去挑漏洞）  
**state**：`openspec/changes/v14902-ai-feed-topic-clusters/.req-deliver-state.json`  
**explore-notes**：`openspec/changes/v14902-ai-feed-topic-clusters/explore-notes.md`

## 一句话

议题图文集合 + 横屏摘要钻玻璃，必须按现有规则做**完整命令目录**（能点的都有令、竖横链、观察、指南、套餐）；去掉分流卡后要删掉「重新分流」那条令。

## 核心问题 / 约束 / 风险

- 集合按附图议题名，不用现有粗分类；议题名怎么来还没拍板。
- 点大图/行进资讯；标题本版不可点。
- **命令不是可选项**：`CliProductSurface`/`CliCatalog` 同步；`home.inbox.triage` 变僵尸须删除；新模式钮要新令；开文仍走 hits 里的 `article.open`；连发只走 `lsctl serial`，不加 `journey.*`；大屏看左栏/右栏/leftover。
- 不得为命令做绿关玻璃或拆回弹。

## 已确认（只列生效）

未分类单独一块；点大图/行、标题不可点；筛选仍管集合内；记住模式；异常一条一块置顶；只自动跑分流；议题按实际主题；手机 App；不写方案草稿；**完整命令目录按规则必做**。

## 未决问题（当前生效）

1. 议题/事件名从哪来？（同一次分流写出 / 另跑一轮 / 你另说）
2. **过关：探索改完了（已补上命令目录），下一步做什么？**

## 拟写入文件

不写方案文件（已选先不写）。

## investigator / 记忆

- 本轮按 `app-cli-sync`、lightspot-cli skill、mem-246/248/249 把命令目录写成探索正文
- 未进下一阶段、未改应用代码
