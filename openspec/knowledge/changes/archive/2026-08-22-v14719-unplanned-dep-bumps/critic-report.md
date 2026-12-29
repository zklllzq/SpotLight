---
type: Review Report
title: Critic — v14719-unplanned-dep-bumps
description: Phase 2 需求挑战报告（req-to-deliver）。
tags: [req-to-deliver, critic, phase-2]
timestamp: 2026-08-22T05:30:00Z
change: v14719-unplanned-dep-bumps
---

## 需求挑战报告：计划外依赖升级 1.4.7.19

来源：修订后 `explore-notes.md` + 清单 + STOP_1 已锁定决策。只挑战、不给实现方案。

### 核心假设（需验证）

- **清单数字仍是「现在的稳定版」**：已选 `use-list-pins`。需求原文写过「落地前再核 Maven」。钉死 1.23.1 / 1.10.1 / 3.0.0 / 5.4.0 若上游已撤回或有必打补丁，本 change 会把已知坏版本写进 1.4.7.19。缺「钉清单」与「当时公开稳定线」是否仍重合的证据。
- **任务级 A→G 等于可归因**：同一 change、同一版本号、同一 PR/分支上「出红停该批」，并不能回答：用户拿到的 1.4.7.19 里究竟是 jsoup 还是 media3 弄坏了正文/播客。版本号只有一个，失败归因仍可能糊。
- **OkHttp 5.4.0 force 与 Coil 3.5.0 兼容**：catalog 强制本体 5.4.0 会压过 Coil 网络栈自己的 OkHttp。未验证「force 后图片/SVG/GIF 仍绿」这一假设。
- **core-ktx 1.19 对调用方透明**：1.19 起 KTX 并进 core。假设「只改 toml 就能 assemble」没有读过迁移说明，也没有点名哪些 `androidx.core.ktx` 扩展会消失。
- **未使用的 logging-interceptor 升了就等于 OkHttp 升了**：App 代码不引用该插件。真正的运行时面是裸 `OkHttpClient` + Retrofit + Coil。假设「E 绑定升插件」覆盖了证书、WAF Cookie、拦截器 API，缺运行时证据。
- **no-ui 仍能验 C/D**：surface 关了视觉审阅，但 Window 1.5 与 media3 1.10 的价值全在真机行为。假设「catalog 绿 + 手测清单」有人执行、有设备（含折叠），需求里没有角色与时间盒。

### 缺失场景

- **中批 compile-red**：A 已绿、D 红时，versionName 是否已是 1.4.7.19？守卫测试改到哪一时刻？用户装到的包是「半套升级」还是不允许出包？
- **D 与 E 都红**：禁止同 commit 混归因，但同一版本号发版时，是否允许只带 A–C 就叫 1.4.7.19？
- **无折叠屏 / 无耳机线控**：C、D 的验收场景在缺设备时怎么办？空白。
- **弱网 / 证书 / WAF**：OkHttp 5 可能改连接与拦截器；Feed/WebScraper/WAF registry 无异常路径描述。
- **`FeedApiService` 死代码、jsoup golden、`androidx.test:core/rules` 硬编码**：探索标 unanswered。Propose 若不处理，E/B/F 的范围是含糊的。
- **third_party/mnn**：同样用 logging-interceptor，明确非主交付。主 APK 解析是否仍可能被其 Gradle 干扰？未说。
- **F 升了但永不跑 connectedAndroidTest**：升级后的 androidTest 源码若编译失败，算不算本 change 红？主交付政策禁跑仪器化，缺「只解析 vs 要能 compile androidTest」边界。

### 优先级疑问

- **G macrobenchmark + 升 baselineprofile 插件** 对使用 1.4.7.19 的人有何 P0 价值？探索写「出红停 G、不挡 A–F」，又写 G 进本版本。若 G 红，1.4.7.19 还发不发？
- **F 测试栈** 对主 APK 运行时无感，却与 media3/Retrofit 抢同一版本号。P0 理由是「避免漂移」还是「必须本版做完」？
- **A 的四件小补丁** 与 **D/E 大跨度** 绑死同一发版：A 单独可先给用户的价值被 D/E 风险绑架。P0 是「清单一张表做完」还是「用户可感知的库先稳」？
- **改写 V14718 版本断言**：历史 change 的守卫被本版改掉后，回归「14718 工具链钉点」的能力是否还在？优先级里把「档案准确性」和「本版能绿」哪边当 P0？

### 用户故事矛盾

- **清单「禁止 A～G 塞进同一个巨型 PR」** vs **INIT `name-all-ag` + 一个 1.4.7.19**。任务级拆批没有取消「一个交付物」的矛盾：用户故事是「一次升完」还是「一批一事可回退」？
- **「计划外有更新全部按需升级」** vs **使用者故事（播客能播、正文能看、设置能存）**。F/G/未使用 logging 插件不在使用者故事里，却占用同一版本承诺。
- **no-ui** vs **C/D 必须真机冒烟**。没有界面需求，却有强界面回归。目标用户是维护者（catalog）还是终端用户（播放/分屏）？两条故事的「以便[价值]」不是同一个。
- **「出红停该批」** vs **「版本号调用已明示 1.4.7.19」**。若停在 D，还算不算交付 1.4.7.19？故事没有失败出口。

### 待解决清单（可写入 PRD 遗留问题）

- [ ] 清单钉死版本与「当前公开稳定线」不一致时，1.4.7.19 是否仍强制用清单数字？
- [ ] 中批失败时：版本号、pin 守卫、是否允许发「缺 D/E/G 的 1.4.7.19」？
- [ ] OkHttp 5.4.0 force 与 Coil 3.5.0 / 自定义 Interceptor / WAF 路径失败时，本 change 算谁的红？
- [ ] G（及插件）红时，1.4.7.19 是否仍可宣布完成？
- [ ] F 是否要求 `:app:compileDebugAndroidTest` 绿，还是只改 toml？
- [ ] unanswered 三项（FeedApiService、jsoup golden、test core/rules）进不进本 change 范围？
- [ ] no-ui 下 C/D 真机冒烟的最低设备矩阵（直板旋转 / 分屏 / 折叠 / 播客后台）是什么？缺设备是否允许 defer？
- [ ] 改写 V14718 版本断言后，如何证明 14718 工具链钉点没有被连带改坏？

### 记忆回归检查

| id | 本需求是否可能再犯 | 映射 |
|----|-------------------|------|
| mem-145 | 一 change 整包 A～G，与「勿一次整包难归因」同类；任务级拆批是否够，未经失败演练 | stop2-d-1 |
| mem-087 / mem-003 | 大跨度库 compile-red 时再次用关 Haze / tint-only / 降动效换绿 | stop2-d-2 |
| mem-042 | 某批红了之后整文件 restore / 对齐 HEAD 撤升级 | stop2-d-3 |
| mem-083 | UPGRADE 只写「依赖升级」薄摘要，不覆盖 A～G 与玻璃冻结 | stop2-d-4 |
| mem-056 | 依赖升级无 RED（先改 toml 再补守卫），TDD 不同步 | stop2-d-5 |
| mem-109 / mem-105 | 借 Window 1.5 改旋转/冻结/分栏树，而不只动 AdaptiveInfo | stop2-d-6 |
| mem-002 / 正文 HTML | jsoup 语义变了导致图/块/译文错，却拿「只升库」当没 UI | stop2-d-7 |
| mem-047 | 玻璃/拆批/禁回滚只写在会话里，不进 spec/tasks | stop2-d-8 |
