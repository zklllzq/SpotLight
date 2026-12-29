# manual-qa — article-content-video-fix

| 场景 | 步骤 | 期望 | 证据 | 状态 |
|------|------|------|------|------|
| ifanr 早报摘要同行 | 清块缓存 → 打开 ifanr 1670457 | 摘要 emoji+标题同行 | 单测 `ifanr_merges_small_icon` PASS | auto-partial |
| ifanr Switch2 标题+图 | 滚动 Switch2 段 | h3 样式 + Nintendo 图全宽 | 单测 `standalone_bold_line_promoted_to_heading` PASS | auto-partial |
| IT之家相关阅读 | 打开 ithome 969/499 | 「相关阅读」下可点链接 | 单测 `ithome_related_reading_link_preserved` PASS | auto-partial |
| 钛媒体头图 | 打开 tmtpost 8043821 | 头图全宽+图注 | 单测 `tmtpost_hero_image` + `ArticleImageBlockLayoutTest` PASS | auto-partial |
| 正文图二次无闪 | 打开含图文章 → 返回 → 再进 | 无 loading、无 crossfade 闪变 | `ArticleImageBlockCachedRevealTest` + `ArticleBodyImage` 三阶段；用户已验 OK | user-verified |
| IT之家懒加载图 | 打开 ithome 970/583 等 | 首次 loading、成图无闪；二次直出 | 单测 `ithome_lazy_image_*` PASS；用户已验 OK | user-verified |
| 全文 merge 无闪变 | 弱网打开长文 | 无硬切，平滑过渡 | `ArticleContentKeyTest` PASS | user-verified |
| B站 App 优先 | 装B站 → 视频块下方按钮 | 进 B站 App | `VideoPlatformLauncher` 单测 PASS | user-verified |
| 优酷 App 优先 | 装优酷 → 优酷视频块 | 进优酷 App 或 WebView+按钮 | Resolver youku PASS | user-verified |
| 爱奇艺 App 优先 | 装爱奇艺 → 爱奇艺块 | 进爱奇艺 App 或 WebView+按钮 | iframe iqiyi PASS | user-verified |
| 未装 App 回退 | 卸载对应 App → 同按钮 | 浏览器打开 HTTPS | 真机 | user-verified |
| mem-012 筛选回归 | 爱范儿→视频外跳→返回→切全部来源 | 列表恢复全量 | 真机 | user-verified |
| mem-014 腾讯封面 | 含 v.qq.com 文章 | 封面显示 | 真机 | user-verified |

## 自动化证据（2026-06-30）

- 设备：`31715590`（2026-06-30 最新 installDebug）
- 包名：`com.xmankevin.lightspot.debug` versionName **1.4.6.21-debug** versionCode **14621**
- 单测：`ArticleContentParserSiteFixturesTest` / `VideoPlatformLauncherTest` / `ArticleImageBlockLayoutTest` — BUILD SUCCESSFUL

## 真机验收 URL（清块缓存或删应用数据后打开）

1. ifanr 早报：`https://www.ifanr.com/1670457`
2. ifanr Switch2 正文：plan 内对应 Switch2 文章链接
3. IT之家：`https://www.ithome.com/0/969/499.htm`（或含相关阅读的同类文）
4. 钛媒体：`https://www.tmtpost.com/nictation/8043821.html`
