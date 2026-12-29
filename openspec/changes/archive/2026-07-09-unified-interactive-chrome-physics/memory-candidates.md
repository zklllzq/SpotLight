# Memory candidates — unified-interactive-chrome-physics

## 架构锚点

- 按压形变/缩放/光晕物理内核须 `UnifiedInteractiveChromePhysics` + `UnifiedInteractiveChromeState`；`UnifiedButtonPressEffect.kt` 已删除，禁止复活或旁路 duplicate。
- 底栏 TAB/Rail/菜单滑动预选中须 `isPreviewed` + `performUnifiedInteractiveChromePreviewHaptic()`；禁止各组件自建振动分支。

## 边界与禁区

- morph 滑入态（搜索/摘要添加）按压形变裁切：morph 阶段 `clipToBounds()`；`layoutProgress >= 0.999f` 时 `graphicsLayer { clip = false }`；禁止改 chip 边距铁律值腾空间（mem-004）。

## 实现陷阱

- 窗口 HDR：`AndroidManifest colorMode=hdr` + Activity `COLOR_MODE_HDR`；暗色松手光晕 `BlendMode.Plus`+peak；亮色仅提 alpha，禁止 RGB×peak 防偏色。
- 液态形变 reach：`min(短边×1.75, 屏幕向×0.34)` 单段 tanh 饱和；禁止内外两段曲线拼接。

## 测试与验证

- 形变单测：`LiquidGlassDeformTest` 覆盖 reach/饱和；改 Physics 常量须同步单测。
