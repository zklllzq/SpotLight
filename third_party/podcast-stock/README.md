# 播客片头 / BGM 源曲（不入库）

用户指定从爱给网曲目中剪辑三类片头与 BGM。源 MP3 不提交仓库。

| 类型 | 文件 |
|---|---|
| 文章 | `jian-yue-gaoxiao-chanpin-zhanshi.mp3` 或 `简约高效-产品展示_爱给网_aigei_com.mp3` |
| 每日 | `qingsong-mingkuai-yangguang.mp3` 或 `轻松明快商业配乐阳光氛围-A_爱给网_aigei_com.mp3` |
| 话题 | `xiandai-donggan-jiezou-zhangli.mp3` 或 `现代动感商业配乐节奏张力-A_爱给网_aigei_com.mp3` |

放入本目录后执行：

```bash
python3 scripts/generate-podcast-audio-assets.py
```

也可把三首原文件放在 `~/Downloads/`，脚本会按中文文件名回退查找。
