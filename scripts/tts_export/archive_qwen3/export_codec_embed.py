#!/usr/bin/env python3
"""
从 Qwen3-TTS-12Hz-0.6B-CustomVoice 的 model.safetensors 导出 codec_embeddings_bf16.bin，
供 LightSpot 端侧 TTS talker 自回归解码查表。格式：3072 x 1024，bf16（每值 2 字节）。
"""
import argparse
import os
import struct

try:
    from safetensors import safe_open
except ImportError:
    raise SystemExit("pip install safetensors")

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--checkpoint_dir", type=str, required=True, help="Qwen3-TTS CustomVoice 目录（含 model.safetensors）")
    ap.add_argument("--output", type=str, default=None, help="输出 codec_embeddings_bf16.bin 路径")
    args = ap.parse_args()

    path = os.path.join(args.checkpoint_dir, "model.safetensors")
    if not os.path.isfile(path):
        raise SystemExit(f"未找到: {path}")

    out_path = args.output or os.path.join(args.checkpoint_dir, "codec_embeddings_bf16.bin")

    with safe_open(path, framework="pt", device="cpu") as f:
        # talker.model.codec_embedding [3072, 1024]
        codec_embed = f.get_tensor("talker.model.codec_embedding.weight")

    if hasattr(codec_embed, "float"):
        arr = codec_embed.float().numpy().astype("float32")
    else:
        arr = codec_embed.numpy().astype("float32")

    def float32_to_bf16(x):
        import numpy as np
        u = x.view(np.uint32)
        u >>= 16
        return u.astype(np.uint16)

    bf16 = float32_to_bf16(arr)
    with open(out_path, "wb") as fp:
        fp.write(bf16.tobytes())

    vocab_size, dim = arr.shape
    print(f"Wrote: {out_path} (vocab={vocab_size}, dim={dim}, {os.path.getsize(out_path)/1024/1024:.1f} MB)")

if __name__ == "__main__":
    main()
