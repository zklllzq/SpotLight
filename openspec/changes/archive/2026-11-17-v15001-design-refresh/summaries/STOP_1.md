# STOP_1 全文 — v15001-design-refresh

## 阶段状态

- phase: `1`
- change: `v15001-design-refresh`
- state: `openspec/changes/v15001-design-refresh/.req-deliver-state.json`
- 分支: `req/v15001-design-refresh`（流程创建）
- 笔记: `openspec/changes/v15001-design-refresh/explore-notes.md`

## 一句话

原型第 3 章是统一控件。建议只做用户点名的 9 项（胶囊/圆钮、筛选胶囊、分段切换、标签、勾选、输入框、菜单、面板、提示），数值用 v3 已写的；卡片、列表、弹窗、开关、滑块先不动。

## 核心问题 / 约束 / 风险

控件外观不统一，原型已经写了目标，架构要求只换皮、先登记、五个守卫未绿不得合入。最大风险是把第 3.2 章和弹窗一起做进去，或为了新动画改坏玻璃、形变、边距、开关和底栏。

## graphify

图已存在，未重建。查询只命中胶囊按钮、圆形按钮、提示三条。其余落点已用源码补上：`UnifiedButton.kt`、`UnifiedFilterDropdownBar.kt`、`UnifiedTag.kt`、`UnifiedCheckbox.kt`、`UnifiedTextField.kt`、`UnifiedMenu.kt`、`ui/components/` 面板壳、`UnifiedTip.kt`。分段切换还没有组件。investigator 未用：本机没有该技能目录。

## 建议

- change 名：`v15001-design-refresh`
- 形态：手机 App（Android）。Apple 不跟这次视觉
- 方向：只做 9 项；守卫门槛和版本号单独确认

## 未决问题

1. 范围：9 项，还是整章 3.1–3.3（含卡片、列表滑开、弹窗）。
2. 五个待建守卫是否仍挡在外观合入之前。
3. 目标版本 1.5.0.01（15001）。现在是 1.4.9.14（14914）。旧规矩要求岛 / HDR / 实况 / 表+hero 四项齐了才能升 versionCode，这次不含那四项。

## 拟写入的文件

不写方案文件。

## 产出路径

- `openspec/changes/v15001-design-refresh/explore-notes.md`
- `openspec/changes/v15001-design-refresh/summaries/STOP_1.md`
- `openspec/changes/v15001-design-refresh/.req-deliver-state.json`

## 已确认（INIT，仍生效）

- 项目：LightSpot
- 名字：1.5.0.01 设计焕新（`v15001-design-refresh`）
- 分支：已拉 `req/v15001-design-refresh`
- 摸需求：先看代码和文档，再把需求讲清楚
- 已开始摸需求

## 待决策（Ask 轮，本文件不代选）

| id | 问题 | 建议 | 选项 |
|----|------|------|------|
| `stop1-d-scope` | 这次做到哪？ | 只做点名的 9 项，数值用 v3 已写的。第 3.2 章的卡片和列表、弹窗、开关、滑块不动 | `accept-assumption` 按现在的理解先走；`need-user-input` 这个我得先说清楚；`defer` 先记下，以后再定 |
| `stop1-d-guards` | 架构写了五个检查还没建好之前不能合入外观。这次怎么处理？ | 当成开工门槛：外观合入前先建成这五个检查 | 同上三选 |
| `stop1-d-version` | 版本升到 1.5.0.01，但旧规矩说四项不齐不能升版本号。这次怎么处理？ | 目标版本先记上，数字留到后面再写；四项不齐先当风险，不在这一关取消你的版本 | 同上三选 |
| `stop1-surface` | 这次主要做什么形态的产品？ | 手机 App | `mobile-native` 手机 App；`web` 网页；`cross-platform` 网页和手机都要；`no-ui` 没有界面 |
| `stop1-gate` | 过关：探索够了，下一步做什么？ | 去挑需求漏洞 | `next-critic` 去挑需求漏洞；`revise-explore` 改一下刚才的探索结论；`rerun-explore` 探索重来一遍；`abort` 先停，这次不做了 |

`stop1-graphify-failed` 不出现（图存在且查询已跑）。`stop1-capture` 不出现（本关不写方案文件）。
