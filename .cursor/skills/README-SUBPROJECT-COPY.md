# 子项目 skill 副本（自动生成）

由 `scripts/sync-cursor-skills-global.sh` rsync，**禁止** symlink 到 `../../.cursor/skills`（会触发 gstack 全量重复）。

`plan-unified-audit/manifest.json` 等为 monorepo 单源，见同目录 `PLAN-UNIFIED-SINGLE-SOURCE.md`。

更新 monorepo skill 后请重跑 sync。
