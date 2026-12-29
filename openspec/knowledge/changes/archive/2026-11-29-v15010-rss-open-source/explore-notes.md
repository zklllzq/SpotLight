---
type: Explore Notes
title: Explore — v15010-rss-open-source
description: Phase 1 探索结论（req-to-deliver）。
tags: [req-to-deliver, explore, phase-1]
timestamp: 2026-11-26T18:45:00+08:00
change: v15010-rss-open-source
---

# 探索笔记

investigator: skipped。本会话没有指定的代码侦查子代理，改为直接查调用点。
graphify_bootstrap: exists。query 只命中三个无关节点（路由名），没有收敛到解析、弹窗、摘要卡、密钥。

## 范围

版本已由用户写明：1.5.0.10，versionCode 15010。现在工程里仍是 1.5.0.09 / 15009（`app/build.gradle.kts`，守卫 `ToolchainPinGuardTest` 锁着旧值）。过关实现前才改。

五件事都在这一项里：

1. RSS 读取能力补强，以已定方案 `rss_能力补强_bf3245c6.plan.md` 为准。
2. AI 摘要卡收起按钮离内容区底边、右边太近；展开按钮间距是对的。
3. 统一弹窗里的统一输入框，焦点后光标耳朵（实心圆环）被内容区底边截断。
4. 去掉内置 DeepSeek 与火山引擎密钥，代码清干净，只用用户自己填的。为推到 GitHub 个人仓库开源。
5. 重写 README 与 UPGRADE。UPGRADE 只留当前版本，以及 1.1、1.2、1.3、1.4 各一条历史总结。另写 GitHub 首页介绍。

## 代码事实

### RSS

- 解析：`app/src/main/java/com/xmankevin/lightspot/data/source/FeedRepositoryRssParse.kt`。RSS 2.0 与 Atom 手写。根节点只认 `rss` 和 `feed`。`source == "IT之家"` 才把正文图片地址写入 `imageUrls`。
- 方案已定且本轮不再改口径：现有解析为主；库只在根节点是 RDF，或 Atom 缺封面且原文有媒体标签时补；每个源都写 `imageUrls`；相对地址、抽正文门槛、添加源只在唯一一条时采用；订阅列表仍走个人配置 `rss_sources`，不做单独导入导出。
- 落盘图片地址上限已有 16 张：`FeedCacheItemsPersistence.kt`。封面预热张数不改。

### 摘要卡收起按钮

- `SummaryCardBodyBlocks.kt`：展开按钮只加 `expandButtonInset`（4.dp），贴在内容区右上。
- 收起按钮先加同样的 4.dp，再 `offset` 8.dp 向右、向下（`ExpandableContentMotion.expandButtonOffset`）。净效果比展开更贴底边和右边。
- 同类写法还在 `InferenceTaskDetailExecutionLog.kt`。改摘要卡时要核对这里会不会一起歪。

### 弹窗里的光标耳朵

- 耳朵在 `UnifiedTextField.kt` 的 `UnifiedTextFieldInLayerHandles`。
- 弹窗内容区 `UnifiedDialog.kt` 用 `FixedHeightVerticalScrollWithFadeEdge`，外层 `clipToBounds`。
- 记忆：不得为躲裁切改弹窗宽高或内容区尺寸（mem-077）。渐隐不得改回裁切内容层（mem-001）。输入框按压可以画出内容框，滚动正文不能画出框（mem-078）。修法应让耳朵画出裁切，而不是把弹窗加高。

### 内置密钥

- `app/build.gradle.kts` 约 99–113 行：DeepSeek 密钥、火山 TTS 的密钥、资源号、AppKey、AppId、AccessKey、实例号，属性空时都有写死的默认值，并打进 BuildConfig。
- 使用处：`DeepSeekDataStore.effectiveApiKey` 在用户没填时回退 `BuildConfig.DEEPSEEK_API_KEY`。`CloudLlmSettingsScreen` 对火山密钥同样回退 `BuildConfig.VOLC_ENGINE_TTS_API_KEY`。
- 守卫 `V15008DetailOptimizationsGuardTest` 仍要求部分文件出现 `BuildConfig.DEEPSEEK_API_KEY`。清密钥时要改这道守卫，不能留着强迫把密钥写回去。
- 笔记不抄密钥原文。

### 文档

- 根目录 `README.md`、`UPGRADE.md`。守卫要求 UPGRADE 当前版本行与 `app/build.gradle.kts` 一致。
- 用户要求历史大版本各压成一条。当前这一版仍须写全本版主题（mem-083：禁止把当前版写成空泛一句）。

## 需求分析报告：1.5.0.10

### 1. 问题定义

- 核心问题：RSS 认源和图片地址不完整；两处界面被裁切或贴边；仓库里写死了云服务密钥，不能原样公开。
- 来源：用户本条，外加已经拍板的 RSS 方案。
- 紧迫性：这一版就是要推到个人仓库开源，密钥必须先清掉。

### 2. 利益相关方

| 谁 | 诉求 |
|---|---|
| 使用的人 | 订阅更全、摘要和弹窗不被切、没填密钥时不要偷偷用别人的密钥 |
| 仓库主人 | 公开仓库里没有自己的密钥，首页介绍能看懂 |
| 以后看代码的人 | README 说明项目是什么，UPGRADE 能看出各大版本做了什么 |

### 3. 约束

- 不改玻璃采样层、不新开高动态绘制层、不降封面预热和列表重组。
- 弹窗尺寸不改。发布时间解析不改成 ICU。下载栈不改。
- 订阅导入导出不加第二套。
- 版本号只改用户写明的 1.5.0.10 / 15010。
- 行为改动先写失败测试再改实现。

### 4. 风险

| 风险 | 可能性 | 影响 | 应对 |
|---|---|---|---|
| 每个源都记图片地址后，刷新时要缓存的图变多 | 中 | 刷新更慢，但不改预热张数算法 | 沿用现有 16 张上限和现有收集路径 |
| 清密钥时漏掉火山的 AppId、AccessKey | 高 | 公开仓库仍泄露 | 见待确认：是否一并删除 |
| 收起按钮的偏移在推理详情里共用 | 中 | 只改摘要卡会漏，或误改另一处 | 先只对摘要卡对齐展开按钮的间距，另一处单独看 |
| 为耳朵裁切去加高弹窗 | 中 | 违反不得改弹窗尺寸 | 只让把手画出内容区裁切 |
| 历史 UPGRADE 压得太薄，当前版也写成一句 | 中 | 违反「当前版要写全」 | 历史各大版一条；1.5.0.10 写全本版五件事 |

### 5. 建议方向

- 方向 A：五项一次做完再公开。密钥、文档和功能一起，仓库推出去就是干净的。
- 方向 B：先清密钥和文档，RSS 与两处显示下一版。公开更快，但这一版功能不完整。用户本条把五项放在同一版，不建议拆。
- 方向 C：只改文档不改代码。公开仓库仍带密钥，不可接受。

### 6. 待确认问题

- 火山除 API Key 外，构建脚本里还有 AppId、AccessKey、资源号、实例号。开源时要不要一起删掉、改为只认用户填写？
- 本项做到仓库内容可公开。创建 GitHub 远程仓库和执行推送，是否包含在这一项里？

## 历史记忆核对

| 条目 | 结论 |
|---|---|
| mem-001 弹窗渐隐不裁内容层 | 已核对。修耳朵不得改回裁切正文 |
| mem-011 首页筛选缓存 | 不适用。不改首页分组缓存 |
| mem-077 不改弹窗宽高躲裁切 | 已核对。耳朵问题不能靠加高弹窗 |
| mem-078 输入框可溢出、滚动正文不可出框 | 已核对。耳朵按可溢出处理 |
| mem-095 弹窗背板不能自采 | 已核对。不改弹窗采样接线 |
| mem-100 嵌套浮层采样栈 | 已核对。不新开采样层 |
| mem-148 弹窗进场透明合成 | 已核对。不改这层 |
| mem-235 发布时间解析与「内容没变不改时间」 | 已核对。RSS 方案已遵守 |
| mem-154 封面缓存问题先查清理策略 | 已核对。不改 OkHttp |
| mem-090 刷新要第二次冷启动 | 已核对。不改冷启动快照标记 |
| mem-076 不降玻璃和形变 | 已核对 |
| mem-141 驻留不得借机降视觉 | 不适用 |
| mem-010 不缩短模型输入换性能 | 不适用 |
| mem-034 争用策略单一来源 | 不适用 |
| mem-062 预向量化看门狗 | 不适用 |
| mem-132 CPU 权重不得整文件触页 | 不适用 |
| mem-042 未授权不回滚 | 已核对 |
| mem-083 当前版更新说明要写全 | 已核对。历史大版按用户本条各一条；当前版写全 |
| mem-180 / mem-188 流程记忆 | 已核对。本阶段不写记忆正文 |
| mem-181 记忆冲突要问用户 | 已核对。无同场景冲突 |

## 拟写入的文件

本关不写方案文件。只留这份探索笔记。
