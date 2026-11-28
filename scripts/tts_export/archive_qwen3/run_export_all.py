#!/usr/bin/env python3
"""
一键：从本地 Qwen3-TTS-12Hz-0.6B-CustomVoice 目录导出 text_embed.bin、codec_embeddings_bf16.bin、
tokenizer.txt，并可选将「你本地的 ONNX 目录」转为 MNN（4bit）。全程使用本地资源，不下载。

用法:
  # 仅导出 bin + tokenizer（必须）
  python run_export_all.py --checkpoint_dir /path/to/Qwen3-TTS-12Hz-0.6B-CustomVoice --output_dir /path/to/out

  # 若你已有从本地模型导出的 ONNX 目录，再转 MNN
  python run_export_all.py --checkpoint_dir /path/to/CustomVoice --output_dir /path/to/out --onnx_dir /path/to/你的ONNX目录 --convert_mnn
"""
import argparse
import os
import shutil
import subprocess
import sys

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--checkpoint_dir", type=str, required=True, help="Qwen3-TTS CustomVoice 目录（含 model.safetensors, vocab.json）")
    ap.add_argument("--output_dir", type=str, required=True, help="输出目录（将写入 text_embed.bin, codec_embeddings_bf16.bin, tokenizer.txt 等）")
    ap.add_argument("--text_embed_v1_4bit", action="store_true", help="text_embed.bin 使用 v1 4bit 量化格式")
    ap.add_argument("--onnx_dir", type=str, default=None, help="你本地已有的 ONNX 目录（含 talker_prefill.onnx, code_predictor.onnx, vocoder.onnx），用于转 MNN")
    ap.add_argument("--convert_mnn", action="store_true", help="将 --onnx_dir 中的 ONNX 转为 MNN 4bit 并写入 output_dir")
    ap.add_argument("--skip_bins", action="store_true", help="跳过导出 bin/tokenizer（仅做 ONNX->MNN）")
    args = ap.parse_args()

    if not os.path.isdir(args.checkpoint_dir):
        print("checkpoint_dir 不存在:", args.checkpoint_dir)
        sys.exit(1)

    os.makedirs(args.output_dir, exist_ok=True)

    if not args.skip_bins:
        # 1. text_embed.bin
        subprocess.run(
            [sys.executable, os.path.join(SCRIPT_DIR, "export_text_embed.py"),
             "--checkpoint_dir", args.checkpoint_dir,
             "--output", os.path.join(args.output_dir, "text_embed.bin")] +
            (["--v1_4bit"] if args.text_embed_v1_4bit else []),
            check=True,
        )
        # 2. codec_embeddings_bf16.bin
        subprocess.run(
            [sys.executable, os.path.join(SCRIPT_DIR, "export_codec_embed.py"),
             "--checkpoint_dir", args.checkpoint_dir,
             "--output", os.path.join(args.output_dir, "codec_embeddings_bf16.bin")],
            check=True,
        )
        # 3. tokenizer.txt
        subprocess.run(
            [sys.executable, os.path.join(SCRIPT_DIR, "gen_tokenizer_txt.py"),
             "--checkpoint_dir", args.checkpoint_dir,
             "--output", os.path.join(args.output_dir, "tokenizer.txt")],
            check=True,
        )
        # 可选：复制 vocab/merges 供参考
        for name in ["vocab.json", "merges.txt", "tokenizer_config.json"]:
            src = os.path.join(args.checkpoint_dir, name)
            if os.path.isfile(src):
                shutil.copy2(src, os.path.join(args.output_dir, name))

    onnx_dir = args.onnx_dir
    if args.convert_mnn:
        if onnx_dir and os.path.isdir(onnx_dir):
            subprocess.run(
                [sys.executable, os.path.join(SCRIPT_DIR, "convert_onnx_to_mnn.py"),
                 "--onnx_dir", onnx_dir,
                 "--output_dir", args.output_dir],
                check=False,
            )
        else:
            # 直接从 checkpoint 转 MNN（内部临时 ONNX，不向用户暴露）
            print("从 checkpoint 直接转 MNN（内部使用临时 ONNX）...")
            r = subprocess.run(
                [sys.executable, os.path.join(SCRIPT_DIR, "convert_checkpoint_to_mnn.py"),
                 "--checkpoint_dir", args.checkpoint_dir,
                 "--output_dir", args.output_dir],
                check=False,
            )
            if r.returncode != 0:
                print("MNN 转换未完成（若缺少 qwen_tts/sox/torchaudio，请: pip install qwen-tts sox torchaudio 后重试）")

    readme = os.path.join(args.output_dir, "README_LIGHTSPOT.md")
    with open(readme, "w", encoding="utf-8") as f:
        f.write("""# LightSpot 端侧 TTS 模型包

本目录由 scripts/tts_export/run_export_all.py 从**你本地的** Qwen3-TTS-12Hz-0.6B-CustomVoice 导出（无任何网络下载）。

## 必需文件（供 LightSpot 加载）

- **text_embed.bin** - 文本嵌入表 + 投影（151936 x 2048 -> 1024）
- **codec_embeddings_bf16.bin** - Codec 查表（3072 x 1024，bf16）
- **tokenizer.txt** - 每行一个 token，行号即 id
- **talker*.mnn**（+ 同名的 .weight）- Talker 模型
- **code_predictor*.mnn**（+ .weight）- Code predictor
- **speech_decoder*.mnn 或 decoder*.mnn**（+ .weight）- 声码器

若缺少三个 .mnn：可 (1) 直接重跑 run_export_all.py --checkpoint_dir <CustomVoice> --output_dir <本目录> --convert_mnn（需安装 qwen-tts、sox、torchaudio）；或 (2) 先导出 ONNX 再运行 convert_onnx_to_mnn.py --onnx_dir <ONNX目录> --output_dir <本目录>。

## 打包与导入

1. 将本目录内上述全部文件打成一个 zip（zip 根目录即这些文件）。
2. 在 LightSpot：设置 -> 端侧模型 -> TTS 模型 -> 导入 zip。
""")
    print("Done. Output dir:", args.output_dir)
    print("README:", readme)

if __name__ == "__main__":
    main()
