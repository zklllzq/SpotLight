# Memory Candidates

- kind: recurring | scene: dcs-feed-no-raw-fallback | text: Feed 卡禁止未格式化原文顶上；刚刷到须在写入管线算一次落盘一次后再进可见列表 | source: v14805 STOP_2
- kind: constraint | scene: dcs-upgrade-full-rewrite | text: FORMATTER_VERSION 升级须覆盖安装窗内写完文章+Feed 展示副本再进首页；新安装不扫空库 | source: v14805 STOP_1/2
- kind: constraint | scene: dcs-sidecar-lifetime | text: 哪份资讯原文被清就删对应展示副本；单篇重载只删文章副本，不要把 Feed 副本无条件塞进删正文块 | source: v14805 plan §15
- kind: pitfall | scene: dcs-feed-title-table-no-replace | text: Feed 展示标题表须合并不得整表替换；冷启动禁止先扫译文分片再读已落盘标题 | source: v14805 Phase5 真机
- kind: constraint | scene: dcs-no-scroll-freeze-titles | text: 禁止滑动时冻结整张标题表；标题到了就合并，避免该更新的信息不更新 | source: v14805 用户否决
- kind: process | scene: dcs-identity-skip-sidecar-deferred | text: 规范串与原文相同就跳过读副本：先不改；收益不明显且 miss 易空标题 | source: v14805 用户确认先不改
- kind: constraint | scene: circle-button-chrome-match-capsule | text: 顶栏/卡内圆钮玻璃、描边、阴影须与胶囊同源（BackgroundLayer+Foreground；顶栏 floating / 卡内 0.5dp）；圆钮平台阴影 clip=true 防八边形，禁止径向软阴影另起一套，禁止为对齐关 blur/关形变 | source: v14805 Phase6 真机 UI
