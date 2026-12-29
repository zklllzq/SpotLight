# 视觉定稿 · Catalog 源码签字

- 决策：`stop4-visual=catalog-source-signoff`（2026-08-23）
- 对照 APK：`/Users/kevincheung/Downloads/androidApp-release.apk`（Backdrop Catalog，`com.kyant.backdrop.catalog`）
- 禁止再用 AI 生成底栏岛稿。未按 / 按下两态以 Catalog `pressProgress` 为准。

| screen_id | 定稿对齐 |
|-----------|----------|
| home-tab-island | `LiquidBottomTabs`：外条 64dp + 隐藏染色行 + 岛 56dp / 1 槽宽 / 4dp inset；C=`rememberCombinedBackdrop`；未按 lens=0；按下 lens + 78/56 |
| inference-edit-capsule | 外条现有 `UnifiedBottomCapsuleBar` 冻结；无手指无岛；按住出岛（同一套岛配方） |
| article-inline-badges | 静图左上 HDR/Live，并排 8dp；视频不打 HDR 标 |
| article-fullscreen-live | 保存左侧圆钮；Live 图标=调试页实心点+两圈虚线环；禁播放三角；禁改调试页 |
| article-table-nested | 表内图可点、hero 容器四角、可叠角标 |
| debug-live-verification | HDR 调试页同构；内嵌各厂商样本；禁改本页图标 |
| settings-liquid-switch | `LiquidToggle`；开态 `primary`；B=现有 Material Switch |
| podcast-liquid-slider | `LiquidSlider`；保留磁吸；已填段 `primary` |
| chrome-liquid-buttons | `LiquidButton` **只换玻璃**；按压=统一 chrome；禁 `InteractiveHighlight`；圆钮保持圆 |

源码（Kyant0/AndroidLiquidGlass catalog，kmp）：

- `LiquidBottomTabs.kt`
- `LiquidToggle.kt`
- `LiquidSlider.kt`
- `LiquidButton.kt`

库：`io.github.kyant0:backdrop:2.0.0` 的 `rememberCombinedBackdrop`。
