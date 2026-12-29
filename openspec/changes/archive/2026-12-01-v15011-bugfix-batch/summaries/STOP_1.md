# STOP_1 全文 — v15011-bugfix-batch

## 探索摘要

八项：分流 cancel unclaim + ordinary 刷新跟随；WAF 可见保留新建 WebView、Policy 收口 expire/非 HTML；client-render 失败壳质量门；解析失败 forceUnload；能力自关进程级；模型卡 Zip 文案；摘要 waiting+沙漏。设计输入为 Cursor plan（架构审计后）。版本 1.5.0.11/15011。分支 `req/v15011-bugfix-batch`。

## graphify

`graphify_bootstrap: exists`；query 命中 `schedulePullTriageFollowAfterRefresh`、`ArticleWafUnlockPolicy`、`ModelSlotCard`、`installHomeInitTriageRun` 等；未跑 update。

## investigator

`skipped` — 无 cavecrew-investigator 类型；plan + graphify + 主线程核对。

## 未决 / 待 Ask

- surface：建议手机 App
- capture：是否现在写 proposal/design/specs/tasks（建议先不写，进挑漏洞后再立项）
- 过关：去挑需求漏洞（建议）

## 产出

- `explore-notes.md`
- `.req-deliver-state.json`（phase=1）
