#!/usr/bin/env python3
"""
将你本地的 Qwen3-TTS ONNX 模型转为 MNN（4bit 量化、transformerFuse 等加速）。不下载任何东西。
输入：--onnx_dir 指向本地 ONNX 目录（含 talker_prefill.onnx, code_predictor.onnx, vocoder.onnx）。
输出：qwen3_tts_talker_4bit.mnn(.weight)、qwen3_tts_code_predictor_4bit.mnn(.weight)、
      qwen3_tts_speech_decoder_4bit.mnn(.weight)，与 LightSpot JNI 按文件名匹配。
"""
import argparse
import os
import subprocess
import sys

def find_mnnconvert():
    for name in ["MNNConvert", "mnnconvert"]:
        try:
            r = subprocess.run([name, "--help"], capture_output=True, timeout=5)
            if r.returncode == 0 or b"usage" in (r.stdout or b"").lower() or b"usage" in (r.stderr or b"").lower() or b"Convert" in (r.stdout or r.stderr or b""):
                return name
        except FileNotFoundError:
            continue
    return None

def run_convert(onnx_path, mnn_path, mnnconvert_cmd, quant_bits=4, quant_block=128, extra_args=None, transformer_fuse=True):
    """transformer_fuse: 对 talker 关闭可避免非 MNN 原生 ONNX 融合后 onForward 返回空。"""
    args = [
        mnnconvert_cmd,
        "-f", "ONNX",
        "--modelFile", os.path.abspath(onnx_path),
        "--MNNModel", os.path.abspath(mnn_path),
        "--allowCustomOp",
        "--saveExternalData",
        "--weightQuantBits", str(quant_bits),
        "--weightQuantBlock", str(quant_block),
    ]
    if transformer_fuse:
        args.append("--transformerFuse")
    if extra_args:
        args += extra_args
    print("Run:", " ".join(args))
    r = subprocess.run(args, cwd=os.path.dirname(onnx_path) or ".", timeout=600)
    return r.returncode == 0

def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--onnx_dir", type=str, required=True, help="本地 ONNX 目录（含 talker_prefill.onnx, code_predictor.onnx, vocoder.onnx）")
    ap.add_argument("--output_dir", type=str, required=True, help="输出 MNN 的目录")
    ap.add_argument("--quant_bits", type=int, default=4)
    ap.add_argument("--quant_block", type=int, default=128)
    ap.add_argument("--mnnconvert", type=str, default=None, help="MNNConvert 可执行文件或 pymnn")
    args = ap.parse_args()

    onnx_dir = args.onnx_dir
    if not onnx_dir or not os.path.isdir(onnx_dir):
        print("请指定本地 --onnx_dir（不含下载）")
        sys.exit(1)

    mnnconvert_cmd = args.mnnconvert or find_mnnconvert()
    if not mnnconvert_cmd:
        print("未找到 MNNConvert（请安装 pymnn 或 PATH 下 MNNConvert）")
        sys.exit(1)

    os.makedirs(args.output_dir, exist_ok=True)

    # 映射：ONNX 文件 -> 输出 MNN 名；talker 不用 transformerFuse 以免非 MNN 原生 ONNX 融合后 onForward 返回空
    tasks = [
        ("talker_prefill.onnx", "qwen3_tts_talker_4bit.mnn", False),
        ("code_predictor.onnx", "qwen3_tts_code_predictor_4bit.mnn", True),
        ("vocoder.onnx", "qwen3_tts_speech_decoder_4bit.mnn", True),
    ]
    for onnx_name, mnn_name, use_fuse in tasks:
        onnx_path = os.path.join(onnx_dir, onnx_name)
        if not os.path.isfile(onnx_path):
            if os.path.isfile(onnx_path + ".data"):
                pass
            else:
                print("Skip (not found):", onnx_path)
                continue
        mnn_path = os.path.join(args.output_dir, mnn_name)
        ok = run_convert(onnx_path, mnn_path, mnnconvert_cmd, args.quant_bits, args.quant_block, transformer_fuse=use_fuse)
        if ok:
            # MNNConvert --saveExternalData 会生成 .mnn 和 .mnn.weight
            print("OK:", mnn_path)
        else:
            print("FAIL:", onnx_path, "->", mnn_path)

if __name__ == "__main__":
    main()
