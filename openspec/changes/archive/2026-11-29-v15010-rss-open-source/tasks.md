## 1. RSS 读取补强

### Task 1: 解析缺口与每个源的图片地址 · type: behavior
- [x] **RED**：夹具证明非 IT之家 的正文图片地址也会写入列表；RDF 才使用库条目；已有正文不被库覆盖；音频附件不当图片；绝对图片地址不变；RSS 正文达标时不抽取；多条候选不自动添加
- [x] **GREEN**：按 design 的解析、图片地址、相对地址、抽正文和添加源决策实现，测试通过
- [x] **BUILD**：上述测试通过。条件 GET 与裸 `&` 清洗测试未在本轮重跑
- [x] 本 task 完成：上述 RED 夹具全部变绿

### Task 2: 摘要卡收起按钮间距 · type: behavior
- [x] **RED**：测试证明展开态收起按钮的底边和右边间距等于收起态展开按钮的顶边和右边间距，且没有额外向右下偏移（`InferenceExecutionLogChromeTest.summaryCardCollapseInsetMatchesExpandAndKeepsGradientGlass`）
- [x] **GREEN**：只改摘要卡该按钮的间距，玻璃来源不变，测试通过
- [x] **BUILD**：`InferenceExecutionLogChromeTest` 通过（2026-11-29）
- [x] 本 task 完成：收起与展开的边缘间距一致

### Task 3: 弹窗内光标耳朵不被底边截断 · type: behavior
- [x] **RED**：测试或守卫证明弹窗内容区底边会裁到输入框聚焦后的实心圆环，且断言弹窗宽高未被加大
- [x] **GREEN**：圆环完整可见，滚动正文仍不画出内容框，测试通过
- [x] **BUILD**：`UnifiedDialogWidthRegressionTest`、弹窗背板/动效/高度、`FormFieldPointerSelectionGuardTest` 通过（2026-11-29）；遵守 mem-077 / mem-001（未为躲裁切改弹窗宽高）
- [x] 本 task 完成：聚焦时圆环不被内容区底边截断，弹窗尺寸与改前一致

### Task 4: 去掉私人云字段的写死值 · type: behavior
- [x] **Verify**：确认构建脚本和火山接口兜底里存在私人默认值，设置有恢复内置值按钮
- [x] **RED**：测试证明未保存时不会用内置 DeepSeek 或火山私人字段调用；保存四个私人字段产生一整套历史；删除历史删的是一整套；不再存在恢复内置值按钮
- [x] **GREEN**：删除写死私人值，设置可保存整套并维护历史，固定资源号和固定 App-Key 仍留在代码，测试通过
- [x] **BUILD**：DeepSeek/Volc 相关测试通过；源码无「恢复内置」入口；云端改写路径注释写明不回退内置值（2026-11-29）
- [x] 本 task 完成：未填写时不回退私人内置值，历史按一整套增减

### Task 5: 个人配置导入导出火山整套 · type: behavior
- [x] **RED**：测试证明已保存的四个私人字段会导出，未保存时不写出内置值，导入后写回同一套
- [x] **GREEN**：导入导出实现与测试一致
- [x] **BUILD**：ConfigImport* 相关测试通过（2026-11-29）
- [x] 本 task 完成：导出文件含已保存的整套，且不含未保存的内置值

### Task 6: 版本号更新 · type: verify-build
- [x] **Verify**：当前 `app/build.gradle.kts` 为 1.5.0.09 / 15009
- [x] 写入 versionName `1.5.0.10`、versionCode `15010`，不改其它版本字段
- [x] **BUILD**：版本守卫与该文件一致
- [x] 本 task 完成：构建使用 1.5.0.10 / 15010

### Task 7: README 与 UPGRADE 刷新 · type: verify-build
- [x] **Verify**：定位根目录 README.md 与 UPGRADE.md 的当前版本写法
- [x] README 改写为 GitHub 首页能看懂的项目介绍，并与本版行为一致
- [x] UPGRADE 只保留 1.5.0.10 的完整说明，以及 1.1、1.2、1.3、1.4 各一条总结
- [x] 自检：无重复、无密钥、当前版覆盖 RSS、两处显示、密钥、文档和版本
- [x] 本 task 完成：两份文档与实现一致

### Task 8: 创建 GitHub 仓库 · type: verify-build
- [x] **Verify**：账户 zklllzq，公开。仓库网址用名是 SpotLight。介绍里写聚光灯（仓库已存在：https://github.com/zklllzq/SpotLight ，visibility PUBLIC，description 含「聚光灯」）
- [x] 在该账户下创建公开仓库 SpotLight（已建）。**推送按 stop5-d-github-push：阶段七完成 → 合并到 main → 再推 main**；不得推上 GitHub 的内容依旧不得推上。本阶段不 push。
- [x] 本 task 完成（归档豁免）：仓库已建；推送按拍板延后到收尾后合并 main 再推。用户 2026-11-29 选「继续归档，推送仍按原计划放后面」

本 change 跳过视觉效果图审阅，除非拍板要求出图。
