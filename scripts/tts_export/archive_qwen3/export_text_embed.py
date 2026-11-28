#!/usr/bin/env python3
"""
从 Qwen3-TTS-12Hz-0.6B-CustomVoice 的 model.safetensors 导出 text_embed.bin，
供 LightSpot 端侧 TTS 使用。格式：vocab_size(4), embed_dim(4), proj_out(4) + table + W + b (float32)。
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
    ap.add_argument("--output", type=str, default=None, help="输出 text_embed.bin 路径，默认 checkpoint_dir/text_embed.bin")
    ap.add_argument("--v1_4bit", action="store_true", help="输出 v1 4bit 量化格式（TEmb magic）")
    args = ap.parse_args()

    path = os.path.join(args.checkpoint_dir, "model.safetensors")
    if not os.path.isfile(path):
        raise SystemExit(f"未找到: {path}")

    out_path = args.output or os.path.join(args.checkpoint_dir, "text_embed.bin")

    import torch
    with safe_open(path, framework="pt", device="cpu") as f:
        # talker.model.text_embedding [151936, 2048]
        text_embed = f.get_tensor("talker.model.text_embedding.weight")
        # talker.text_projection: fc2 2048->1024，端侧用 table + 单层 proj
        fc2_w = f.get_tensor("talker.text_projection.linear_fc2.weight")  # [1024, 2048]
        fc2_b = f.get_tensor("talker.text_projection.linear_fc2.bias")     # [1024]

    def to_f32(t):
        if hasattr(t, "float"):
            t = t.float()
        return t.numpy().astype("float32")

    vocab_size, embed_dim = text_embed.shape
    proj_out = fc2_b.shape[0]
    # 端侧计算 out = row @ W^T + b，即 W 存 [embed_dim, proj_out]
    W = to_f32(fc2_w).T  # [2048, 1024]
    b = to_f32(fc2_b)
    table = to_f32(text_embed)

    if args.v1_4bit:
        # v1: magic TEmb, version=1, vocab_size, embed_dim, proj_out, 4bit 量化 table 与 W
        def write_4bit_block(f, data):
            # 每块 64 元素，min/max(float32) + 32 字节 nibbles
            data = data.flatten()
            n = len(data)
            for i in range(0, n, 64):
                block = data[i:i+64]
                mn, mx = float(block.min()), float(block.max())
                scale = (mx - mn) / 15.0 if mx > mn else 0.0
                nibbles = []
                for j in range(len(block)):
                    v = int(round((block[j] - mn) / scale)) if scale else 0
                    nibbles.append(max(0, min(15, v)))
                f.write(struct.pack("ff", mn, mx))
                for j in range(0, len(nibbles), 2):
                    b = nibbles[j] | (nibbles[j+1] << 4) if j+1 < len(nibbles) else nibbles[j]
                    f.write(bytes([b]))
                # pad to 32 bytes
                written = 8 + (len(block) + 1) // 2
                f.write(bytes(32 - written))
        with open(out_path, "wb") as fp:
            fp.write(b"TEmb")
            fp.write(struct.pack("B", 1))
            fp.write(struct.pack("iii", vocab_size, embed_dim, proj_out))
            write_4bit_block(fp, table)
            write_4bit_block(fp, W)
            fp.write(b.tobytes())
        print(f"Wrote v1 4bit: {out_path} (vocab={vocab_size}, embed_dim={embed_dim}, proj_out={proj_out})")
    else:
        with open(out_path, "wb") as fp:
            fp.write(struct.pack("iii", vocab_size, embed_dim, proj_out))
            fp.write(table.tobytes())
            fp.write(W.tobytes())
            fp.write(b.tobytes())
        print(f"Wrote: {out_path} (vocab={vocab_size}, embed_dim={embed_dim}, proj_out={proj_out})")

if __name__ == "__main__":
    main()
