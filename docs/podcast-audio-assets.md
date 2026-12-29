# 播客片头与背景音乐资产

版本：`PodcastIntroBed.ASSET_VERSION = 14`  
生成：`scripts/generate-podcast-audio-assets.py`  
管线：**从用户指定的爱给网源曲剪辑 → 16 kHz mono WAV**

## 来源

用户本轮指定用这三首作为三类播客的片头/BGM 素材，按段剪辑，不改编曲：

| 类型 | 爱给网曲目 | 片头 | BGM |
|---|---|---|---|
| 文章 | 简约高效-产品展示 | 0.00–8.00 s（开头） | 8.00–50.75 s（同曲至渐隐前，整段循环回 8 s） |
| 每日 | 轻松明快商业配乐阳光氛围-A | 0.00–8.00 s（开头） | 8.00–69.00 s（同曲至渐隐前，整段循环回 8 s） |
| 话题 | 现代动感商业配乐节奏张力-A | 0.00–8.00 s（开头） | 8.00–115.75 s（同曲至渐隐前，整段循环回 8 s） |

源 MP3 不入库，见 `third_party/podcast-stock/README.md`。发版使用须具备对应爱给网商业授权。

源文件片头与 BGM **同一峰值 -6 dBFS**，播放响度只由 App 的 0%–30% 混音设置控制。BGM 循环接点在文件末尾做 **0.35 s** 等功率交叉（`LOOP_XFADE_S`），把曲尾接到 8 s 起点，避免能量硬跳。

播放衔接：片头 PCM 尾 **1200ms 等功率减弱到静音**，结束后再接入 TTS（人声同样 1200ms 淡入）。动态 BGM 是独立叠加轨：在片头结束前 **1 秒**起等功率渐响到设置比例，片尾同样 **1 秒**渐隐（`PodcastBgmTimelinePolicy.FADE_MS`）。字幕 / `narrationStartMs` 对齐片头结束、人声开始。旧条目若已把交叉重叠烧进文件，需重新生成才会变成顺序衔接。BGM 从 raw 循环播放，已生成的条目不必重做 TTS 即可用新循环段。

## 文件

| 文件 | 时长 | 峰值 | SHA-256 |
|---|---|---|---|
| `podcast_intro_article.wav` | 8.0 s | -6.0 dBFS | `f65629ea358932e86fed0052660e18538e478639517f03482699df9ccc23111a` |
| `podcast_intro_daily.wav` | 8.0 s | -6.0 dBFS | `c2881d077ca547f4003a02225b74e4a6de462b7ef73412dbf4e750b6f0f9700b` |
| `podcast_intro_topic.wav` | 8.0 s | -6.0 dBFS | `b8d0385d4ed8815d1e48e2c8ea61b57e0ffaaf14dea5ee0dcc034a59d2e0824e` |
| `podcast_bgm_article.wav` | 42.75 s | -6.0 dBFS | `36cc7b30b910c6e52edab45cb0d7bebbdbd68db38509686e42a1cd3e44dcff78` |
| `podcast_bgm_daily.wav` | 61.00 s | -6.0 dBFS | `3a9fcd18444e89aabac134c3683ec23c753f63f2c017a7ba4074db52e90a8fdc` |
| `podcast_bgm_topic.wav` | 107.75 s | -6.0 dBFS | `943523e82321201168d3c774bdcfe1bfec2043ba42daa839e96047dffebe1d48` |
| `podcast_intro_bed.wav` | 同 article | 同 article | 同 article |

```bash
python3 scripts/generate-podcast-audio-assets.py
```
