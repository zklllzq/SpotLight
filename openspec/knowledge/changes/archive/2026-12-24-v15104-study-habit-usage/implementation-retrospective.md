---
type: Implementation Retrospective
title: Implementation — v15104-study-habit-usage
description: Phase artifact (implementation-retrospective.md) for change v15104-study-habit-usage.
tags: [req-to-deliver, implementation, phase-5, v15104-study-habit-usage]
timestamp: 2026-12-24T02:38:08Z
change: v15104-study-habit-usage
---
# Implementation Retrospective

## Bug 修复链

- 摘要卡 / 习惯页不符合设计稿 → 按稿重做极光卡、进出过渡、短结论；来回多轮（高度、间距、全黑、字体、底部改顶部、摘要卡数据对齐本周）。最终以用户书面 UPGRADE 与会话验收为准。勿再犯：没对设计稿和已验收表现，不得另起一套卡片。
- 阅读洞察短语半截（如「追觅回应供应商欠」）→ 分类、漂移、盲点共用完整短语，最多 16 字，写不下就不用。勿再犯：禁止截断半句话当标签。
- Embedding 校验闪红 → 后台让路不得报成加载失败。Main 校验按正常推理同一套后端；内存不够走 CPU 时不得把仍能推理的模型报失败。动态形状未完成时成功提示不再附加那一句。
- 异常组外部证据卡标题把报纸标题、记者署名和正文粘在一起 → 按同类外部链接标题规则修。
- 不感兴趣向量为 0、未进导入导出 → 独立向量库计入统计，并接入个人配置导入导出。
- Baseline 走查失败 → 只改脚本选点和步骤，禁止为脚本失败改 CLI。用户已书面禁止。

## 组件回归风险

- 习惯页 / 摘要卡改圆角会改已验收卡片外观。用户明确禁止改圆角。scene: habit-card-radius
- 审计未提交改动时改过已验收表现（滑块、菜单圆角、面板拖拽、HDR、换场）。审计只修架构。scene: audit-preserve-accepted
- 脚本失败后改 CLI 点击/到达判定。脚本问题只许动脚本。scene: no-cli-patch-for-script-failure

## 反复修改与试错

- 习惯页与摘要卡多轮「已测试」后仍偏离设计稿或已验收表现。勿再犯：每轮先对照设计稿、UPGRADE 和会话里用户说过可以的表现。
- 卡片曾被改成全黑、过渡中途发黑。勿再犯：过渡底色保持极光，不得另铺纯色。
- 补一篇曾打不开对应盲点内容，返回也没绑回入口卡。勿再犯：打开内容和返回落点都绑当前卡片。
- 新增界面文案未走统一排版。勿再犯：写死文案和非写死文案都走展示入口。

## 最终行为

- 书房主列表有统一顶栏，副标题为累计使用时长；计时只覆盖前台、后台出声播客、推理正在跑、预向量化正在跑。
- 我的习惯在书房第一项；未生成是一行入口，生成后换成极光摘要卡；阅读洞察并进习惯页，正式包可见。
- 独立阅读洞察页和旧命令已删除；旧入口当作没有这项。
- 版本 `1.5.1.04` / `15104`。README 与 UPGRADE 已写本版落地行为。
