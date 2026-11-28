#!/usr/bin/env python3
"""
从 vocab.json 生成 tokenizer.txt，供 LightSpot 端侧 TTS 使用。
格式：第 i 行为 id=i 的 token（i 从 0 开始）。含换行的 token 会替换为空格。
"""
import argparse
import json
import os

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--checkpoint_dir", type=str, required=True, help="Qwen3-TTS 目录（含 vocab.json）")
    ap.add_argument("--output", type=str, default=None, help="输出 tokenizer.txt 路径")
    args = ap.parse_args()

    vocab_path = os.path.join(args.checkpoint_dir, "vocab.json")
    if not os.path.isfile(vocab_path):
        raise SystemExit(f"未找到: {vocab_path}")

    out_path = args.output or os.path.join(args.checkpoint_dir, "tokenizer.txt")

    with open(vocab_path, "r", encoding="utf-8") as f:
        vocab = json.load(f)

    id_to_token = {}
    for token, tid in vocab.items():
        id_to_token[int(tid)] = token

    max_id = max(id_to_token.keys()) if id_to_token else 0
    with open(out_path, "w", encoding="utf-8") as f:
        for i in range(max_id + 1):
            token = id_to_token.get(i, "")
            token = token.replace("\n", " ").replace("\r", " ")
            f.write(token)
            f.write("\n")

    print(f"Wrote: {out_path} ({max_id + 1} lines)")

if __name__ == "__main__":
    main()
