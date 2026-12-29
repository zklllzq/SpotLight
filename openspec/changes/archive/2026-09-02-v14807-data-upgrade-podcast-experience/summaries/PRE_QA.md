# pre-QA 扫描 — v14807-data-upgrade-podcast-experience

- 时间：`2026-09-02T10:37:00+08:00`
- 决策：`preqa-gate = run-pre-qa`
- 命令：`git status --short` + `git diff --stat` + 抽样 `git diff`

## 规模

- 已跟踪改动：118 M + 1 D
- 未跟踪：66 路径（含本 change 目录、迁移/播客新源码、raw WAV、测试）
- `git diff --stat` 已跟踪：119 files, +2708 / −2005（不含未跟踪新文件）

## 缺陷表

L101: 🟡 `apply-evidence.md` 连续两个「Task 1.4 lintDebug」标题，证据正文重复粘贴风险
L268: 🟡 `apply-evidence.md` 「Task 4.8 / 1.2 / 4.4 / 9.4 / 10.6 / 11.x 真机项」整段出现两次（约 L268 与 L375）
L1: 🔵 `.cursor/skills/plan-unified-audit/SOURCES.md` 只改了生成时间，与本需求无关，提交时应排除
L1: 🔵 `openspec/changes/.init-summary.md` 被改写，易和下一次立项串，提交时应排除或还原
L1: 🟡 手工验收清单仍全部未测；用户已选带到本关验收，扫描不把它标成代码缺陷
L1: 🔵 `third_party/soundfonts` / `third_party/podcast-stock` 目录仍未跟踪；`*.sf2`/`*.mp3` 已忽略，仅 README 可能入库
L1: ❓ 工作区未提交；`git_committed=false`，本扫描不 commit

未发现：Haze 回加、按压期关玻璃、`UpgradeMigrationManager` 残留、未授权再改版本号以外的 bump（14807 已授权）。玻璃/HDR 小 diff 为 lint/API 门控（modifier 位置、TIRAMISU SDF、LocalResources），未见拆 Backdrop。
