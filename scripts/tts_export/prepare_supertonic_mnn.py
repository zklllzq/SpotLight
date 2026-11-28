#!/usr/bin/env python3
"""
下载并准备 Supertonic-MNN 端侧部署包。

流程：
1) 优先从 ModelScope 下载 MNN/supertonic-tts-mnn（已是 MNN 产物）。
2) 若需要“本地重转换”，则尝试从 ModelScope 包中找 ONNX；若没有则回退 Hugging Face ONNX 源。
3) 使用 mnnconvert 生成 fp16/fp32 产物，并打包为可在 LightSpot 手动导入的 ZIP。
"""

from __future__ import annotations

import argparse
import json
import os
import shutil
import subprocess
from pathlib import Path


MODEL_SCOPE_REPO = "MNN/supertonic-tts-mnn"
HF_ONNX_REPO = "Supertone/supertonic"
ONNX_FILES = [
    "duration_predictor.onnx",
    "text_encoder.onnx",
    "vector_estimator.onnx",
    "vocoder.onnx",
]


def run(cmd: list[str]) -> None:
    subprocess.run(cmd, check=True)


def ensure_dir(path: Path) -> None:
    path.mkdir(parents=True, exist_ok=True)


def download_from_modelscope(dst: Path) -> Path:
    from modelscope import snapshot_download

    ensure_dir(dst)
    local = snapshot_download(MODEL_SCOPE_REPO, local_dir=str(dst), revision="master")
    return Path(local)


def download_onnx_from_hf(dst: Path) -> Path:
    from huggingface_hub import snapshot_download

    ensure_dir(dst)
    local = snapshot_download(
        repo_id=HF_ONNX_REPO,
        local_dir=str(dst),
        allow_patterns=["onnx/*"],
    )
    return Path(local) / "onnx"


def convert_onnx_to_mnn(onnx_dir: Path, out_root: Path) -> None:
    fp16_dir = out_root / "fp16"
    fp32_dir = out_root / "fp32"
    ensure_dir(fp16_dir)
    ensure_dir(fp32_dir)

    for base in ONNX_FILES:
        name = base.replace(".onnx", "")
        onnx = onnx_dir / base
        if not onnx.exists():
            raise FileNotFoundError(f"缺少 ONNX 文件: {onnx}")

        out_fp32 = fp32_dir / f"{name}.mnn"
        out_fp16 = fp16_dir / f"{name}.mnn"

        run(
            [
                "python3",
                "-m",
                "MNN.tools.mnnconvert",
                "-f",
                "ONNX",
                "--modelFile",
                str(onnx),
                "--MNNModel",
                str(out_fp32),
                "--bizCode",
                "MNN",
            ]
        )
        run(
            [
                "python3",
                "-m",
                "MNN.tools.mnnconvert",
                "-f",
                "ONNX",
                "--modelFile",
                str(onnx),
                "--MNNModel",
                str(out_fp16),
                "--bizCode",
                "MNN",
                "--fp16",
            ]
        )


def build_import_layout(
    modelscope_root: Path,
    converted_root: Path,
    output_dir: Path,
    precision: str,
) -> None:
    if output_dir.exists():
        shutil.rmtree(output_dir)
    ensure_dir(output_dir / "mnn_models" / precision)

    shutil.copy2(modelscope_root / "mnn_models" / "tts.json", output_dir / "mnn_models" / "tts.json")
    shutil.copy2(
        modelscope_root / "mnn_models" / "unicode_indexer.json",
        output_dir / "mnn_models" / "unicode_indexer.json",
    )
    shutil.copytree(modelscope_root / "voice_styles", output_dir / "voice_styles")
    shutil.copytree(modelscope_root / "voice_styles", output_dir / "mnn_models" / "voice_styles")

    for base in ONNX_FILES:
        name = base.replace(".onnx", ".mnn")
        shutil.copy2(converted_root / precision / name, output_dir / "mnn_models" / precision / name)

    cfg = json.loads((modelscope_root / "config.json").read_text())
    cfg.update(
        {
            "model_type": "supertonic",
            "precision": precision,
            "speaker_id": "M1",
            "iter_steps": 5,
            "speed": 1.0,
            "mnn_cfg_backend": "cpu",
            "mnn_cfg_precision": "low",
            "mnn_cfg_memory": "low",
        }
    )
    (output_dir / "config.json").write_text(json.dumps(cfg, ensure_ascii=False, indent=2))


def make_zip(src_dir: Path, zip_path: Path) -> None:
    if zip_path.exists():
        zip_path.unlink()
    base_name = str(zip_path.with_suffix(""))
    shutil.make_archive(base_name, "zip", root_dir=str(src_dir.parent), base_dir=src_dir.name)


def main() -> int:
    parser = argparse.ArgumentParser(description="准备 Supertonic-MNN 可导入 ZIP。")
    parser.add_argument(
        "--workdir",
        default="/Users/kevincheung/Desktop/Cursor/LightSpot/models/supertonic",
        help="工作目录（默认 LightSpot/models/supertonic）",
    )
    parser.add_argument(
        "--precision",
        default="fp16",
        choices=["fp16", "fp32"],
        help="最终部署包使用精度目录",
    )
    parser.add_argument(
        "--skip_convert",
        action="store_true",
        help="跳过 ONNX->MNN 重转换，直接使用 ModelScope 已下载 mnn_models",
    )
    args = parser.parse_args()

    workdir = Path(args.workdir)
    ms_dir = workdir / "modelscope_raw"
    hf_dir = workdir / "hf_onnx"
    converted_dir = workdir / "converted"
    deploy_dir = workdir / f"deploy_supertonic_{args.precision}"
    zip_path = workdir / f"supertonic_mnn_{args.precision}_import.zip"

    print(f"[1/5] 下载 ModelScope 模型: {MODEL_SCOPE_REPO}")
    ms_root = download_from_modelscope(ms_dir)

    if not args.skip_convert:
        print("[2/5] 准备 ONNX 源并执行本地转换")
        onnx_dir = ms_root / "onnx"
        if not onnx_dir.exists():
            print("ModelScope 包未提供 ONNX，回退 Hugging Face ONNX 源。")
            onnx_dir = download_onnx_from_hf(hf_dir)
        convert_onnx_to_mnn(onnx_dir, converted_dir)
    else:
        print("[2/5] 跳过转换，复用 ModelScope 原始 MNN 目录")
        ensure_dir(converted_dir / "fp16")
        ensure_dir(converted_dir / "fp32")
        for p in ("fp16", "fp32"):
            src = ms_root / "mnn_models" / p
            if src.exists():
                for f in src.glob("*.mnn"):
                    shutil.copy2(f, converted_dir / p / f.name)

    print(f"[3/5] 组装部署目录: {deploy_dir}")
    build_import_layout(ms_root, converted_dir, deploy_dir, args.precision)

    print(f"[4/5] 打包 ZIP: {zip_path}")
    make_zip(deploy_dir, zip_path)

    desktop_zip = Path.home() / "Desktop" / zip_path.name
    shutil.copy2(zip_path, desktop_zip)
    print(f"[5/5] 完成，已复制到桌面: {desktop_zip}")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
