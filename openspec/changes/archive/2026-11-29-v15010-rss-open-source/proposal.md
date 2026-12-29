## Why

这一版要推到个人 GitHub 仓库开源。现在 RSS 认源和图片地址不完整，摘要卡收起按钮贴边，弹窗里的光标耳朵被内容区底边截断，而且构建脚本里写死了 DeepSeek 和火山的私人密钥。密钥不先清掉，仓库不能公开。

## What Changes

- RSS：现有解析仍负责已认识的 RSS 2.0 和 Atom。库只在根节点是 RDF，或 Atom 缺封面且原文有媒体标签时补封面或条目。每个源都把正文图片地址写入 `imageUrls`，去掉只给 IT之家 的判断。相对地址只补缺协议的图。RSS 正文已达标不抽原页。添加源只有唯一一条候选才采用。订阅列表仍走现有个人配置，不另做导入导出。
- 摘要卡：收起按钮与展开按钮使用同一套距内容区底边和右边的间距。不改玻璃。
- 弹窗输入框：焦点后的光标耳朵不被内容区底边截断。不改弹窗宽高和内容区尺寸，不改渐隐裁切方式，不新开玻璃采样或高动态层。
- **BREAKING** 云密钥：删除 DeepSeek 与火山私人字段的写死默认值（API Key、应用编号、访问密钥、实例号）。没填就不可用，不再回退内置值。去掉「恢复默认 / 重置」按钮。资源号 `volc.service_type.10050` 和文档固定 App-Key 保留为代码里的固定值，不进设置。应用编号、访问密钥、实例号与火山 API Key 作为一套保存，历史也是一整套，可删除某一套。这些字段进入现有个人配置导入导出。
- 文档：README 重写为 GitHub 首页介绍。UPGRADE 只留 1.5.0.10 全文，以及 1.1、1.2、1.3、1.4 各一条总结。
- 版本：versionName `1.5.0.10`，versionCode `15010`。
- 仓库：所有者为已登录账户 `zklllzq`。仓库名和公开或私有尚未指定，未指定前不创建、不推送。

## Capabilities

### New Capabilities

- `rss-feed-reading`: 端侧 RSS 读取补强：RDF 与缺封面的补齐、每个源的图片地址副本、相对地址、抽正文门槛、唯一候选才添加。

### Modified Capabilities

- `summary-card-collapsed-height`: 展开后的收起按钮与展开按钮距内容区边缘的间距一致。
- `unified-text-field-handle`: 弹窗内容区不得截断聚焦后的光标耳朵。
- `deepseek-cloud-search`: 不再使用内置 DeepSeek 密钥。
- `podcast-cloud-doubao`: 火山私人字段只认用户保存的一套；固定资源号和 App-Key 仍留在代码里；移除恢复内置值。
- `config-import-export`: 导入导出火山的一整套私人字段，不导出未保存的内置回退。

## Impact

- 解析与添加源：`FeedRepositoryRssParse.kt`、RSS 设置页。新增 Apache 依赖 RSS-Parser、Readability4J，不拉低现有 OkHttp。
- 摘要卡：`SummaryCardBodyBlocks.kt`。核对推理详情里同一套偏移，摘要卡范围外不顺手改行为。
- 弹窗与输入框：`UnifiedTextField.kt`、`UnifiedDialog.kt` 的内容区裁切。不改采样层。
- 密钥：`app/build.gradle.kts`、`DeepSeekDataStore.kt`、`VolcEngineTtsDataStore.kt`、`VolcEngineTtsApi.kt`、`CloudLlmSettingsScreen.kt`。守卫里强迫保留 `BuildConfig` 密钥字样的断言要改掉。
- 配置：`ConfigExportImport.kt` 与导入处理。
- 命令目录：新设置项要有命令，已有命令终点不改。
- 文档与版本：`README.md`、`UPGRADE.md`、`app/build.gradle.kts`。
- 不改封面预热张数、列表重组、速览快照、着色器缓存、来源 logo 记忆算法。

## 项目记忆合规

- mem-077、mem-001、mem-078：耳朵溢出裁切，不改弹窗尺寸，不把渐隐改回裁切正文。
- mem-076、mem-003、mem-095、mem-100、mem-194：不新增玻璃采样层和高动态层，不降视觉。
- mem-059：摘要卡只改收起按钮间距，不换玻璃来源。
- mem-235、mem-154、mem-090：RSS 不改发布时间解析，不改 OkHttp，不改冷启动快照标记。
- mem-083：1.5.0.10 写全本版主题；更早的大版按用户要求各一条。
- mem-247：新设置操作走自己的命令，不用清理数据的删除当通用确认。
