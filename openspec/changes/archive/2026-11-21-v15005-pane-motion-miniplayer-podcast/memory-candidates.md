# Memory Candidates

- [实现陷阱] 横屏未选中栏目的子页若仍登记系统返回，一次返回会先关掉背后那一栏 | scene: landscape-back-hidden-tab | source: Phase1 v15005 | confidence: high
- [实现陷阱] 子页收回入口只记窗口坐标和短新鲜度，转屏拆树后对不上新布局里的入口 | scene: rotation-grow-origin | source: Phase1 v15005 | confidence: high
- [架构锚点] 云端整次等待改为全部 60 秒，不再只给播客加长 | scene: cloud-call-timeout-60s | source: Phase2 v15005 | confidence: high
- [实现陷阱] 全屏改成从入口长出后，不能再按固定时长判断下层已被盖住；须等页面长满且不透明才停画，录首页快照时不停，也不许为修空白删掉停画 | scene: fullscreen-cover-skip-draw | source: Phase5 v15005 | confidence: high
