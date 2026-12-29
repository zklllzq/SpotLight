# STOP_1 全文 — v15007-landscape-left-island

## 阶段

phase 1 · `req/v15007-landscape-left-island` · `openspec/changes/v15007-landscape-left-island/.req-deliver-state.json`

## 一句话

横屏左侧现在是一条满高的毛玻璃，TAB 和迷你播放器铺在上面；竖屏 TAB 已是一条浮着的底岛。这次是去掉满高板，改成竖着的同一条岛，并让父栏顶板铺到屏幕左边缘、在岛前提前把模糊收掉。

## 核心问题 / 约束 / 风险

- 问题：左栏整板和竖屏底岛不是同一套；播放器在横屏没有跟着一块底板保持间距；顶板被左栏宽挡住，到不了屏幕左边缘。
- 约束：图标文字方向和摄像头绕开保持现在的左栏；玻璃仍只用现有方案；播放器是岛的兄弟、自己不缩放；左滑还是同一张卡；这一关不改版本号。
- 风险：一条岛可能盖住摄像头；顶板伸过左栏和旧规矩相反；播放器若仍只是左栏列里的第一项，间距不会跟竖屏一样。

## graphify

图已存在。query 落到左栏 TAB、列表伸进左栏、迷你播放器/底岛、左栏底板和顶板这几处。没有重建图。

## investigator

本机没有该技能包，未跑。入口已由 query 和直接阅读盖住。

## 已确认（本关生效）

- 项目：LightSpot
- 名字：横屏左栏改成竖向底岛
- 分支：已新建 `req/v15007-landscape-left-island`
- 摸需求的方式：先看代码，再把需求讲清楚
- 版本目标：1.5.0.07 / 15007（尚未写入 gradle）

## 未决

1. 摄像头那一段，竖着的底岛让出空档，图标仍分成上下两截。
2. 岛离屏幕上下的留白，用竖屏底岛左右那套算法（最少 16，最多 96）。
3. 父栏顶板按这次新要求铺到屏幕左边缘，伸进左栏的一段在岛和播放器之前把模糊收到 0。这和「顶栏玻璃不能画过左栏」的旧规矩相反，只在这里破例。
4. 按下会放大，跟着竖屏底岛，不再把整条左栏当成不能放大的板。
5. 产品形态：手机 App。
6. 过关后去挑需求漏洞。

## 拟写入的文件

不写方案文件。

## 产出

- `openspec/changes/v15007-landscape-left-island/explore-notes.md`
- `openspec/changes/v15007-landscape-left-island/.req-deliver-state.json`
- `openspec/changes/v15007-landscape-left-island/memory-candidates.md`
- `openspec/changes/v15007-landscape-left-island/summaries/STOP_1.md`
