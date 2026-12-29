# Spec Drift Notes

格式：`[ADDED|MODIFIED|REMOVED|RENAMED] capability/<name> · 一句话 | source: … | ref: …`

- [REMOVED] liquid-glass-rendering · 全局液态玻璃开关 / 方案 B（Haze）已产品移除，仅方案 C | source: Phase5 | ref: LiquidGlassSettingsDataStore.kt deleted; LocalLiquidGlassEnabled.kt deleted
- [MODIFIED] liquid-glass-rendering · 弹窗/面板/卡不再建嵌套 LayerBackdrop；SkipNested 仍须 withHdrGlassSampleBackdrops | source: Phase5 | ref: NestedGlassSampleSourceGuardTest; LiquidGlassBackgroundLayer
- [MODIFIED] glass-sample-unified-page-source · 顶栏不走 KeyTopBar portal；Menu 不走 MenuSampleOrigin，一律当前全页源 | source: Phase5 | ref: V14803GlassSampleArchGuardTest
- [ADDED] glass-sample-unified-page-source · 全屏画廊仅本次调用建源；实况封面不建独立源 | source: Phase5 | ref: NestedGlassSampleSourceGuardTest
- [ADDED] glass-sample-unified-page-source · HDR/LIVE 角标就地绘制，清 SkipNested；禁止 portal | source: Phase5 | ref: MediaCapabilityBadgeRow; mem-174
- [MODIFIED] chrome-tint-only-profiles · 长按菜单采当前全页源，无 MenuSampleOrigin | source: Phase5 | ref: UnifiedMenu.kt
- [MODIFIED] ui-component-layering · 同上 tint profile，方案 C only | source: Phase5
