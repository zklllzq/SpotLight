---
type: Session Memory Digest
title: Session — v15104-study-habit-usage
description: Phase artifact (session-memory-digest.md) for change v15104-study-habit-usage.
tags: [req-to-deliver, memory, phase-7, v15104-study-habit-usage]
timestamp: 2026-12-24T02:38:08Z
change: v15104-study-habit-usage
---
# Session Memory Digest

## 整段会话做了什么

本 change 从 2026-12-23 凌晨开工。用户最初写版本 1.5.3.04 / 15304，后来改正为 1.5.1.04 / 15104，分支和目录一并改名。需求是书房主列表挂统一顶栏并显示累计使用时长，我的习惯吸纳阅读洞察并挪到书房第一项。

探索后按阶段拍板：不要「月」；计时只覆盖前台、后台出声播客、推理正在跑、预向量化正在跑；杀进程只用上次已存时长；数字用里程表滚动、单位变化淡入淡出；正式包在习惯页看到洞察；删掉独立页和旧命令；导入导出带时长，有则叠加、无则保留本机；先补四个待建守卫再改书房。用户还锁了四条硬边界：架构约束、产品做完、主线程优化不劣化、玻璃与高动态层不新增不破坏。用户选择不要出图。

实现按任务清单做完，并写上版本与 README、UPGRADE。随后多轮真机：摘要卡和习惯页对设计稿、极光过渡、半截短语、Embedding/Main 校验、动态形状文案、异常组外链标题、不感兴趣向量统计和导入导出。用户书面禁止改卡片圆角，也禁止因脚本失败改 CLI。审计未提交改动时不得改已验收表现。基线走查多次失败后重写脚本选点，后来走通；刷新基线后装正式包并跑冷启动。用户确认真机看过、这版没问题，并选择把规格写进正式文档再归档。

SearchConversations 里「我的习惯」另有设计稿合并会话，不属于本 change 实现。其它会话只是状态里出现过本分支名，没有本需求正文。本会话 transcript 覆盖从立项到收尾。

## 踩坑与回退

习惯页和摘要卡来回多轮：没对设计稿、摘要卡塞进画像长文、高度不跟内容、全黑、过渡发黑、擅自改圆角。用户怒斥后按设计稿和已验收表现收回。过渡底色必须保持极光。

阅读洞察分类、漂移、盲点曾把标题切成「追觅回应供应商欠」。后来统一成完整短语，最多 16 字，写不下就不用。

Embedding 校验被后台让路报成加载失败；Main 校验在内存不够走 CPU 时仍把能推理的模型报失败。校验是用户主动操作，不能走后台让路门控。动态形状未完成时，成功提示不再加那一句。

不感兴趣向量统计曾为 0，独立向量库也没进导入导出。后来计入独立库并接入个人配置。

基线走查失败后曾改 CLI 点击和到达判定。用户书面禁止。最终只改脚本选点和步骤，禁止 0.12 碎步滑动。

审计未提交改动时不得改滑块、菜单、面板、HDR、换场等已验收表现。

## 真机与单测债务

设备 PMA120。最后一次调试包 `versionName=1.5.1.04-debug`，`lastUpdateTime=2026-12-24 10:28:51`。正式包今日已装，`reason=install-dm`。冷启动 10 次 HomeReady 中位约 182.5 ms。

收尾前全量 release 单测 5411 通过。调试构建和发布构建错误 0、警告 0。用户选「我已经在真机上看过了，没问题」。规格按最终行为写回后归档，本单 valid；历史上另有 8 份旧归档 tasks 未勾完，不挡本单。

## 建议写入 memory 的候选

- 阅读洞察分类、漂移、盲点的点名必须是完整短语，最多 16 字，写不下就不用，禁止截半截。归类：实现陷阱。scene: reading-insight-complete-phrase。confidence: high。
- 习惯页和书房摘要卡过渡保持极光底色；用户没要求时不得改统一卡片圆角。归类：用户强调。scene: habit-card-aurora-no-radius。confidence: high。
- 书房摘要卡上的本周读过、平均深度、盲点和主题占比必须与习惯页选「本周」同一套计算。归类：实现陷阱。scene: habit-summary-week-metrics。confidence: high。
- 设置页校验是用户主动操作，不得走后台让路门控，否则会被报成加载失败。归类：实现陷阱。scene: embedding-validate-no-yield。confidence: high。
- 不感兴趣向量在独立库里；习惯页统计和配置导入导出都必须带上，不能只看主向量库。归类：实现陷阱。scene: not-interested-vector-export。confidence: high。
- 异常组外部证据卡标题只留报纸或网页标题，不得把记者署名和正文粘进去。归类：实现陷阱。scene: anomaly-evidence-title-byline。confidence: high。
- 基线走查失败只许改脚本选点和步骤；禁止为迁就脚本改 CLI。走查禁止 0.12 碎步滑动，选点必须看观察里的可点区域。归类：测试与验证。scene: walk-real-targets。confidence: high。与 mem-312 同域，合并进来源并补本版口径。
- 使用时长只在前台、后台出声播客、推理正在跑、预向量化正在跑时累计；排队、暂停、播完不算。归类：架构锚点。scene: usage-duration-count-states。confidence: high。
