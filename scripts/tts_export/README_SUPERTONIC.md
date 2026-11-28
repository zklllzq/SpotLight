# Supertonic-MNN 下载与转换

此流程用于 LightSpot 端侧 TTS（Supertonic）模型准备，输出可在应用中手动导入的 ZIP。

## 一键准备

```bash
python3 scripts/tts_export/prepare_supertonic_mnn.py
```

默认行为：

- 优先从 ModelScope 下载 `MNN/supertonic-tts-mnn`
- 若需要本地 ONNX 转换且 ModelScope 不含 ONNX，则回退 Hugging Face ONNX 源
- 使用 `python3 -m MNN.tools.mnnconvert` 生成 `fp16/fp32`
- 产出 ZIP：`models/supertonic/supertonic_mnn_fp16_import.zip`
- 同时复制到桌面：`~/Desktop/supertonic_mnn_fp16_import.zip`

## 可选参数

```bash
python3 scripts/tts_export/prepare_supertonic_mnn.py --precision fp32
python3 scripts/tts_export/prepare_supertonic_mnn.py --skip_convert
```

- `--precision`: 最终打包目录精度（`fp16` 或 `fp32`）
- `--skip_convert`: 跳过 ONNX->MNN 重转换，直接复用 ModelScope 已下载的 mnn 产物

## 导入方式

应用中保持原有流程：手动选择 ZIP 导入、部署并校验（无需改 UI 操作习惯）。
