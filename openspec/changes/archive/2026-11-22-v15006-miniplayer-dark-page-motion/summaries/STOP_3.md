# STOP_3 全文 · v15006-miniplayer-dark-page-motion

## Proposal 要点

迷你播放器接上和按钮一样的按压与光晕，上下缘光只照底岛外条，并跟着外条动。单击晚一拍后暂停或播放，双击停止并留 3 秒，长按才打开全页。深色页面底用 `#121212`。三处收起的按钮光晕更快且收起时还看得见。横屏选中框在到位时开始淡，卸正文不提前。收到迷你播放器的整段和展开一样长。

## 规格与任务

- 规格 6 份：新建深色页面底、横屏选中描边；修改底岛迷你播放器、光晕、高动态、播客全页。
- 任务 13 条。
- 规格检查：通过。
- 会改用户看得见的行为，不是只改内部。

## 版本

| 现在 | 目标 | 这关是否已写入 Gradle |
|------|------|------------------------|
| 1.5.0.05 / 15005 | 1.5.0.06 / 15006 | 否 |

## 还要拍板

- 页面底的 `#121212` 是否就用这个。
- 安卓还是苹果。
- 开发前要不要出图。
- 然后是否去审方案。

## 产出

- `proposal.md`、`design.md`、`tasks.md`
- `specs/dark-page-background/spec.md`
- `specs/landscape-parent-selection-border/spec.md`
- `specs/bottom-capsule-island/spec.md`
- `specs/interactive-chrome-glow/spec.md`
- `specs/hdr-display/spec.md`
- `specs/podcast-fullscreen-presentation/spec.md`
