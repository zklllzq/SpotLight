## ADDED Requirements

### Requirement: Article image display size follows decoded pixels

正文图片的展示尺寸 MUST 以解码后的像素为准，MUST NOT 仅凭网页标出的很小宽高把内容图拉成整栏。网页尺寸很小但解码长边明显高于行内阈值的，MUST 按内容图铺栏宽，只缩小，MUST NOT 放大超过解码像素。解码后仍是小图标的，MUST 按固有尺寸显示，宽度不超过栏宽，MUST NOT 拉成整栏。SVG MUST NOT 以零尺寸解码。解码失败或超时后 MUST 结束转圈，槽位用固有尺寸。srcset 没有更大位图、只剩 SVG 时 MUST 保留该 SVG。近白或透明的正常插图 MUST NOT 被空白检测丢弃；只有明确的占位图可以丢。正文图 MUST 仍走现有单一入口，不得另开一套图画法。调整展示尺寸 MUST NOT 改变现有手势：单击进入全屏，长按播放实况，优先级保持现状。

#### Scenario: Mislabeled content image stays visible in the body

- **WHEN** 网页把一张图标成约 40px，但解码长边明显高于行内阈值
- **THEN** 正文 MUST 按内容图铺栏宽显示该图
- **AND** MUST NOT 只在全屏里才看得见

#### Scenario: True icon is not stretched

- **WHEN** 解码后仍是小图标
- **THEN** 正文 MUST 按固有尺寸显示
- **AND** MUST NOT 拉成整栏灰框

#### Scenario: SVG decode uses a positive size

- **WHEN** 正文解码 SVG
- **THEN** 请求宽高 MUST 大于 0
- **AND** 失败或超时后 MUST 结束转圈

#### Scenario: Tap and long-press stay the same

- **WHEN** 正文图只是改了展示尺寸
- **THEN** 单击 MUST 仍进入全屏
- **AND** 长按 MUST 仍播放实况
- **AND** MUST NOT 对调这两种手势

#### Scenario: Srcset with only an SVG keeps that SVG

- **WHEN** srcset 里没有更大的位图，只剩一个 SVG
- **THEN** 系统 MUST 保留该 SVG 作为候选
- **AND** MUST NOT 因域名丢掉唯一图标

### Requirement: Duplicate leading heading is removed once

交给正文列表之前，若开头标题块与页面展示标题在折叠空白后相同，系统 MUST 去掉这份标题块，只留页面大标题。连续相同的开头标题同样只留页面大标题。MUST NOT 按站点判断。

#### Scenario: Same opening heading is not shown twice

- **WHEN** 正文第一块标题与页面展示标题规范化后相同
- **THEN** 列表 MUST 只显示页面大标题
- **AND** MUST NOT 再画一份相同标题块

### Requirement: Fullscreen handoff pauses the embedded video without clearing owner

内嵌直链视频进入全屏前 MUST 先暂停，并记下进度，MUST NOT 用只清 owner 的 release 代替暂停。全屏回来后 MUST NOT 自动把内嵌播放器播回去。一篇里的其它视频块不受这一条的暂停影响以外的状态改写。

#### Scenario: Embedded video is paused before fullscreen

- **WHEN** 用户从正在播放的内嵌直链视频打开全屏
- **THEN** 内嵌播放 MUST 先暂停
- **AND** owner MUST 仍在，直到全屏播放器按既有规则接管

#### Scenario: Return does not autoplay the embed

- **WHEN** 用户从全屏回到正文
- **THEN** 该内嵌视频 MUST NOT 自动继续播放

### Requirement: External video open uses the unified circle button

不支持应用内播放时，外部打开入口 MUST 使用现成统一圆形按钮，放在封面上，走现成按压形变和现成毛玻璃。MUST NOT 新加 Backdrop 或 HDR 层，MUST NOT 给视频封面打 HDR 角标。没有封面时 MUST 仍使用同一圆钮，不得另做一套按钮。文案「外部打开 / 此来源暂不支持应用内播放」MUST 保留。外开 MUST 仍走现有的平台外链路径。

#### Scenario: External open is a unified circle on the cover

- **WHEN** 视频块不能在应用内播放且有封面
- **THEN** 外部打开 MUST 是统一圆形按钮
- **AND** MUST 采该封面，而不是私有灰底图标

### Requirement: YouTube embed uses the article origin and falls back to external open

YouTube 嵌入 MUST 用文章页来源作为 iframe 文档基址，MUST NOT 用与文档来源不一致的伪造 Referer 做顶层导航。播放器回调 100、101、150、152 或 153 时，全屏页 MUST 改为外部打开，使用同一统一圆钮。系统 MUST NOT 把停在错误页当成播放成功。不保证应用内能播成。

#### Scenario: Embed base is the article URL

- **WHEN** 全屏打开一条 YouTube 嵌入
- **THEN** iframe 文档基址 MUST 来自该文章链接
- **AND** MUST NOT 只靠伪造的 youtube.com Referer

#### Scenario: Player error becomes external open

- **WHEN** 播放器回调 152、150 或 153
- **THEN** 全屏页 MUST 显示外部打开
- **AND** MUST NOT 停在错误页

### Requirement: PDF loading uses the unified empty illustration

PDF 正在下载或阅读器尚未画出时，正文区 MUST 使用统一空态，文案为「正在下载并加载 PDF 文件」；本地已缓存时为「正在打开已缓存的 PDF」，判断缓存 MUST NOT 在主线程读盘。插画 MUST 复用统一层已有的灯柱绘制。MUST NOT 在这一阶段画出文章标题，MUST NOT 用透明度把阅读器藏起来。失败态 MUST 保持「无法打开这份 PDF」。普通文章的加载占位 MUST NOT 改成这一空态。阅读线页内比例、关篇释放 MUST 保持现有契约。

#### Scenario: PDF download does not show the article title

- **WHEN** PDF 正在下载或阅读器尚未画出第一帧
- **THEN** 正文区 MUST 显示统一空态和「正在下载并加载 PDF 文件」
- **AND** MUST NOT 显示文章标题

### Requirement: PDF page chrome follows backdrop luminance

PDF 页码胶囊和滑块 MUST 按指示器所在位置已有背板的亮度选择亮色或暗色，切换用溶解，滑块与胶囊一起变。MUST NOT 为此新建采样层。深色页与浅色页都 MUST 按该亮度选择，不得写死只适配白页。

#### Scenario: Light page uses dark chrome

- **WHEN** 页码指示器底下的已有背板偏亮
- **THEN** 胶囊和滑块 MUST 使用暗色铬

#### Scenario: Dark page uses light chrome

- **WHEN** 页码指示器底下的已有背板偏暗
- **THEN** 胶囊和滑块 MUST 使用亮色铬

### Requirement: JavaScript shells and HTTP 5xx render the original page into the body

正文若只是「需要 JavaScript」一类空壳（含 noscript 中的这段），MUST NOT 当作就绪正文，MUST NOT 写入可复用成功缓存。已缓存的这类正文下次打开 MUST 重判，MUST NOT 直接当成功正文展示。空壳或 5xx 且没有可读 HTML（含 520）时，用户打开文章 MUST 直接在现有浏览器通道渲染原网页，并把渲染出的全文解析进正文，MUST NOT 先给恢复提示等用户点。渲染后仍取不到可读正文时，MUST 把原网页直接展示给用户，MUST NOT 只留标题和占位块。后台预取 MUST NOT 弹出原网页。人机验证 MUST 仍走现有窗口，MUST NOT 另开 API。

#### Scenario: JavaScript shell is not ready text

- **WHEN** 拉到的正文只是需要 JavaScript 的空壳
- **THEN** 系统 MUST NOT 把它记为可复用的成功正文
- **AND** MUST 走浏览器渲染原网页取全文

#### Scenario: HTTP 520 renders the original page

- **WHEN** 用户打开文章，拉正文得到 520 或其它 5xx 且没有可读 HTML
- **THEN** 系统 MUST 立刻在浏览器通道渲染原网页并解析全文进正文
- **AND** MUST NOT 先显示恢复提示
