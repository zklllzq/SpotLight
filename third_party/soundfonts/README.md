# SoundFont（本地渲染用，不入库）

片头/BGM 由 `scripts/generate-podcast-audio-assets.py` 写成 MIDI，再用 **FluidSynth + FluidR3 GM** 真实采样合成。

## 获取

```bash
curl -L -o /tmp/fluid-soundfont-gm.deb \
  "https://mirrors.tuna.tsinghua.edu.cn/debian/pool/main/f/fluid-soundfont/fluid-soundfont-gm_3.1-6_all.deb"
mkdir -p /tmp/sf2-deb && cd /tmp/sf2-deb
ar x /tmp/fluid-soundfont-gm.deb && tar -xf data.tar.*
mkdir -p "$OLDPWD/third_party/soundfonts"
cp usr/share/sounds/sf2/FluidR3_GM.sf2 "$OLDPWD/third_party/soundfonts/"
```

也可设置 `LIGHTSPOT_SOUNDFONT` 指向本机 `.sf2`。

授权：FluidR3 GM 随 Debian `fluid-soundfont-gm` 分发（MIT）；本仓库只提交渲染后的原创 MIDI 波形，不提交音色库文件。
