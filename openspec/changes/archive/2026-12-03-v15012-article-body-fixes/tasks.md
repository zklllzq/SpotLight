# Tasks — v15012-article-body-fixes

本 change 跳过视觉 mockup 审阅。

## 1. 版本与文档 · type: verify-build

### Task: 版本号更新 · type: verify-build
- [x] Verify：`app/build.gradle.kts` 当前为 versionName `1.5.0.11`、versionCode `15011`
- [x] 只写入 versionName `1.5.0.12`、versionCode `15012`；不改 minSdk、targetSdk、compileSdk、工具链
- [x] BUILD：`ToolchainPinGuardTest` 中钉当前包的断言改为 15012 / 1.5.0.12 后通过
- [x] 本 task 完成

### Task: README 与 UPGRADE 刷新 · type: verify-build
- [x] Verify：README 与 UPGRADE 顶部当前版本仍是 1.5.0.11
- [x] UPGRADE 在 `## 1.5.0.11` 之上新增 `## 1.5.0.12`，写出本版落地的具体行为；保留 `## 1.5.0.11` 原文
- [x] README 当前版本行改为 `1.5.0.12`
- [x] 自检：无「修复与优化」空话，与实现一致；`ToolchainPinGuardTest` 的 README/UPGRADE 断言改为 1.5.0.12 后通过
- [x] 本 task 完成

## 2. 正文图 · type: behavior

### Task: 正文图按解码尺寸显示 · type: behavior
- [x] RED：单测证明约 40px 网页尺寸但解码为内容图时仍按整栏比例放大，或 SVG 零尺寸解码失败后转圈不结束
- [x] GREEN：内容图铺栏宽且不放大超过解码像素；真图标按固有尺寸；SVG 请求尺寸大于 0；失败或超时结束转圈；srcset 仅 SVG 仍保留；近白插图不丢；单击仍进全屏，长按仍播实况
- [x] BUILD：上述单测通过，且正文图仍走现有单一入口
- [x] 本 task 完成

## 3. 标题 · type: behavior

### Task: 去掉与页面标题相同的开头标题块 · type: behavior
- [x] RED：单测证明展示标题与首个标题块相同时列表里出现两份
- [x] GREEN：折叠空白后相同的开头标题块在进入列表前被去掉，只留页面大标题；不按站点判断
- [x] BUILD：该单测通过
- [x] 本 task 完成

## 4. 视频 · type: behavior

### Task: 全屏前暂停内嵌视频 · type: behavior
- [x] RED：单测或现有协调器测试证明进全屏路径会清 owner 且不暂停
- [x] GREEN：进全屏前先暂停并记进度，不清 owner；从全屏回来不自动续播
- [x] BUILD：该单测通过
- [x] 本 task 完成

### Task: 外开改为统一圆钮 · type: behavior
- [x] RED：源码守卫证明外开仍是私有灰底图标，或没有统一圆钮
- [x] GREEN：外开使用统一圆形按钮；有封面时采封面；无封面仍是同一圆钮；不新加玻璃层、不加 HDR 角标；外开命令编号不变
- [x] BUILD：守卫通过；设计变更登记表写上外开圆钮
- [x] 本 task 完成

### Task: YouTube 嵌入基址与失败改外部打开 · type: behavior
- [x] RED：单测证明全屏 YouTube 仍用与文章来源不一致的伪造 Referer，或 152 后仍停在错误页
- [x] GREEN：iframe 基址来自文章链接；100/101/150/152/153 改为外部打开
- [x] BUILD：该单测通过
- [x] 本 task 完成

## 5. 主题收回 · type: behavior

### Task: 主题变化只重录一帧并只改收回颜色 · type: behavior
- [x] RED：单测证明主题变化时冻结画面仍停留在只 blit，或收回填充色仍是打开时的颜色
- [x] GREEN：正在 blit 且主题变化时，单帧重录闸门请求一帧；收回只更新这一条填充色；落点不改；正常滚动仍直接绘制
- [x] BUILD：该单测通过
- [x] 本 task 完成

## 6. PDF · type: behavior

### Task: PDF 加载空态与页码对比 · type: behavior
- [x] RED：单测或源码守卫证明 PDF 下载中仍画出文章标题，或页码颜色只跟主题、不看背板亮度
- [x] GREEN：下载中和尚未画出时用统一空态，文案为「正在下载并加载 PDF 文件」；失败仍是「无法打开这份 PDF」；胶囊和滑块按已有背板亮度溶解切换；不用透明度藏阅读器；阅读线逻辑不改
- [x] BUILD：对应单测或守卫通过；设计变更登记表写上空态与页码明暗
- [x] 本 task 完成

## 7. 正文失败直接渲染原网页 · type: behavior

### Task: JavaScript 空壳与 5xx 直接渲染原网页 · type: behavior
- [x] RED：单测证明「需要 JavaScript」空壳可被当成可复用成功正文，或 520 不会直接渲染原网页
- [x] GREEN：空壳不当成功缓存；空壳与 5xx 无可读 HTML 时用户打开直接渲染原网页取全文，仍取不到就直接展示原网页，不出恢复提示（用户实测后改需求）
- [x] BUILD：该单测通过
- [x] 本 task 完成

## 8. 收藏摘要 · type: behavior

### Task: 去掉收藏摘要末尾字数 · type: behavior
- [x] RED：单测证明「（字数：199）」会进入入库或展示文本
- [x] GREEN：新结果和已存文本在展示或回写时去掉末尾字数；提示词禁止输出字数统计且不缩短输入正文；提示词代际按该文件约定加一；速览复用原文不被改写；无新迁移
- [x] BUILD：该单测通过
- [x] 本 task 完成

## 9. 登记 · type: verify-build

### Task: 设计变更登记 · type: verify-build
- [x] Verify：`docs/architecture/design-change-ledger.md` 尚无本版 PDF 空态、页码明暗、外开圆钮三条
- [x] 只登记这三项视觉改动，不增删业务能力说明以外的条目
- [x] BUILD：登记文件可被现有架构文档守卫读到，且不含未实现的视觉承诺
- [x] 本 task 完成
