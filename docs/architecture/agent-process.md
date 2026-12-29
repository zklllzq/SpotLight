# LightSpot 助手流程纪律

> 本文是给 AI 助手 / 自动化的**流程规范**，不是代码架构约束。代码架构见 [`constraints.md`](constraints.md)。
> 细则正本在 `.cursor/rules/` 对应分册，本文只做索引，不重复抄全文。

| 主题 | 要点 | 正本 |
|---|---|---|
| 推进授权 | 进入实现 / 下一阶段须用户本轮书面授权；「ok / 继续 / 决策」不等于授权；不得替用户取默认 | `no-progress-without-explicit-authorization.mdc` |
| 审计不改已验收表现 | 审计未提交代码只修架构；先读规则、`UPGRADE.md`、本会话记录并写已验收清单，钩子拦截；要改已验收表现先交用户选 | `audit-preserve-accepted-behavior.mdc` |
| 禁止擅自回滚 | 无书面授权禁止 `git checkout` / `restore` / `reset` / `revert`，禁止私自对照 HEAD 还原；编译失败向前修 | `no-rollback-without-permission.mdc` |
| 版本号 | 未经用户本轮明确写出，禁止改 `versionName` / `versionCode` 等任何版本字段 | `~/.cursor/rules/agent-core-discipline.mdc`（用户级） |
| 装包与包名 | Debug `com.xmankevin.lightspot.debug`；Release `com.xmankevin.lightspot`；验证安装用与构建变体一致的包名；Release 一律 `scripts/install-release.sh` 带 `.dm` | `development-defaults.mdc` |
| 真机操作 | 只拉 log / 分析时禁止 `adb shell input`、`am start` 等改变前台的命令 | `no-progress-without-explicit-authorization.mdc` |
| 拉 log | 一次性 `adb logcat -d -v threadtime -b all` 落盘后再分析；禁止 `--uid=` / `--pid=` / 首轮 `-T` / 分阶段补拉 | `~/.cursor/rules/agent-core-discipline.mdc`（用户级） |
| CLI 发令 | 只走 `scripts/lsctl`；先读 `observe.ui.screen`；长任务 `lsctl serial --id <场景> --run`，不现编步骤 | `.cursor/skills/lightspot-cli/SKILL.md` |
| 模型下载 | 用户给了本地路径禁止再下载；默认 ModelScope，未允许不得用 Hugging Face | `model-conversion-no-redownload.mdc` |
| graphify 备份 | `graphify-out/YYYY-MM-DD/` 一律删除，不入库 | `graphify-backup-no-keep.mdc` |
| 设计变更 | 视觉 / 动效变更逐项登记（`design-change-ledger.md`）、逐项点名；「整体焕新已同意」不等于每一项已点名，点名也不等于授权开工；冻结值须用户在同一条消息内点名数值；入口与信息架构重组只限已点名并登记的项，未点名的保持现状；分批合入，每批过守卫与性能闸门，五个待建守卫建成前不得开工；性能闸门脚本会操作真机，执行前须本轮授权 | 正本 §16.1、§8.3；`unified-components.mdc`；`no-progress-without-explicit-authorization.mdc` |
