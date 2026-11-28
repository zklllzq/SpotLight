# Kokoro 端侧 TTS 模型导出与部署说明

本仓库端侧 TTS 已切换为 **Kokoro（mnn-tts）**，不再使用 Qwen3-TTS。部署目录需包含：`config.json`、`tts.mnn`、`voices.mnn`、`tokenizer.txt`；**中文合成**还需 **`resource`** 目录（内含 `jieba/` 与 `pinyin/`，来自 mnn-tts 的 `resource`）。

## 模型来源（遵守规范）

- **优先使用魔搭社区（ModelScope）** 或**本地已有** Kokoro-82M ONNX 资源。
- **禁止**在未配置时默认从 Hugging Face 下载；仅当用户**显式提供**的链接指向 Hugging Face 时才从该链接下载。
- 从**用户提供的链接**下载时，仅使用用户配置的 URL（脚本参数 `--model_url`），不做未配置的默认拉取。

## 导出流程

1. **获取 Kokoro-82M 资源**
   - 从魔搭或用户提供的链接下载 ONNX 模型，或使用本地已有 ONNX 目录。
   - 参考实现：[wangzhaode/mnn-tts](https://github.com/wangzhaode/mnn-tts)（Kokoro-82M）。

2. **使用 mnn-tts 的 export 脚本**
   - 使用 [wangzhaode/mnn-tts](https://github.com/wangzhaode/mnn-tts) 仓库中的 `export.py`（或本仓库 fork）进行导出。
   - 导出产物：`config.json`、`tts.mnn`、`voices.mnn`、`tokenizer.txt`（TikToken 格式，含 MAGIC_NUMBER 等）。

3. **多音色（双人播客）**
   - Kokoro-82M 提供 **8 个中文音色（4 女 4 男）**。
   - 双人播客需至少 **一男一女** 两个音色：导出时需包含至少两个 voice（例如去掉 `export.py` 中 `if style != 'zf_xiaoxiao': continue` 的过滤，或显式导出两路 voice）。
   - 应用内约定：主持人默认男声（如 voice id `"0"`）、嘉宾默认女声（如 voice id `"1"`）；可在播客个性化中配置「双人-主持人音色」「双人-嘉宾音色」。

## 部署目录约定

部署后目录内需包含：

| 文件/目录 | 说明 |
|-----------|------|
| `config.json` | 含 tts_model、voices、tokenizer_file 等配置 |
| `tts.mnn` | 主 TTS 模型 |
| `voices.mnn` | 音色模型 |
| `tokenizer.txt` | TikToken 格式分词器 |
| `resource/` | 中文 G2P 用：`resource/jieba/`（jieba.dict.utf8 等）、`resource/pinyin/`（拼音词典）；可从 [mnn-tts](https://github.com/wangzhaode/mnn-tts) 的 `resource` 目录拷贝，打包进 zip 后应用部署时会自动拷入模型目录。 |

应用通过「主模型文件路径」定位目录（即 `tts.mnn` 的路径），`modelDir = File(tts.mnn路径).parent`，JNI 在该目录下读取上述文件及 `resource`。

## 从用户提供的链接下载（方案 4.1）

- **脚本下载**：使用 `download_tts_from_url.py` 从用户提供的链接下载模型 zip 到桌面：
  ```bash
  python download_tts_from_url.py --model_url <用户提供的 URL>
  ```
  - 模型 zip 将下载到桌面（`~/Desktop`），用户可在应用内手动导入。
  - 仅使用用户显式提供的 URL，禁止未配置时从 Hugging Face 等默认拉取。
- 下载源**必须**来自用户显式提供的链接，不做未配置时的默认 Hugging Face 拉取。

## 通用工具

- `get_mnn_io_names.py`：用于查看任意 MNN 模型的输入/输出名称与顺序（排查或调试）。
- `requirements.txt`：当前仅保留通用依赖说明；Kokoro 导出以 mnn-tts 仓库的依赖为准。

## 历史说明

- Qwen3-TTS 专用脚本已移至 `archive_qwen3/`，不再参与导出流程。
