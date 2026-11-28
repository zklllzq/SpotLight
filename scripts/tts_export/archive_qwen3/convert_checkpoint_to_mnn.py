#!/usr/bin/env python3
"""
从本地 Qwen3-TTS-12Hz-0.6B-CustomVoice 目录直接转成 MNN，不向用户暴露 ONNX。
内部会：加载模型 -> 临时目录导出 ONNX -> MNNConvert -> 删除临时目录。

依赖：pip install qwen-tts onnx 以及 sox、torchaudio（qwen_tts 导入需要）。
若无法安装上述依赖，请改用：先自行从该 checkpoint 导出 ONNX，再运行 convert_onnx_to_mnn.py。
"""
import argparse
import os
import shutil
import subprocess
import sys
import tempfile

SCRIPT_DIR = os.path.dirname(os.path.abspath(__file__))


def _check_deps():
    try:
        import torch
    except ImportError:
        print("需要 PyTorch: pip install torch")
        return False
    try:
        import onnx
    except ImportError:
        print("需要 onnx: pip install onnx")
        return False
    try:
        # 先注册模型类型再 from_pretrained
        from qwen_tts.core.models import Qwen3TTSForConditionalGeneration
    except Exception as e:
        print("需要 qwen_tts 及依赖（sox、torchaudio 等）: pip install qwen-tts sox torchaudio")
        print("错误:", e)
        return False
    return True


def _export_talker_prefill(model, onnx_dir, seq_len=64, hidden_size=1024):
    """导出 talker prefill: inputs_embeds, attention_mask, position_ids -> logits"""
    import torch

    talker = model.model
    if not hasattr(talker, "model") or not hasattr(talker, "codec_head"):
        raise RuntimeError("模型结构不符合 Qwen3TTSTalkerForConditionalGeneration")

    class TalkerPrefillWrap(torch.nn.Module):
        def __init__(self, decoder, codec_head):
            super().__init__()
            self.decoder = decoder
            self.codec_head = codec_head

        def forward(self, inputs_embeds, attention_mask, position_ids):
            out = self.decoder(
                inputs_embeds=inputs_embeds,
                attention_mask=attention_mask,
                position_ids=position_ids,
                use_cache=False,
            )
            hidden = out.last_hidden_state
            logits = self.codec_head(hidden)
            return logits

    wrap = TalkerPrefillWrap(talker.model, talker.codec_head)
    wrap.eval()

    batch, seq, dim = 1, seq_len, hidden_size
    inputs_embeds = torch.randn(batch, seq, dim, dtype=torch.float32)
    attention_mask = torch.ones(batch, seq, dtype=torch.int32)
    position_ids = torch.arange(seq, dtype=torch.int32).unsqueeze(0).unsqueeze(0)
    position_ids = position_ids.expand(3, batch, -1)

    onnx_path = os.path.join(onnx_dir, "talker_prefill.onnx")
    torch.onnx.export(
        wrap,
        (inputs_embeds, attention_mask, position_ids),
        onnx_path,
        input_names=["inputs_embeds", "attention_mask", "position_ids"],
        output_names=["logits"],
        dynamic_axes={
            "inputs_embeds": {0: "batch", 1: "seq"},
            "attention_mask": {0: "batch", 1: "seq"},
            "position_ids": {1: "batch", 2: "seq"},
            "logits": {0: "batch", 1: "seq"},
        },
        opset_version=14,
    )
    print("Exported:", onnx_path)
    return onnx_path


def _export_code_predictor(model, onnx_dir, seq_len=16, hidden_size=1024):
    """导出 code_predictor：inputs_embeds -> logits（多组）"""
    import torch

    cp = model.model.code_predictor
    if cp is None:
        raise RuntimeError("模型无 code_predictor")

    class CodePredictorWrap(torch.nn.Module):
        def __init__(self, cp_model):
            super().__init__()
            self.cp = cp_model

        def forward(self, inputs_embeds):
            out = self.cp.model(
                inputs_embeds=inputs_embeds,
                attention_mask=None,
                position_ids=None,
                use_cache=False,
            )
            hidden = out.last_hidden_state
            logits_list = [self.cp.model.lm_head[i](hidden) for i in range(len(self.cp.model.lm_head))]
            logits = torch.stack(logits_list, dim=0)
            return logits

    wrap = CodePredictorWrap(cp)
    wrap.eval()

    batch, seq, dim = 1, seq_len, hidden_size
    inputs_embeds = torch.randn(batch, seq, dim, dtype=torch.float32)

    onnx_path = os.path.join(onnx_dir, "code_predictor.onnx")
    torch.onnx.export(
        wrap,
        (inputs_embeds,),
        onnx_path,
        input_names=["inputs_embeds"],
        output_names=["logits"],
        dynamic_axes={"inputs_embeds": {0: "batch", 1: "seq"}, "logits": {1: "batch", 2: "seq"}},
        opset_version=14,
    )
    print("Exported:", onnx_path)
    return onnx_path


def _export_vocoder_placeholder(onnx_dir):
    """声码器通常依赖 speech_tokenizer，结构复杂。若当前模型未加载 speech_tokenizer 则跳过并写说明。"""
    # 不实际导出 vocoder，避免依赖 speech_tokenizer 的复杂加载
    readme = os.path.join(onnx_dir, "README_vocoder.txt")
    with open(readme, "w", encoding="utf-8") as f:
        f.write("vocoder 需单独从 speech_tokenizer 或完整 pipeline 导出。本脚本未导出 vocoder.onnx。\n")
    return None


def main():
    ap = argparse.ArgumentParser(description="从 checkpoint 直接转 MNN（内部使用临时 ONNX）")
    ap.add_argument("--checkpoint_dir", type=str, required=True, help="Qwen3-TTS CustomVoice 目录")
    ap.add_argument("--output_dir", type=str, required=True, help="输出 MNN 的目录")
    ap.add_argument("--quant_bits", type=int, default=4)
    ap.add_argument("--quant_block", type=int, default=128)
    args = ap.parse_args()

    if not os.path.isdir(args.checkpoint_dir):
        print("checkpoint_dir 不存在:", args.checkpoint_dir)
        sys.exit(1)
    if not _check_deps():
        sys.exit(1)

    os.makedirs(args.output_dir, exist_ok=True)
    tmpdir = tempfile.mkdtemp(prefix="tts_onnx_")
    try:
        from qwen_tts.core.models import Qwen3TTSForConditionalGeneration

        print("Loading model from", args.checkpoint_dir, "...")
        model = Qwen3TTSForConditionalGeneration.from_pretrained(args.checkpoint_dir)
        model.eval()

        print("Exporting talker prefill to ONNX (temp)...")
        _export_talker_prefill(model, tmpdir)
        print("Exporting code_predictor to ONNX (temp)...")
        _export_code_predictor(model, tmpdir)
        _export_vocoder_placeholder(tmpdir)

        print("Converting ONNX -> MNN...")
        r = subprocess.run(
            [sys.executable, os.path.join(SCRIPT_DIR, "convert_onnx_to_mnn.py"),
             "--onnx_dir", tmpdir,
             "--output_dir", args.output_dir,
             "--quant_bits", str(args.quant_bits),
             "--quant_block", str(args.quant_block)],
            cwd=SCRIPT_DIR,
        )
        if r.returncode != 0:
            print("MNN 转换有失败，请检查上方输出。")
    finally:
        shutil.rmtree(tmpdir, ignore_errors=True)
        print("已删除临时 ONNX 目录。")

    print("Done. Output dir:", args.output_dir)


if __name__ == "__main__":
    main()
