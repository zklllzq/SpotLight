# Tasks — v14901-app-cli

> 默认 `type: behavior`（RED→GREEN→BUILD）；标注 `verify-build` 的走 Verify→BUILD。采集与接线遵守禁降视觉四件套；档位只 0/1/2；页面不直读总容器；禁止截断正文。

## 1. 拆除旧自动化剧本 · type: verify-build

- [x] 1.1 Verify 现状：列出 `com.xmankevin.lightspot.autotest` 包、Launcher/Receiver、`run_autotest` 启动项、四条 autotest 脚本、`autotest.mdc`、`autotest_*` 偏好、Router 强制端侧、预计算 suppress。删除上述路径后守卫检索零命中；旧启动项与广播 MUST 不再跑剧本。BUILD：`assembleDebug` 通过
- [x] 1.2 朗读、推理打包、按链接开文从旧接收器迁入命令目录占位（本步可先登记后接线）。Verify：旧接收器类无引用；BUILD 通过

## 2. 命令通道与宿主机 · type: behavior

- [x] 2.1 调试包本机命令套接字 + 结构化回包（命令栏 + 观察四栏字段）。RED：正式源码/清单不得出现该套接字名；调试包可握手。GREEN：调试进程可收一条 `ping` 并回四栏空窗；正式 `assembleRelease` 不含通道。BUILD 双变体通过
- [x] 2.2 冷启动唤起页：等到首页可点且页面逻辑已接上再执行收件箱；超时失败写清。RED：单测「未就绪不得空跑成功」。GREEN：就绪后执行、超时失败。BUILD 通过
- [x] 2.3 `scripts/lsctl` 与 `.cursor/skills/lightspot-cli/SKILL.md`：只调这一条通道。Verify：技能文档含发令、观察、连发两条的用法；`lsctl ping` 对已装调试包可回包

## 3. 观察中枢 · type: behavior

- [x] 3.1 按命令编号开窗：日志游标、落盘基线、界面结构、运行时起点。RED：单测「命令成功 + 观察未齐」分栏。GREEN：导航命令回包四栏都在。BUILD 通过
- [x] 3.2 日志栏读本进程会话仓（含日志泵）；泵空不得报齐。RED：单测「无泵行 → 日志未齐」。GREEN：有泵行可裁窗。BUILD 通过
- [x] 3.3 落盘栏命令前后对比，不把内存旗标当落盘。RED：单测「只改内存 → 无落盘变化」。GREEN：真实写盘出现 diff。BUILD 通过
- [x] 3.4 推理观察读落库执行日志行；禁止配置导出剥日志当主来源；合成须标明。RED：单测「剥日志导出 ≠ 主来源」。GREEN：有 `executionLogLines` 则原样出现。BUILD 通过

## 4. 运行时 / 排队 / 环境观察 · type: behavior

- [x] 4.1 运行时：墙钟 + 现有性能日志 + 现有约 20ms 掉帧 + 新增按帧掉帧。RED：单测字段齐全。GREEN：带转场命令回包含耗时与掉帧结论。BUILD 通过
- [x] 4.2 毛玻璃按六角色记是否非空；首条允许「还没采到」；声称在采却全空为观察失败。RED：单测三种状态。GREEN：通过。BUILD 通过。MUST NOT 关 Backdrop / 只铺色 / 拆形变
- [x] 4.3 HDR 窗口模式与局部层分记。RED：单测「窗口开、局部未挂」两字段不同。GREEN：通过。BUILD 通过
- [x] 4.4 采集自卡记观察失败。RED：单测标记采集干扰。GREEN：通过。BUILD 通过
- [x] 4.5 排队时间线 + 对照编排规格的异常列表。RED：单测「同车道抢跑 → 异常」。GREEN：命令触发的 AI 必须出现任务记录。BUILD 通过
- [x] 4.6 环境栏分项：进程前台、界面恢复、亮息、锁屏、可交互、亮暗色；厂商不一致两份都写。RED：单测字段。GREEN：通过。BUILD 通过
- [x] 4.7 `app.background` / `app.foreground` 走真桌面/唤回；回包区分冷启动与从后台回来。RED：单测两字段互斥。GREEN：被杀再开 `coldStart=true`。BUILD 通过
- [x] 4.8 锁屏有密码则依赖解锁的命令停步；只读环境仍返回。RED：单测「锁屏 + 打开页面 → 停」。GREEN：通过。BUILD 通过

## 5. 目录与完整手势链 · type: behavior

- [x] 5.1 命令登记表 + 竖屏/横屏链说明字段。RED：缺链说明的命令不得标已登记。GREEN：目录可列出全部已接线命令。BUILD 通过
- [x] 5.2 到达判定：落稳等待（只允许多等）+ 路由 + 界面看得见。RED：单测「页码对、界面仍旧页 → 未到达」。GREEN：通过。BUILD 通过
- [x] 5.3 底栏/侧栏适配器走完整选中链，禁止只赋值当前页。RED：源码守卫禁止命令适配器直写页码/子页。GREEN：切 Tab 有转场且界面到达。BUILD 通过
- [x] 5.4 设置全部子页、面板开关、文章开闭与菜单：各一条命令，关文章走产品关闭，关面板走宿主请求关闭。RED：对照表缺项失败。GREEN：双向对照主路径绿。BUILD 通过
- [x] 5.5 列表滑动走滑动会话，禁止瞬移冒充滑过。RED：守卫禁止适配器调用瞬移滚动当滑动命令。GREEN：滑动命令产生会话位移。BUILD 通过
- [x] 5.6 空机 / 没有这项 / 中断失败 三种结果码。RED：单测三种互斥。GREEN：空机可开设置；关入口回没有这项；人手打断不装成功。BUILD 通过
- [x] 5.7 需要内容的 AI：真实缓存 + 既有选材 + 用户入口；禁截断正文；禁硬编码来源。测分流先走设置能力行，档位只 0/1/2。RED：单测截断与非法档位拒绝。GREEN：摘要出现真实任务。BUILD 通过
- [x] 5.8 速览命令打首页批量入口，不改文章菜单。RED：守卫文章菜单无新生成通道。GREEN：速览经首页批量入队。BUILD 通过
- [x] 5.9 对照表覆盖全部用户操作后双向全绿（实现可先主路径，本项为版本交付门禁）。Verify：VM 用户功能 / L2 / 底栏 / 面板 / 文章菜单 ↔ 目录零缺项、零僵尸。BUILD 通过
- [x] 5.10 全站仿真手指：Unified 原语可选 cliId；目录非豁免命令经 CliUserPath 到达+步骤；适配器主路径 CliUserGesture，禁止 VM 直写当 UI。RED：CliHitCoverageGuardTest。GREEN：针在源码且单测绿。BUILD：assembleDebug / installDebug

## 6. 产品同步与回归 · type: verify-build

- [x] 6.1 新增 `.cursor/rules/app-cli-sync.mdc` 与双向对照守卫单测。Verify：缺登记或僵尸命令使守卫红
- [x] 6.2 跑通禁降视觉四件套 + 弹窗宽度 + 设置卡行 + Screen 不直读总容器。Verify：全绿
- [x] 6.3 破坏性命令未确认不得执行；确认文案不改软。RED：单测未确认零写盘。GREEN：通过。BUILD 通过

## 7. 版本与文档 · type: verify-build

- [x] 7.1 版本号更新：`versionCode=14901`、`versionName="1.4.9.01"`；迁移声明 `14901` 且无存储变化；`V14901VersionPinGuardTest`。Verify：产物版本一致；14810→14901 不刷存储
- [x] 7.2 README 与 UPGRADE 刷新：UPGRADE 新开 `{#upgrade-14901}` 覆盖命令行化、拆旧剧本、观察四件套；README 自动化改为 `lsctl` 用法。Verify：无重复、与实现一致
- [x] 7.3 `development-defaults.mdc` 去掉旧 autotest 条，改为命令行技能。Verify：仓库无 `autotest.mdc` 引用死链
