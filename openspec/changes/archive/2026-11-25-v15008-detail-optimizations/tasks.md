## 1. 摘要卡同高

### Task 1.1: 空摘要卡与收起同高 · type: behavior
- [x] **RED** 单测或守卫：无内容时内容区高度不等于收起高度则失败
- [x] **GREEN** `SummaryCard` 无内容时整张卡高度与有内容且收起时一致
- [x] **BUILD** `:app:compileDebugKotlin` 通过
- [x] 本 task 完成

## 2. 资讯首页下拉刷新

### Task 2.1: 去掉刷新钮并下拉刷新 · type: behavior
- [x] **RED** 守卫：资讯首页搜索框右侧不再有刷新圆钮
- [x] **GREEN** 顶部下拉过线调用现有 `refresh()`，没过线不刷新；点状态条调用 `cancelRefresh()`
- [x] **GREEN** 状态条文案覆盖下拉、松手、正在刷新
- [x] **GREEN** 搜索框留在原位并加宽；底岛尺寸和收拢逻辑无改动；状态条不新建采样层或高动态层
- [x] **BUILD** `:app:compileDebugKotlin` 通过
- [x] 本 task 完成

## 3. 栏目名称和图标

### Task 3.1: 三个栏目改名换图标 · type: behavior
- [x] **RED** 守卫：底栏三项标签为聚光、听见、书房
- [x] **GREEN** 竖屏和横屏同一套名称；路由仍为 home、podcast、settings
- [x] **GREEN** 选中与未选中图标更新；无标准图标的栏目使用自绘图标
- [x] **GREEN** 指这三个栏目的界面文案和命令说明已替换
- [x] **BUILD** `:app:compileDebugKotlin` 通过
- [x] 本 task 完成

## 4. 过线藏光晕

### Task 4.1: 飞回越过分割线后隐藏光晕 · type: behavior
- [x] **RED** 单测：越过分割线后光晕不绘制；未越过时仍绘制
- [x] **GREEN** 越过分割线后不再向现有光晕层送点；消散时长仍为 640 毫秒；无第二层光晕、无新玻璃层
- [x] **BUILD** `:app:compileDebugKotlin` 通过
- [x] 本 task 完成

## 5. 播客全页

### Task 5.1: 分享、语速、收藏和续播颜色 · type: behavior
- [x] **RED** 守卫：全页右上角不是更多按钮；分享与语速在同一排
- [x] **GREEN** 语速显示图标和数值；分享菜单调用现有分享文本和分享音频
- [x] **GREEN** 收藏样式与播客卡片一致，全页默认用暗色那套
- [x] **GREEN** 「N 秒后自动续播」颜色等于右侧进度数字颜色
- [x] **BUILD** `:app:compileDebugKotlin` 通过
- [x] 本 task 完成

## 6. 回到顶部

### Task 6.1: 锚点就绪后补登记 · type: behavior
- [x] **RED** 单测：锚点从无到有之后，回顶被登记；阈值函数断言与改前相同
- [x] **GREEN** 锚点从没有变成有时补登记一次；滚动中不每帧登记；不新增采样层或高动态层
- [x] **BUILD** `:app:compileDebugKotlin` 通过

## 7. DeepSeek 联网搜索与 Flash

### Task 7.1: Search/Fetch 与旧搜索移除 · type: behavior
- [x] **RED** 守卫：`app/src` 不再引用博查或 Serper，且没有留下空实现或恒假分支
- [x] **GREEN** 公共 Search/Fetch 使用应用内 DeepSeek Key；调用方改为使用它
- [x] **GREEN** 调用结束后走现有余额查询，云端设置页余额更新
- [x] **BUILD** `:app:compileDebugKotlin` 通过
- [x] 本 task 完成

### Task 7.2: Flash 名字、接口和旧值 · type: behavior
- [x] **RED** 单测：`deepseek-v4-flash` 读成 `deepseek-flash`；新展示名是 DeepSeek V4.1 Flash；已存的推理历史原文仍是 DeepSeek V4 Flash；Pro ID 不变
- [x] **GREEN** `DeepSeekModel` 与推理历史展示按上述断言
- [x] **BUILD** `:app:compileDebugKotlin` 通过
- [x] 本 task 完成

## 8. 命令目录

### Task 8.1: 命令说明跟随入口 · type: behavior
- [x] **RED** 命令目录守卫：栏目说明含聚光、听见、书房；首页刷新说明为下拉
- [x] **GREEN** 播客全页分享、语速、收藏命令指向新入口
- [x] **BUILD** 对应命令目录单测通过
- [x] 本 task 完成

## 9. 版本与文档

### Task 9.1: 版本号更新 · type: verify-build
- [x] 核对当前 versionName `1.5.0.07`、versionCode `15007`
- [x] 写入 `1.5.0.08` / `15008`，不改其它版本字段
- [x] **BUILD** 产物版本与目标一致
- [x] 本 task 完成

### Task 9.2: README 与 UPGRADE 刷新 · type: verify-build
- [x] UPGRADE 新增 `1.5.0.08` 块，写明本变更的用户可见结果
- [x] README 与该版本对齐
- [x] 自检无重复、与实现一致
- [x] 本 task 完成

## 10. 不劣化既有优化

### Task 10.1: 主线程优化与玻璃光晕守卫仍通过 · type: verify-build
- [x] **Verify** 这些测试在改动后仍通过：`FeedCoverPrefetchCoverageGuardTest`、`FeedListRecompositionGuardTest`、`RuntimeShaderCacheGuardTest`、`SourceLogoCacheMemoTest`、`NestedGlassSampleSourceGuardTest`、`LiquidGlassBlurBackendAnrRegressionTest`、`HdrGlowOverlayCoordinatorTest`
- [x] 本 task 完成

## 11. 视觉

本 change 跳过视觉 mockup 审阅。按已确认的决定，开发前不出效果图。
