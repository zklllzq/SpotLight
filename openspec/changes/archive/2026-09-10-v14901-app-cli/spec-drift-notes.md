# Spec Drift Notes

Phase 5/6 按行追加：`- [ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话变更 | source: Phase5|Phase6 task/QA | ref: <文件或模块>`

- [ADDED] capability/app-cli-observe · 大屏分面：左栏/右栏/leftover，tab=0 时右栏可残留设置子页 | source: Phase5 QA | ref: CliPaneModel / observe.ui
- [ADDED] capability/app-cli-command-catalog · 弹窗挡开文算失败；关弹窗 dialog.dismiss / 确认 dialog.confirm | source: Phase5 QA | ref: CliArrivePolicy / CliArticleOpen
- [ADDED] capability/app-cli-command-catalog · 横竖同一命令编号，横屏打侧栏命中 | source: Phase5 | ref: CliProductSurface
- [ADDED] capability/app-cli-command-catalog · 连发 serial --run 本机展开，目录不加 journey.*；套餐用 $HIT_ARTICLE | source: Phase5 | ref: lsctl-agent.py / CliAgentGuide
- [ADDED] capability/app-cli-product-sync · 技能/帮助/总结 HTML 跟目录同一套大白话 | source: Phase5 | ref: lsctl-session.py / lightspot-cli SKILL
