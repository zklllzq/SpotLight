#!/usr/bin/env python3
"""
从用户提供的链接下载 Kokoro TTS 模型包（zip），下载到桌面供手动导入。
仅使用用户显式传入的 URL，不做任何默认下载（禁止未配置时从 Hugging Face 等拉取）。

用法:
  python download_tts_from_url.py --model_url <用户提供的 URL>
  
模型 zip 将下载到桌面（~/Desktop），用户可在应用内手动导入。
"""
import argparse
import os
import sys
from pathlib import Path
try:
    import requests
except ImportError:
    print("错误: 需要安装 requests 库: pip install requests", file=sys.stderr)
    sys.exit(1)


def get_desktop_path():
    """获取桌面路径（跨平台）"""
    home = Path.home()
    # macOS / Linux
    desktop = home / "Desktop"
    if desktop.exists():
        return desktop
    # Linux 中文环境
    desktop = home / "桌面"
    if desktop.exists():
        return desktop
    # Windows
    desktop = home / "Desktop"
    return desktop


def main():
    parser = argparse.ArgumentParser(
        description="从用户提供的链接下载 Kokoro TTS 模型包到桌面（仅使用用户显式提供的 URL）"
    )
    parser.add_argument(
        "--model_url",
        required=True,
        help="用户提供的模型 zip 下载链接（必填，禁止使用默认 HF 等）",
    )
    args = parser.parse_args()
    url = args.model_url.strip()
    if not url:
        print("错误: --model_url 不能为空", file=sys.stderr)
        sys.exit(1)

    # 确定文件名和桌面路径
    filename = url.split("/")[-1].split("?")[0] or "kokoro_tts.zip"
    if not filename.lower().endswith(".zip"):
        filename = filename + ".zip"
    
    desktop = get_desktop_path()
    desktop.mkdir(parents=True, exist_ok=True)
    dest_path = desktop / filename

    print(f"正在下载: {url}")
    print(f"目标位置: {dest_path}")
    try:
        response = requests.get(url, headers={"User-Agent": "LightSpot-TTS-Import/1.0"}, stream=True)
        response.raise_for_status()
        total_size = int(response.headers.get('content-length', 0))
        downloaded = 0
        with open(dest_path, 'wb') as f:
            for chunk in response.iter_content(chunk_size=8192):
                if chunk:
                    f.write(chunk)
                    downloaded += len(chunk)
                    if total_size > 0:
                        percent = (downloaded / total_size) * 100
                        print(f"\r进度: {percent:.1f}% ({downloaded / (1024*1024):.1f} MB / {total_size / (1024*1024):.1f} MB)", end='', flush=True)
        print()  # 换行
        local_path = str(dest_path)
    except Exception as e:
        print(f"\n下载失败: {e}", file=sys.stderr)
        if dest_path.exists():
            dest_path.unlink()
        sys.exit(1)

    print(f"✓ 已保存到桌面: {dest_path}")
    print(f"  文件大小: {os.path.getsize(local_path) / (1024*1024):.2f} MB")
    print("\n请在应用内手动导入此 zip 文件。")
    print("请确认 zip 内包含: config.json、tts.mnn、voices.mnn、tokenizer.txt")

    return 0


if __name__ == "__main__":
    sys.exit(main())
