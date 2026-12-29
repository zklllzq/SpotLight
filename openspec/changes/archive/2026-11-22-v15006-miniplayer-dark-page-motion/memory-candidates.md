# Memory Candidates

- [用户强调] 子页返回、弹窗上关掉弹窗的按钮、面板上收起面板的按钮，光晕要比普通点击更快散完；普通点击的 640ms 不得改短。用户已选现成的离开更快一档，平时点击不动。 | scene: glow-release-keep-feel | source: Phase1 | confidence: high
- [边界与禁区] 迷你播放器上下缘光若参照「邻居内缘光 / 融球」，会把 mem-119 已否决并要求拆干净的效果加回来。只能参照底岛外条现有上下内缘光。 | scene: fusion-visual-veto-full-strip | source: Phase2 | confidence: high
- [实现陷阱] Compose 1.12 读窗口坐标的函数漏掉布局阶段负向摆放，必须走坐标链，禁止固定像素补偿。已写入 mem-294，Phase 7 不要再开一条。 | scene: compose-112-window-coord-cache | source: Phase5 | confidence: high
- [实现陷阱] 播客全页收起禁止倒放展开曲线。该曲线前段走完绝大部分，倒放后后段会陡，再叠一段淡出就更短。收起和展开必须成对看整段。 | scene: podcast-collapse-curve | source: Phase5 | confidence: high
- [实现陷阱] 迷你播放器只跟底板左缘平移以保住间距，禁止跟着滑块缩放。修播放器不得拆掉底岛玻璃层上 main 已有的按压缩放。 | scene: miniplayer-plate-gap | source: Phase5 | confidence: high
- [实现陷阱] 播客全页溶成迷你播放器只允许挂在迷你播放器那条路径。从卡片打开再收回不得套上播放器图标和玻璃。 | scene: podcast-card-dissolve-leak | source: Phase5 | confidence: high
- [实现陷阱] 收回落点一条路径一条口径。为修播客全页而在所有收回上加「位置差不多就别改」，会把资讯页收回播客卡片钉在偏右的旧位置。 | scene: return-rect-shared-path | source: Phase5 | confidence: high
- [实现陷阱] 迷你播放器停止倒计时禁止先 `player.stop()`，否则再点 `resume()` 不会重新 prepare，之后无法播放。圆环走完才消失并真正停止。停止图标禁止改成红色。 | scene: miniplayer-stop-countdown | source: Phase5 | confidence: high
- [实现陷阱] 「收起光晕更快」不得把返回按钮从 640ms 压到约 220ms。返回这条对照日志里的毫秒，并沉在父栏下面。 | scene: back-glow-not-dismiss-fast | source: Phase5 | confidence: high
- [用户强调] 迷你播放器进度环在手指还按着卡片进度条时跟着转，真机否决。只回退这一笔；松手、快进、快退后的缓动保留。 | scene: miniplayer-ring-scrub | source: Phase5 | confidence: high
- [测试与验证] 调试会话门禁若只听安装事件，会漏记同日重装，把旧 session 当成新的。安装时间以 `dumpsys package lastUpdateTime` 为准。 | scene: debug-session-install-time | source: Phase5 | confidence: high
- [历史反复] 同一偏移连续用静止位置、右栏起点、滚回眼前去补，正式包上会反复回归。再出现先读这次安装之后的坐标日志，禁止再加固定补偿。 | scene: compose-112-window-coord-cache | source: Phase5 | confidence: high
