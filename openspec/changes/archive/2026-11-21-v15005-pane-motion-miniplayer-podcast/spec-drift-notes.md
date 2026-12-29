# Spec Drift Notes

Phase 5 起每条一行：

- [ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话变更 | source: Phase5|Phase6 task/QA | ref: <文件或模块>

无 Requirement / Scenario 变更。竖屏全页盖住后的停画仍是既有约定（长满才停、不卸树、录快照时不停），不改本 change 六份规格。

- [MODIFIED] capability/child-pane-entry-direction · 旧页和新页同时按 56dp 上下走，不等旧页先消失 | source: Phase5 | ref: FluxColumnSwitch / AdaptivePaneAnimatedContent
- [MODIFIED] capability/podcast-fullscreen-presentation · 从迷你播放器长出时背后保持可见并缩小压暗，长满后不再透出 | source: Phase5 | ref: PodcastFullScreenSlideLayer
- [MODIFIED] capability/bottom-capsule-island · 装着一集就显示（含暂停）；离开文章不再淡出暂停 | source: Phase5 | ref: IslandMiniPlayer / ArticleScreen
