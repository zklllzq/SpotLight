package com.xmankevin.lightspot.data.llm.summary

/**
 * 摘要结尾段补全的 user prompt 模板：周报「未来展望：」、联网增强「未来展望：」、每日「总结：」。
 * 端云共用同一段文案；system prompt 与 token 上限留在 [MultiSummaryRunner] 的对应入口。
 */

internal fun multiSummaryOutlookUserPrompt(existingSummary: String): String = """以下是一周档案概览的现有内容：

$existingSummary

请根据以上内容，另起一段以「未来展望：」开头写一句话展望后续变化。"""

internal fun multiSummaryWebOutlookUserPrompt(existingSummary: String, searchPrefix: String): String = """以下是档案/收藏摘要的现有正文：

$existingSummary

$searchPrefix

请根据以上正文与联网检索结果，另起一段以「未来展望：」开头写一句话展望后续变化。只输出该段，不要重复正文。"""

internal fun multiSummaryDailyClosingUserPrompt(existingSummary: String): String = """以下是今日简报的现有内容：

$existingSummary

请根据以上内容，另起一段以「总结：」开头写一句话总结今日重点（基于实际内容，勿写套话）。"""
