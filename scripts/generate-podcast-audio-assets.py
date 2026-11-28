#!/usr/bin/env python3
"""从用户指定的爱给网源曲剪出三类播客片头与 BGM。

片头取每首开头 8s；BGM 取同曲 8s 起到渐隐前的整段，循环时回到 8s（文件起点）。
源文件保持节目响度，播放音量只由 App 的 0%–30% 混音设置控制。
"""
from __future__ import annotations

import argparse
import hashlib
import math
import os
import shutil
import struct
import subprocess
import tempfile
import wave
from pathlib import Path

SAMPLE_RATE = 16_000
ASSET_VERSION = 14
MASTER_PEAK_DB = -6.0
# 循环接点等功率交叉：过短会跳能量，过长会糊。锁在 0.25–0.5s 内。
LOOP_XFADE_S = 0.35

REPO = Path(__file__).resolve().parents[1]
STOCK_DIR = REPO / "third_party/podcast-stock"
DOWNLOADS = Path.home() / "Downloads"

SOURCES = {
    "article": (
        "jian-yue-gaoxiao-chanpin-zhanshi.mp3",
        "简约高效-产品展示_爱给网_aigei_com.mp3",
    ),
    "daily": (
        "qingsong-mingkuai-yangguang.mp3",
        "轻松明快商业配乐阳光氛围-A_爱给网_aigei_com.mp3",
    ),
    "topic": (
        "xiandai-donggan-jiezou-zhangli.mp3",
        "现代动感商业配乐节奏张力-A_爱给网_aigei_com.mp3",
    ),
}

# (name, kind, source_key, start_s, duration_s)
# 片头=开头 8s；BGM=同曲从 8s 起到曲尾渐隐前（去掉静音尾巴），整段循环。
ASSETS = (
    ("podcast_intro_article", "intro", "article", 0.00, 8.00),
    ("podcast_intro_daily", "intro", "daily", 0.00, 8.00),
    ("podcast_intro_topic", "intro", "topic", 0.00, 8.00),
    ("podcast_bgm_article", "bgm", "article", 8.00, 42.75),
    ("podcast_bgm_daily", "bgm", "daily", 8.00, 61.00),
    ("podcast_bgm_topic", "bgm", "topic", 8.00, 107.75),
)


def require_bin(name: str) -> str:
    path = shutil.which(name)
    if not path:
        raise SystemExit(f"缺少 {name}。macOS: brew install {name}")
    return path


def resolve_source(key: str) -> Path:
    stock_name, downloads_name = SOURCES[key]
    env_dir = os.environ.get("LIGHTSPOT_PODCAST_STOCK_DIR")
    candidates = []
    if env_dir:
        candidates.append(Path(env_dir) / stock_name)
        candidates.append(Path(env_dir) / downloads_name)
    candidates.append(STOCK_DIR / stock_name)
    candidates.append(DOWNLOADS / downloads_name)
    for p in candidates:
        if p.is_file():
            return p
    raise SystemExit(
        f"找不到 {key} 源曲。请把爱给网 MP3 放到 {STOCK_DIR}/ 或 ~/Downloads/。"
        f"见 third_party/podcast-stock/README.md"
    )


def ffmpeg_cut(src: Path, dest: Path, start_s: float, duration_s: float) -> None:
    ffmpeg = require_bin("ffmpeg")
    dest.parent.mkdir(parents=True, exist_ok=True)
    cmd = [
        ffmpeg, "-y", "-i", str(src),
        "-ss", f"{start_s:.3f}",
        "-t", f"{duration_s:.3f}",
        "-ac", "1",
        "-ar", str(SAMPLE_RATE),
        "-c:a", "pcm_s16le",
        "-af", "highpass=f=40",
        str(dest),
    ]
    subprocess.run(cmd, check=True, capture_output=True)


def read_f32(path: Path) -> list[float]:
    with wave.open(str(path), "r") as wav:
        nch, sw, rate, n = wav.getnchannels(), wav.getsampwidth(), wav.getframerate(), wav.getnframes()
        raw = wav.readframes(n)
    if nch != 1 or sw != 2 or rate != SAMPLE_RATE:
        raise SystemExit(f"意外 WAV 格式: {path} ch={nch} sw={sw} sr={rate}")
    ints = struct.unpack("<" + "h" * (len(raw) // 2), raw)
    return [s / 32768.0 for s in ints]


def write_f32(path: Path, samples: list[float]) -> None:
    frames = bytearray()
    for x in samples:
        s = int(round(max(-1.0, min(1.0, x)) * 32767.0))
        frames += struct.pack("<h", s)
    with wave.open(str(path), "w") as wav:
        wav.setnchannels(1)
        wav.setsampwidth(2)
        wav.setframerate(SAMPLE_RATE)
        wav.writeframes(frames)


def exact_len(buf: list[float], n: int) -> list[float]:
    if len(buf) >= n:
        return buf[:n]
    return buf + [0.0] * (n - len(buf))


def normalize_peak(buf: list[float], peak_amp: float) -> None:
    peak = max((abs(x) for x in buf), default=0.0)
    if peak < 1e-9:
        return
    g = peak_amp / peak
    for i, x in enumerate(buf):
        buf[i] = x * g


def db_to_amp(db: float) -> float:
    return 10.0 ** (db / 20.0)


def seamless_loop(buf: list[float], fade_s: float = LOOP_XFADE_S) -> list[float]:
    n = len(buf)
    fade = min(n // 4, int(fade_s * SAMPLE_RATE))
    out = list(buf)
    # 把末尾 fade 与开头 fade 做等功率交叉，循环时能量从曲尾接到 8s 起点。
    for i in range(fade):
        t = i / max(1, fade)
        a = math.cos(t * math.pi / 2.0)
        b = math.sin(t * math.pi / 2.0)
        idx = n - fade + i
        out[idx] = buf[idx] * a + buf[i] * b
    tail = min(48, n // 8)
    first = out[0]
    for i in range(tail):
        w = (i + 1) / tail
        idx = n - tail + i
        out[idx] = out[idx] * (1.0 - w) + first * w
    return out


def fade_edges(buf: list[float], fade_in_s: float, fade_out_s: float) -> None:
    nin = min(len(buf), int(fade_in_s * SAMPLE_RATE))
    nout = min(len(buf), int(fade_out_s * SAMPLE_RATE))
    for i in range(nin):
        buf[i] *= i / max(1, nin)
    for i in range(nout):
        buf[len(buf) - 1 - i] *= i / max(1, nout)


def stats(buf: list[float]) -> tuple[float, float]:
    peak = max((abs(x) for x in buf), default=0.0)
    rms = math.sqrt(sum(x * x for x in buf) / max(1, len(buf)))
    return peak, rms


def amp_to_db(amp: float) -> float:
    if amp <= 1e-12:
        return -120.0
    return 20.0 * math.log10(amp)


def sha256(path: Path) -> str:
    h = hashlib.sha256()
    h.update(path.read_bytes())
    return h.hexdigest()


def build_one(
    name: str,
    kind: str,
    source_key: str,
    start_s: float,
    duration_s: float,
    src: Path,
    raw_dir: Path,
    tmp: Path,
) -> Path:
    wav16 = tmp / f"{name}_cut.wav"
    ffmpeg_cut(src, wav16, start_s, duration_s)
    buf = exact_len(read_f32(wav16), int(round(SAMPLE_RATE * duration_s)))
    if kind == "bgm":
        buf = seamless_loop(buf)
    else:
        fade_edges(buf, 0.02, 0.04)
    normalize_peak(buf, db_to_amp(MASTER_PEAK_DB))
    out = raw_dir / f"{name}.wav"
    write_f32(out, buf)
    peak, rms = stats(buf)
    print(
        f"{name}: src={src.name} {start_s:.2f}+{duration_s:.2f}s "
        f"peak={amp_to_db(peak):.1f}dBFS rms={amp_to_db(rms):.1f}dBFS "
        f"sha256={sha256(out)}"
    )
    return out


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("--out", type=Path, default=REPO / "app/src/main/res/raw")
    args = parser.parse_args()
    require_bin("ffmpeg")
    print(f"ASSET_VERSION={ASSET_VERSION}")
    print(f"master_peak_db={MASTER_PEAK_DB} (intro 与 BGM 同一响度；播放音量由 App 混音设置控制)")
    resolved = {key: resolve_source(key) for key in SOURCES}
    for key, path in resolved.items():
        print(f"source {key}={path}")
    with tempfile.TemporaryDirectory() as td:
        tmp = Path(td)
        for name, kind, source_key, start_s, duration_s in ASSETS:
            build_one(name, kind, source_key, start_s, duration_s, resolved[source_key], args.out, tmp)
    legacy = args.out / "podcast_intro_bed.wav"
    article = args.out / "podcast_intro_article.wav"
    legacy.write_bytes(article.read_bytes())
    print(f"podcast_intro_bed: copied from article sha256={sha256(legacy)}")


if __name__ == "__main__":
    main()
