---
name: lightspot-cli
description: >
  光点调试包命令行。发令、看观察、连发、采集都只走 scripts/lsctl，不走旧剧本。
  先 lsctl help / handbook；长任务用 lsctl serial --id <场景> --run，不要现编步骤。
---

# 光点命令行（给 agent）

只调仓库 `scripts/lsctl`。默认包 `com.xmankevin.lightspot.debug`。正式包没有通道。发令前先读 `observe.ui.screen`。

不要自己发明命令名，不要写 `journey.*`，不要为了快跳过动画、settle、甩滑或关掉毛玻璃。

## 去哪查（先读再发）

| 你想知道 | 调这条 | 连不连设备 |
|---|---|---|
| 去哪查、常见指令、场景、怎么读回包 | `./scripts/lsctl help` | 本机 |
| 当前会话文件（log / 截图 / HTML） | `./scripts/lsctl collect` | 本机 |
| 完整说明书（架构、规则、常见指令、套餐） | `./scripts/lsctl handbook` | 设备，[CliAgentGuide] |
| 全部命令 id 与面 | `./scripts/lsctl catalog` | 设备 |
| **这一条**怎么调（invoke / 链 / pane / 参数） | `./scripts/lsctl how --id <命令>` | 设备 |
| 有哪些场景套餐 | `./scripts/lsctl serial` | 设备 |
| 某套餐的步骤（只看不跑） | `./scripts/lsctl serial --id <场景>` | 设备 |
| **按套餐连发**（长任务用这个） | `./scripts/lsctl serial --id <场景> --run` | 本机逐步调 lsctl |

不确定参数 → `how --id`。跨页任务 → 对表里的场景 `--run`。不要现编步骤。

## 常见指令

```bash
./scripts/lsctl ping
./scripts/lsctl observe.ui
./scripts/lsctl observe.queue
./scripts/lsctl nav.tab.home
./scripts/lsctl nav.tab.settings
./scripts/lsctl nav.tab.podcast
./scripts/lsctl nav.settings.back
./scripts/lsctl nav.settings.data_cleanup
./scripts/lsctl nav.settings.ai_capability_settings
./scripts/lsctl nav.settings.inference_tasks
./scripts/lsctl article.open --link "<hits 里 article.card. 后面的链接>"
./scripts/lsctl article.close
./scripts/lsctl article.menu --link "<链接>"
./scripts/lsctl home.favorite.add --link "<链接>"
./scripts/lsctl home.feed.mode --enabled 1
./scripts/lsctl home.inbox.triage
# 重新分流在推理任务列表的「AI 分流」历史卡上，不在首页顶栏
# 设置里「AI 分流」关掉后这两条都没有钮，打令算缺内容
./scripts/lsctl home.heap.title --id "<堆id>"
./scripts/lsctl home.heap.merge --id "<源堆id>"
./scripts/lsctl home.heap.ignore --id "<骤增堆id>"
./scripts/lsctl panel.heap.merge_here --id "<目标堆id>"
./scripts/lsctl panel.heap.cancel_merge --id "<源堆id>"
./scripts/lsctl panel.heap.cancel_ignore --topic "<话题名>"
./scripts/lsctl home.anomaly.mark_read --signature "<签名>"
./scripts/lsctl list.scroll.home
./scripts/lsctl list.scroll.article
./scripts/lsctl list.top.home
./scripts/lsctl dialog.dismiss
./scripts/lsctl dialog.confirm
./scripts/lsctl panel.dismiss
./scripts/lsctl how --id article.open
```

参数格式（不要拿 example.com 冒充文章链接）：

```bash
./scripts/lsctl settings.more.hdr --enabled true
./scripts/lsctl settings.rss.add --url "https://example.com/feed.xml" --name "示例"
./scripts/lsctl ai.settings.forced_tier --forced 1 --id article_quick_read
./scripts/lsctl data.cleanup.confirm --confirm
./scripts/lsctl nav.settings.ai_search_result
```

常用 flag：`--url` `--name` `--id` `--key` `--enabled` `--mode` `--slot` `--topic` `--tag` `--index` `--tier` `--uri` `--link` `--choice` `--text` `--meaning` `--direction`，或 `--arg key=value`。读屏点按不传 `--x` / `--y`，传了应用会拒绝。档位只许 `0` / `1` / `2`。清理必须 `--confirm`。

## 场景套餐（长任务不要现编）

目录没有 `journey.*`。套餐真相源是设备上的 [CliAgentGuide]。`--run` 按套餐逐步真手指，settle / 按压 / 甩滑 / 玻璃都在；中途失败就停。

套餐里的 `$HIT_ARTICLE` / `$HIT_GALLERY` 由 `--run` 从 `observe.ui.hits` 填。不要改成 example.com。收藏套餐不要对已收藏卡再发（再发是取消）。

```bash
./scripts/lsctl serial
./scripts/lsctl serial --id pane-leftover --run
./scripts/lsctl serial --id pane-then-open --run
./scripts/lsctl serial --id article-open-pin --run
./scripts/lsctl serial --id scroll-home --run
./scripts/lsctl serial --id scroll-article --run
./scripts/lsctl serial --id favorite-swipe --run
./scripts/lsctl serial --id article-menu-favorite --run
./scripts/lsctl serial --id article-menu-translate --run
./scripts/lsctl serial --id podcast-generate --run
./scripts/lsctl serial --id capability-favorite-on-device --run
./scripts/lsctl serial --id inference-filter-favorite --run
./scripts/lsctl serial --id hidden-tags --run
./scripts/lsctl serial --id home-insight-batch --run
./scripts/lsctl serial --id search-results-scroll --run
./scripts/lsctl serial --id gallery --run
./scripts/lsctl serial --id home-ai-heaps --run
```

| 场景 | 用来干什么 |
|---|---|
| `pane-leftover` | 设置子页再回首页 TAB，看 leftover |
| `pane-then-open` | 验面后再钉一篇开文、关掉 |
| `article-open-pin` | 只开 hits 里这一篇再关 |
| `scroll-home` | 首页连甩三页（看掉帧） |
| `scroll-article` | 开文、甩正文、关文 |
| `favorite-swipe` | 能力改端侧 → 列表左滑收藏 → 看队列 |
| `article-menu-favorite` | 文章菜单收藏 |
| `article-menu-translate` | 文章菜单翻译 |
| `podcast-generate` | 生成播客 |
| `capability-favorite-on-device` | 能力页收藏走端侧 |
| `inference-filter-favorite` | 推理列表筛收藏摘要 |
| `hidden-tags` | 隐藏标签关闭或恢复 |
| `home-insight-batch` | 首页批量速览 |
| `search-results-scroll` | 搜索结果甩滑 |
| `gallery` | 正文画廊开/关 |
| `home-ai-heaps` | 切到 AI 分流列表后用 article.card 开文 |

到达：已经在目标面不要再点当前 TAB。同 TAB 子页回主列表走 `nav.settings.back`。`list.scroll.*` 甩一页；`dir=up` 不是回顶。不要 `animateScrollBy`。`list.scroll.article` 须已经开着文章。回顶钮要先滑过半屏。关注主题页点标签用 `settings.topic.tags`。`home.search.semantic` 点 tip **右侧**搜索钮。

## 怎么读回包

每条 `lsctl` 打出**一个** JSON：

1. `command.outcome` / `command.reason` / `command.arrived` — 手势成不成
2. `observe` — 日志 / 界面 / 落盘 / 排队 / 环境 / 运行时
3. `guide` — 仅 handbook / catalog / how / serial
4. `host` — 本机会话目录、logcat、截图、HTML

命令成功、观察没采全，是两回事。不要把观察空当成点失败。

| outcome | 怎么处理 |
|---|---|
| SUCCESS | 再看 observe / host |
| UNAVAILABLE | 这台没有这项，不是点失败 |
| MISSING_CONTENT | 缺真实卡/条目。不要注入，不要连甩找卡 |
| FAILURE | 读 reason，不要盲着重发 |
| INTERRUPTED | 停，等用户 |
| WARM_TIMEOUT | 先 ping，确认应用在前台 |

`observe.env.candybarPhone=false` → 平板/折叠大屏，`settings.more.candybar` 会 UNAVAILABLE。

横屏 `observe.ui.hitLayer=rail`：看 `left` / `right` / `leftover`。`tab=0` 且 `leftover=true` 时右栏还是设置子页，左栏才是资讯。横竖同一命令 id。

`observe.ui.screen` 每个命中节点带 `state.visible`：`full` 整块露出、`partial` 被顶栏/底栏/侧栏压住一截、`covered` 完全压住（`tappable` 随之为 false）。挑卡开文优先 `full`。

`article.open`：卡被压住时先量位置再慢拖（松手不带惯性），再量，过头拖回，最多 6 次；整张进了顶栏和底栏之间才点。列表已在顶部不往回拖（那会变成下拉刷新）。拖不进来报 MISSING_CONTENT。

`home.refresh`：列表不在顶部先回顶（回顶钮或慢拖到顶）；正在刷新先等这一轮结束（最多 30 秒），再下拉。松手 1.5 秒内没发起刷新报 FAILURE「下拉没有发起刷新」，不会假成功。

指定 `--link` 只开这一篇；找不到就 MISSING_CONTENT，不要换卡。有统一弹窗时开文会 FAILURE（「有弹窗挡着，先 dialog.dismiss」），不要当成已打开。弹窗走 `dialog.dismiss` / `dialog.confirm`。端侧推理看回包 `host.inference`，完整 log 在 `host-logcat.log`。

`--run` 结束打一份汇总 JSON（各步 outcome）。逐步观察仍在 `host.session` 的 commands 目录。

## 采集

每条命令已经带同窗观察，并落到仓库 **`cli-sessions/session-*/`**：host-logcat（`adb logcat -v threadtime -b all`）、回包、设备 `debug_session_logs`（会话缓存，握手不拉）、截图。

禁止 `--uid`、`--pid`、首轮 `-T`、先瘦后补。

```bash
./scripts/lsctl collect
./scripts/lsctl observe.queue
./scripts/lsctl session end
./scripts/lsctl session render
```

报告 **`cli-sessions/最新.html`**：左侧按这段在测什么跳转，每段一张可横滑的表。滑动段出掉帧/耗时图。手机跑模型只出现在排队含「端侧」的段落。连发未 `session end` 前写同一目录。`--run` 套餐结束才重出 HTML。可用 `LSCTL_SESSION_ROOT`。

## 总结 HTML（每次都必须）

`session end` / `session render` / 逐步写出的报告都要满足，不是改一次就完。改 `scripts/lsctl-session.py` 时跟着改；写出时 `assert_html_copy` 会拦。只改显示文案，不改回包 JSON 字段名。

**分段标题 + 意图说明**

- 侧栏和每段 `h2` 用人话：查说明书、换页、打开或关掉文章、滑动列表、手机上跑模型、首页上的操作、播客、弹窗或面板、只看不点
- 每段 `h2` 下面必须有一句说明（`lead`）：这段在测什么；大屏还要说左栏、右栏、右栏可能还留着上一页
- 禁止再用：到达与面、握手与说明书、开文与关文、面板与弹窗

**表头**

- 必须：停在哪一页、左栏、右栏、还留着旧页、横屏栏还是底栏、能点几处、屏幕上能点到什么、耗时、掉帧、毛玻璃还在不在、推理排队、前台还是后台、时间
- 禁止表头：路由、层、可见命中、玻璃、排队、环境
- 格子里 `rail` 写成横屏侧栏，`PRESENT` 写成还在
