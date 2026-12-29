# STOP_1 全文 — v15104-study-habit-usage

## 阶段状态

phase=1 / change=`v15104-study-habit-usage` / state=`openspec/changes/v15104-study-habit-usage/.req-deliver-state.json`

分支：`req/v15104-study-habit-usage`（本技能创建）。当前包 `1.5.1.03` / `15103`；目标版本已记录 `1.5.3.04` / `15304`，本关未改版本字段。

## 探索摘要

书房主列表目前没有统一顶栏，列表从状态栏下 16dp 起。聚光、听见已有 `UnifiedTopBar`，但都没有副标题槽。累计使用时长仓库里没有现成存储。

「我的习惯」在「大模型与推理」组末，是普通一行入口；页内只有画像，没有阅读洞察。「阅读洞察」只在调试包出现，正式包按规格隐藏。它背后不是单一能力，而是能力管理里的合并行「AI 回顾与认知洞察」（读后回顾、认知地图、兴趣漂移）。画像 Runner 现在不会跑这三项。

设计稿 `#s-habit`：习惯页顶上画像结论，下面阅读洞察（本周/上周/近 30 天、主题占比、漂移与盲点），再往下才是现有画像明细。书房第一项是极光卡，不是一行设置。设计稿书房副标题是「你的光谱」，与用户要求的使用时长不一致。设计稿还重排了整页书房；用户本轮没有点名那些重排。

graphify：exists。query 收到 UnifiedTopBar、SettingsScreen、MyAiProfileScreen、PodcastScreen、AiCapabilitySettings。
investigator：skipped（无 cavecrew-investigator；explore 子代理 + 锚点核对）。

## 核心问题 / 约束 / 风险

- 问题：书房缺顶栏和时长；习惯与洞察分页；洞察生成不跟画像走。
- 约束：覆盖安装不丢时长；统一顶栏与展示文案入口；未点名入口保持现状；阅读洞察正式包可见性受现行规格限制；设计变更未点名项不做。
- 风险：范围滑进整页书房重排；时长进位与起算点不清；三个子能力如何并进画像；正式包是否露出洞察。

## 建议

- change：`v15104-study-habit-usage`（书房顶栏、使用时长与我的习惯）
- surface：待用户确认（产品是手机 App）
- 产品方向：只做本轮点名的顶栏、时长、习惯页吸纳、入口第一项与入口内容；书房其余重排先不动
- 下一步：去挑需求漏洞

## 未决问题（当前生效）

1. 产品形态
2. 阅读洞察并进我的习惯后，正式包要不要也能看到
3. 书房顶栏副标题是否就是累计使用时长（不用设计稿「你的光谱」）
4. 使用时长怎么进位：「天」和「日」是否同一档；满多少进一个月
5. 老用户没有历史时长时，从这次升级起算，还是显示尚未累计
6. 使用时长是否只算打开着看的时间
7. 书房第一项是否做成设计稿极光卡
8. 书房其余重排（数字卡、引擎仪表）这次做不做
9. 能力管理拿掉的是整行「AI 回顾与认知洞察」，还是只拿掉阅读洞察相关开关
10. 原来的阅读洞察独立页：删掉，还是打开后转到我的习惯
11. 点「重新生成」时，阅读洞察是否跟画像一起重跑

## 拟写入的文件路径

不写方案文件。

## 产出路径

- `openspec/changes/v15104-study-habit-usage/explore-notes.md`
- `openspec/changes/v15104-study-habit-usage/summaries/STOP_1.md`
- `openspec/changes/v15104-study-habit-usage/.req-deliver-state.json`
